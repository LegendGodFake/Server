package ru.weximus.dataBase;

import java.sql.*;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public class DataBaseManager {
    private static final String DB_URL = "jdbc:sqlite:toffi_database.db";

    public enum ShareKeyType {
        PERMANENT, ONE_TIME
    }

    public DataBaseManager() {
        init();
    }

    private void init() {
        try {
            Class.forName("org.sqlite.JDBC");
        } catch (ClassNotFoundException e) {
            System.err.println("SQLite JDBC драйвер не найден!");
            e.printStackTrace();
            return;
        }

        try (Connection conn = DriverManager.getConnection(DB_URL);
             Statement stmt = conn.createStatement()) {

            String createUsersTable = "CREATE TABLE IF NOT EXISTS users ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "login TEXT UNIQUE, "
                    + "created_at DATETIME DEFAULT CURRENT_TIMESTAMP)";

            String createConfigsTable = "CREATE TABLE IF NOT EXISTS configs ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "config_name TEXT NOT NULL, "
                    + "login TEXT NOT NULL, "
                    + "owner_name TEXT, "
                    + "config_data TEXT NOT NULL, "
                    + "permanent_key TEXT UNIQUE, "
                    + "created_at DATETIME DEFAULT CURRENT_TIMESTAMP, "
                    + "updated_at DATETIME DEFAULT CURRENT_TIMESTAMP, "
                    + "FOREIGN KEY (login) REFERENCES users(login) ON DELETE CASCADE, "
                    + "UNIQUE(login, config_name))";

            String createOneTimeKeysTable = "CREATE TABLE IF NOT EXISTS one_time_keys ("
                    + "id INTEGER PRIMARY KEY AUTOINCREMENT, "
                    + "config_id INTEGER NOT NULL, "
                    + "key_value TEXT UNIQUE NOT NULL, "
                    + "is_used BOOLEAN DEFAULT 0, "
                    + "created_at DATETIME DEFAULT CURRENT_TIMESTAMP, "
                    + "used_at DATETIME, "
                    + "FOREIGN KEY (config_id) REFERENCES configs(id) ON DELETE CASCADE)";

            stmt.execute(createUsersTable);
            stmt.execute(createConfigsTable);
            stmt.execute(createOneTimeKeysTable);

        } catch (SQLException e) {
            System.err.println("Ошибка инициализации БД: " + e.getMessage());
        }
    }

    private String generatePermanentKey() {
        return "TF_PERM_" + UUID.randomUUID().toString().replace("-", "").substring(0, 24);
    }

    private String generateOneTimeKey() {
        return "TF_OT_" + UUID.randomUUID().toString().replace("-", "").substring(0, 25);
    }

    public String getPermanentKey(String login, String configName) {
        String sql = "SELECT permanent_key FROM configs WHERE login = ? AND config_name = ?";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, login);
            pstmt.setString(2, configName);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                return rs.getString("permanent_key");
            }
        } catch (SQLException e) {
            System.err.println("Ошибка получения постоянного ключа: " + e.getMessage());
        }
        return null;
    }

    public String createNewOneTimeKey(String login, String configName) {
        String sql = "SELECT id FROM configs WHERE login = ? AND config_name = ?";
        String newKey = generateOneTimeKey();

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, login);
            pstmt.setString(2, configName);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                int configId = rs.getInt("id");
                String insertSql = "INSERT INTO one_time_keys (config_id, key_value) VALUES (?, ?)";
                try (PreparedStatement insertPstmt = conn.prepareStatement(insertSql)) {
                    insertPstmt.setInt(1, configId);
                    insertPstmt.setString(2, newKey);
                    if (insertPstmt.executeUpdate() > 0) {
                        return newKey;
                    }
                }
            }
        } catch (SQLException e) {
            System.err.println("Ошибка создания одноразового ключа: " + e.getMessage());
        }
        return null;
    }

    public List<String> getOneTimeKeys(String login, String configName) {
        List<String> keys = new ArrayList<>();
        String sql = "SELECT otk.key_value, otk.is_used, otk.created_at, otk.used_at " +
                "FROM configs c " +
                "JOIN one_time_keys otk ON c.id = otk.config_id " +
                "WHERE c.login = ? AND c.config_name = ? " +
                "ORDER BY otk.created_at DESC";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, login);
            pstmt.setString(2, configName);
            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                String key = rs.getString("key_value");
                boolean isUsed = rs.getBoolean("is_used");

                String keyWithInfo = key + "|" + isUsed;
                keys.add(keyWithInfo);
            }
        } catch (SQLException e) {
            System.err.println("Ошибка получения списка одноразовых ключей с информацией: " + e.getMessage());
        }
        return keys;
    }

    public boolean deleteOneTimeKey(String key) {
        String sql = "DELETE FROM one_time_keys WHERE key_value = ?";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, key);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("Ошибка удаления одноразового ключа: " + e.getMessage());
            return false;
        }
    }

    public boolean saveConfig(String login, String configName, String configData) {
        saveUser(login);
        String checkSql = "SELECT id FROM configs WHERE login = ? AND config_name = ?";
        String insertSql = "INSERT INTO configs (login, config_name, owner_name, config_data, permanent_key) VALUES (?, ?, ?, ?, ?)";
        String updateSql = "UPDATE configs SET config_data = ?, updated_at = CURRENT_TIMESTAMP WHERE login = ? AND config_name = ?";

        try (Connection conn = DriverManager.getConnection(DB_URL)) {
            boolean exists = false;
            int configId = -1;

            try (PreparedStatement pstmt = conn.prepareStatement(checkSql)) {
                pstmt.setString(1, login);
                pstmt.setString(2, configName);
                ResultSet rs = pstmt.executeQuery();
                if (rs.next()) {
                    exists = true;
                    configId = rs.getInt("id");
                }
            }

            if (exists) {
                try (PreparedStatement pstmt = conn.prepareStatement(updateSql)) {
                    pstmt.setString(1, configData);
                    pstmt.setString(2, login);
                    pstmt.setString(3, configName);
                    return pstmt.executeUpdate() > 0;
                }
            } else {
                try (PreparedStatement pstmt = conn.prepareStatement(insertSql, Statement.RETURN_GENERATED_KEYS)) {
                    pstmt.setString(1, login);
                    pstmt.setString(2, configName);
                    pstmt.setString(3, login);
                    pstmt.setString(4, configData);
                    pstmt.setString(5, generatePermanentKey());

                    int rowsAffected = pstmt.executeUpdate();
                    if (rowsAffected > 0) {
                        try (ResultSet rs = pstmt.getGeneratedKeys()) {
                            if (rs.next()) {
                                configId = rs.getInt(1);
                            }
                        }
                        return true;
                    }
                }
            }
        } catch (SQLException e) {
            System.err.println("Ошибка сохранения конфига: " + e.getMessage());
        }
        return false;
    }

    public ShareKeyType validateKeyAndGetType(String key) {
        if (key == null || key.trim().isEmpty()) {
            return null;
        }

        if (key.startsWith("TF_PERM_") && key.length() == 32) {
            return ShareKeyType.PERMANENT;
        } else if (key.startsWith("TF_OT_") && key.length() == 31) {
            return ShareKeyType.ONE_TIME;
        }
        return null;
    }

    public String importConfigFromShareKey(String shareKey, String targetLogin, String newConfigName) {
        ShareKeyType keyType = validateKeyAndGetType(shareKey);
        if (keyType == null) {
            return null;
        }

        if (keyType == ShareKeyType.PERMANENT) {
            return importUsingPermanentKey(shareKey, targetLogin, newConfigName);
        } else {
            return importUsingOneTimeKey(shareKey, targetLogin, newConfigName);
        }
    }

    private String importUsingPermanentKey(String shareKey, String targetLogin, String newConfigName) {
        String sql = "SELECT login, config_name, config_data FROM configs WHERE permanent_key = ?";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, shareKey);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                String originalLogin = rs.getString("login");
                String originalConfigName = rs.getString("config_name");
                String configData = rs.getString("config_data");

                return importConfig(conn, originalLogin, originalConfigName, configData, targetLogin, newConfigName);
            }
        } catch (SQLException e) {
            System.err.println("Ошибка импорта конфига через постоянный ключ: " + e.getMessage());
        }
        return null;
    }

    private String importUsingOneTimeKey(String shareKey, String targetLogin, String newConfigName) {
        String sql = "SELECT c.login, c.config_name, c.config_data, otk.id as key_id " +
                "FROM configs c " +
                "JOIN one_time_keys otk ON c.id = otk.config_id " +
                "WHERE otk.key_value = ? AND otk.is_used = 0";

        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {

            pstmt.setString(1, shareKey);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                String originalLogin = rs.getString("login");
                String originalConfigName = rs.getString("config_name");
                String configData = rs.getString("config_data");
                int keyId = rs.getInt("key_id");

                String result = importConfig(conn, originalLogin, originalConfigName, configData, targetLogin, newConfigName);
                if (result != null) {
                    markKeyAsUsed(conn, keyId);
                }
                return result;
            }
        } catch (SQLException e) {
            System.err.println("Ошибка импорта конфига через одноразовый ключ: " + e.getMessage());
        }
        return null;
    }

    private String importConfig(Connection conn, String originalLogin, String originalConfigName,
                                String configData, String targetLogin, String newConfigName) throws SQLException {
        String finalConfigName;
        if (newConfigName != null && !newConfigName.trim().isEmpty()) {
            finalConfigName = newConfigName.trim();
        } else {
            String baseName = originalConfigName;
            int counter = 1;
            finalConfigName = baseName;

            while (configExists(targetLogin, finalConfigName)) {
                finalConfigName = baseName + "_copy" + counter;
                counter++;
            }
        }

        String saveSql = "INSERT INTO configs (login, config_name, owner_name, config_data, permanent_key) VALUES (?, ?, ?, ?, ?)";

        try (PreparedStatement savePstmt = conn.prepareStatement(saveSql)) {
            savePstmt.setString(1, targetLogin);
            savePstmt.setString(2, finalConfigName);
            savePstmt.setString(3, originalLogin);
            savePstmt.setString(4, configData);
            savePstmt.setString(5, generatePermanentKey());

            int rowsAffected = savePstmt.executeUpdate();
            if (rowsAffected > 0) {
                return finalConfigName + "|" + originalLogin;
            }
        }
        return null;
    }

    private void markKeyAsUsed(Connection conn, int keyId) throws SQLException {
        String sql = "UPDATE one_time_keys SET is_used = 1, used_at = CURRENT_TIMESTAMP WHERE id = ?";
        try (PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setInt(1, keyId);
            pstmt.executeUpdate();
        }
    }

    public ConfigInfo getConfigInfoByShareKey(String shareKey) {
        ShareKeyType keyType = validateKeyAndGetType(shareKey);
        if (keyType == null) {
            return null;
        }

        if (keyType == ShareKeyType.PERMANENT) {
            String sql = "SELECT login, config_name, owner_name, config_data, created_at FROM configs WHERE permanent_key = ?";

            try (Connection conn = DriverManager.getConnection(DB_URL);
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {

                pstmt.setString(1, shareKey);
                ResultSet rs = pstmt.executeQuery();

                if (rs.next()) {
                    return new ConfigInfo(
                            rs.getString("config_name"),
                            rs.getString("login"),
                            rs.getString("owner_name"),
                            rs.getString("created_at"),
                            rs.getString("config_data"),
                            keyType
                    );
                }
            } catch (SQLException e) {
                System.err.println("Ошибка получения информации по ключу: " + e.getMessage());
            }
        } else {
            String sql = "SELECT c.login, c.config_name, c.owner_name, c.config_data, c.created_at, otk.is_used " +
                    "FROM configs c " +
                    "JOIN one_time_keys otk ON c.id = otk.config_id " +
                    "WHERE otk.key_value = ?";

            try (Connection conn = DriverManager.getConnection(DB_URL);
                 PreparedStatement pstmt = conn.prepareStatement(sql)) {

                pstmt.setString(1, shareKey);
                ResultSet rs = pstmt.executeQuery();

                if (rs.next()) {
                    boolean isUsed = rs.getBoolean("is_used");
                    if (isUsed) {
                        return null;
                    }

                    return new ConfigInfo(
                            rs.getString("config_name"),
                            rs.getString("login"),
                            rs.getString("owner_name"),
                            rs.getString("created_at"),
                            rs.getString("config_data"),
                            keyType
                    );
                }
            } catch (SQLException e) {
                System.err.println("Ошибка получения информации по ключу: " + e.getMessage());
            }
        }
        return null;
    }

    public String loadConfig(String login, String configName) {
        String sql = "SELECT config_data FROM configs WHERE login = ? AND config_name = ?";
        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, login);
            pstmt.setString(2, configName);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return rs.getString("config_data");
            }
        } catch (SQLException e) {
            System.err.println("Ошибка загрузки конфига: " + e.getMessage());
        }
        return null;
    }

    public List<String> getConfigList(String login) {
        List<String> configs = new ArrayList<>();
        String sql = "SELECT config_name FROM configs WHERE login = ? ORDER BY updated_at DESC";
        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, login);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                configs.add(rs.getString("config_name"));
            }
        } catch (SQLException e) {
            System.err.println("Ошибка получения списка конфигов: " + e.getMessage());
        }
        return configs;
    }

    public ConfigInfo getConfigInfo(String login, String configName) {
        String sql = "SELECT login, owner_name, updated_at FROM configs WHERE login = ? AND config_name = ?";
        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, login);
            pstmt.setString(2, configName);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return new ConfigInfo(
                        rs.getString("login"),
                        rs.getString("owner_name"),
                        rs.getString("updated_at")
                );
            }
        } catch (SQLException e) {
            System.err.println("Ошибка получения информации о конфиге: " + e.getMessage());
        }
        return null;
    }

    public boolean deleteConfig(String login, String configName) {
        String sql = "DELETE FROM configs WHERE login = ? AND config_name = ?";
        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, login);
            pstmt.setString(2, configName);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("Ошибка удаления конфига: " + e.getMessage());
            return false;
        }
    }

    public boolean configExists(String login, String configName) {
        String sql = "SELECT COUNT(*) FROM configs WHERE login = ? AND config_name = ?";
        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, login);
            pstmt.setString(2, configName);
            ResultSet rs = pstmt.executeQuery();
            return rs.next() && rs.getInt(1) > 0;
        } catch (SQLException e) {
            System.err.println("Ошибка проверки конфига: " + e.getMessage());
            return false;
        }
    }

    public boolean saveUser(String login) {
        String sql = "INSERT OR IGNORE INTO users (login) VALUES (?)";
        try (Connection conn = DriverManager.getConnection(DB_URL);
             PreparedStatement pstmt = conn.prepareStatement(sql)) {
            pstmt.setString(1, login);
            return pstmt.executeUpdate() > 0;
        } catch (SQLException e) {
            System.err.println("Ошибка сохранения пользователя: " + e.getMessage());
            return false;
        }
    }

    public static class ConfigInfo {
        private String configName;
        private String author;
        private String ownerName;
        private String createdAt;
        private String configData;
        private ShareKeyType keyType;

        public ConfigInfo(String configName, String author, String ownerName, String createdAt, String configData, ShareKeyType keyType) {
            this.configName = configName;
            this.author = author;
            this.ownerName = ownerName;
            this.createdAt = createdAt;
            this.configData = configData;
            this.keyType = keyType;
        }

        public ConfigInfo(String author, String ownerName, String createdAt) {
            this.author = author;
            this.ownerName = ownerName;
            this.createdAt = createdAt;
        }

        public String getConfigName() { return configName; }
        public String getAuthor() { return author; }
        public String getOwnerName() { return ownerName; }
        public String getCreatedAt() { return createdAt; }
        public String getConfigData() { return configData; }
        public ShareKeyType getKeyType() { return keyType; }
        public boolean isOneTimeKey() { return keyType == ShareKeyType.ONE_TIME; }
        public boolean isPermanentKey() { return keyType == ShareKeyType.PERMANENT; }

        @Override
        public String toString() {
            if (configName != null) {
                return configName + "|" + author + "|" + (ownerName != null ? ownerName : author) + "|" + createdAt +
                        "|" + (keyType == ShareKeyType.ONE_TIME ? "Одноразовый ключ" : "Постоянный ключ");
            }
            return author + "|" + (ownerName != null ? ownerName : author) + "|" + createdAt;
        }
    }
}