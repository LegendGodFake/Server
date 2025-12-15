package ru.weximus.dataBase;

import ru.weximus.model.AccountDTO;

import java.sql.*;
import java.util.*;
import java.util.concurrent.ThreadLocalRandom;

public class SecureDataBaseManager {

    private static final String DB_URL = "jdbc:sqlite:toffi_database.db";
    private Connection connection;

    public enum ShareKeyType {
        PERMANENT, ONE_TIME
    }

    public SecureDataBaseManager() {
        init();
    }

    private void init() {
        try {
            Class.forName("org.sqlite.JDBC");
            connection = DriverManager.getConnection(DB_URL);
            connection.setAutoCommit(false);
            createTables();
            connection.commit();
        } catch (Exception e) {
            System.err.println("Ошибка инициализации БД: " + e.getMessage());
            rollbackQuietly();
        }
    }

    public boolean saveAccount(String login, String accountName, boolean favor) {
        if (!validateLogin(login) || !validateAccountName(accountName)) {
            return false;
        }

        try {
            String checkSql = "SELECT COUNT(*) FROM accounts WHERE login = ? AND account_name = ?";
            PreparedStatement pstmt = connection.prepareStatement(checkSql);
            pstmt.setString(1, login);
            pstmt.setString(2, accountName);
            ResultSet rs = pstmt.executeQuery();

            boolean exists = rs.next() && rs.getInt(1) > 0;
            pstmt.close();

            long currentTime = System.currentTimeMillis();

            if (exists) {
                String updateSql = "UPDATE accounts SET favor = ?, updated_at = CURRENT_TIMESTAMP " +
                        "WHERE login = ? AND account_name = ?";
                pstmt = connection.prepareStatement(updateSql);
                pstmt.setBoolean(1, favor);
                pstmt.setString(2, login);
                pstmt.setString(3, accountName);
            } else {
                String insertSql = "INSERT INTO accounts (login, account_name, date_added, time_added, favor) " +
                        "VALUES (?, ?, ?, ?, ?)";
                pstmt = connection.prepareStatement(insertSql);
                pstmt.setString(1, login);
                pstmt.setString(2, accountName);
                pstmt.setLong(3, currentTime);
                pstmt.setLong(4, currentTime);
                pstmt.setBoolean(5, favor);
            }

            boolean success = pstmt.executeUpdate() > 0;
            pstmt.close();

            if (success) {
                connection.commit();
            }
            return success;
        } catch (SQLException e) {
            System.err.println("Ошибка сохранения аккаунта: " + e.getMessage());
            rollbackQuietly();
            return false;
        }
    }

    public List<AccountDTO> getAccounts(String login) {
        List<AccountDTO> accounts = new ArrayList<>();
        if (!validateLogin(login)) {
            return accounts;
        }

        String sql = "SELECT account_name, date_added, time_added, favor FROM accounts " +
                "WHERE login = ? ORDER BY favor DESC, date_added DESC";

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, login);
            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                AccountDTO account = new AccountDTO(
                        rs.getString("account_name"),
                        rs.getLong("date_added"),
                        rs.getLong("time_added"),
                        rs.getBoolean("favor"),
                        login
                );
                accounts.add(account);
            }
        } catch (SQLException e) {
            System.err.println("Ошибка получения аккаунтов: " + e.getMessage());
        }
        return accounts;
    }

    public boolean deleteAccount(String login, String accountName) {
        if (!validateLogin(login) || !validateAccountName(accountName)) {
            return false;
        }

        String sql = "DELETE FROM accounts WHERE login = ? AND account_name = ?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, login);
            pstmt.setString(2, accountName);
            boolean deleted = pstmt.executeUpdate() > 0;
            if (deleted) {
                connection.commit();
            }
            return deleted;
        } catch (SQLException e) {
            System.err.println("Ошибка удаления аккаунта: " + e.getMessage());
            rollbackQuietly();
            return false;
        }
    }

    public boolean updateAccountFavorite(String login, String accountName, boolean favor) {
        if (!validateLogin(login) || !validateAccountName(accountName)) {
            return false;
        }

        String sql = "UPDATE accounts SET favor = ?, updated_at = CURRENT_TIMESTAMP " +
                "WHERE login = ? AND account_name = ?";

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setBoolean(1, favor);
            pstmt.setString(2, login);
            pstmt.setString(3, accountName);

            boolean updated = pstmt.executeUpdate() > 0;
            if (updated) {
                connection.commit();
            }
            return updated;
        } catch (SQLException e) {
            System.err.println("Ошибка обновления аккаунта: " + e.getMessage());
            rollbackQuietly();
            return false;
        }
    }

    private boolean validateAccountName(String accountName) {
        if (accountName == null || accountName.trim().isEmpty()) return false;
        accountName = accountName.trim();
        if (accountName.length() < 3 || accountName.length() > 17) return false;
        return validateNoSqlInjection(accountName);
    }

    private void createTables() throws SQLException {
        String createUsersTable = "CREATE TABLE IF NOT EXISTS users (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "login TEXT UNIQUE, " +
                "created_at DATETIME DEFAULT CURRENT_TIMESTAMP)";

        String createConfigsTable = "CREATE TABLE IF NOT EXISTS configs (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "config_name TEXT NOT NULL, " +
                "login TEXT NOT NULL, " +
                "owner_name TEXT, " +
                "config_data TEXT NOT NULL, " +
                "permanent_key TEXT UNIQUE, " +
                "created_at DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                "updated_at DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                "FOREIGN KEY (login) REFERENCES users(login) ON DELETE CASCADE, " +
                "UNIQUE(login, config_name))";

        String createOneTimeKeysTable = "CREATE TABLE IF NOT EXISTS one_time_keys (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "config_id INTEGER NOT NULL, " +
                "key_value TEXT UNIQUE NOT NULL, " +
                "use_count INTEGER DEFAULT 0, " +
                "max_uses INTEGER DEFAULT 1, " +
                "created_at DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                "used_at DATETIME, " +
                "FOREIGN KEY (config_id) REFERENCES configs(id) ON DELETE CASCADE)";

        String createAccountsTable = "CREATE TABLE IF NOT EXISTS accounts (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "login TEXT NOT NULL, " +
                "account_name TEXT NOT NULL, " +
                "date_added BIGINT NOT NULL, " +
                "time_added BIGINT NOT NULL, " +
                "favor BOOLEAN DEFAULT 0, " +
                "created_at DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                "updated_at DATETIME DEFAULT CURRENT_TIMESTAMP, " +
                "FOREIGN KEY (login) REFERENCES users(login) ON DELETE CASCADE, " +
                "UNIQUE(login, account_name))";

        String createOperationLogTable = "CREATE TABLE IF NOT EXISTS operation_log (" +
                "id INTEGER PRIMARY KEY AUTOINCREMENT, " +
                "login TEXT NOT NULL, " +
                "operation TEXT NOT NULL, " +
                "data_hash TEXT NOT NULL, " +
                "ip TEXT, " +
                "timestamp DATETIME DEFAULT CURRENT_TIMESTAMP)";

        try (Statement stmt = connection.createStatement()) {
            stmt.execute(createUsersTable);
            stmt.execute(createConfigsTable);
            stmt.execute(createOneTimeKeysTable);
            stmt.execute(createAccountsTable);
            stmt.execute(createOperationLogTable);
        }
    }

    public boolean canCreateOneTimeKey(String login) {
        String sql = "SELECT COUNT(*) FROM one_time_keys otk " +
                "JOIN configs c ON otk.config_id = c.id " +
                "WHERE c.login = ? AND DATE(otk.created_at) = DATE('now')";

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, login);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                int count = rs.getInt(1);
                return count < 10;
            }
        } catch (SQLException e) {
            System.err.println("Ошибка проверки лимита ключей: " + e.getMessage());
        }
        return false;
    }

    public boolean canImportConfig(String targetLogin) {
        String sql = "SELECT COUNT(*) FROM configs " +
                "WHERE login = ? AND DATE(created_at) = DATE('now')";

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, targetLogin);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                int count = rs.getInt(1);
                return count < 20;
            }
        } catch (SQLException e) {
            System.err.println("Ошибка проверки лимита импортов: " + e.getMessage());
        }
        return false;
    }

    public boolean isDuplicateOperation(String login, String operation, String dataHash) {
        String sql = "SELECT COUNT(*) FROM operation_log " +
                "WHERE login = ? AND operation = ? AND data_hash = ? " +
                "AND timestamp > datetime('now', '-5 minutes')";

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, login);
            pstmt.setString(2, operation);
            pstmt.setString(3, dataHash);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return rs.getInt(1) > 0;
            }
        } catch (SQLException e) {
            System.err.println("Ошибка проверки дубликата: " + e.getMessage());
        }
        return false;
    }

    public void logOperation(String login, String operation, String dataHash, String ip) {
        String sql = "INSERT INTO operation_log (login, operation, data_hash, ip) " +
                "VALUES (?, ?, ?, ?)";

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, login);
            pstmt.setString(2, operation);
            pstmt.setString(3, dataHash);
            pstmt.setString(4, ip);
            pstmt.executeUpdate();
            connection.commit();
        } catch (SQLException e) {
            System.err.println("Ошибка логирования операции: " + e.getMessage());
            rollbackQuietly();
        }
    }

    private String generatePermanentKey() {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder key = new StringBuilder("TF_PERM_");
        for (int i = 0; i < 24; i++) {
            key.append(chars.charAt(ThreadLocalRandom.current().nextInt(chars.length())));
        }
        return key.toString();
    }

    private String generateOneTimeKey() {
        String chars = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
        StringBuilder key = new StringBuilder("TF_OT_");
        for (int i = 0; i < 25; i++) {
            key.append(chars.charAt(ThreadLocalRandom.current().nextInt(chars.length())));
        }
        return key.toString();
    }

    public String getPermanentKey(String login, String configName) {
        if (!validateLogin(login) || !validateConfigName(configName)) {
            return null;
        }

        String sql = "SELECT permanent_key FROM configs WHERE login = ? AND config_name = ?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, login);
            pstmt.setString(2, configName);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                return rs.getString("permanent_key");
            }
        } catch (SQLException e) {
            System.err.println("Ошибка получения ключа: " + e.getMessage());
        }
        return null;
    }

    public List<String> createOneTimeKeys(String login, String configName, int keyCount, int maxUsesPerKey) {
        List<String> createdKeys = new ArrayList<>();

        if (!validateLogin(login) || !validateConfigName(configName)) {
            return createdKeys;
        }

        if (keyCount < 1) keyCount = 1;
        if (keyCount > 5) keyCount = 5;

        if (maxUsesPerKey < 1) maxUsesPerKey = 1;
        if (maxUsesPerKey > 10) maxUsesPerKey = 10;

        try {
            String configSql = "SELECT id FROM configs WHERE login = ? AND config_name = ?";
            PreparedStatement pstmt = connection.prepareStatement(configSql);
            pstmt.setString(1, login);
            pstmt.setString(2, configName);
            ResultSet rs = pstmt.executeQuery();

            if (rs.next()) {
                int configId = rs.getInt("id");
                pstmt.close();

                String insertSql = "INSERT INTO one_time_keys (config_id, key_value, max_uses) VALUES (?, ?, ?)";
                pstmt = connection.prepareStatement(insertSql);

                boolean success = false;
                for (int i = 0; i < keyCount; i++) {
                    String newKey = generateOneTimeKey();
                    pstmt.setInt(1, configId);
                    pstmt.setString(2, newKey);
                    pstmt.setInt(3, maxUsesPerKey);

                    if (pstmt.executeUpdate() > 0) {
                        createdKeys.add(newKey);
                        success = true;
                    }
                }

                if (success) {
                    connection.commit();
                }
            }
            pstmt.close();
        } catch (SQLException e) {
            System.err.println("Ошибка создания ключей: " + e.getMessage());
            rollbackQuietly();
        }

        return createdKeys;
    }

    public String createNewOneTimeKey(String login, String configName) {
        List<String> keys = createOneTimeKeys(login, configName, 1, 1);
        return keys.isEmpty() ? null : keys.getFirst();
    }

    public List<String> getOneTimeKeys(String login, String configName) {
        List<String> keys = new ArrayList<>();
        if (!validateLogin(login) || !validateConfigName(configName)) {
            return keys;
        }

        String sql = "SELECT otk.key_value, otk.use_count, otk.max_uses FROM configs c " +
                "JOIN one_time_keys otk ON c.id = otk.config_id " +
                "WHERE c.login = ? AND c.config_name = ? ORDER BY otk.created_at DESC";

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, login);
            pstmt.setString(2, configName);
            ResultSet rs = pstmt.executeQuery();

            while (rs.next()) {
                String key = rs.getString("key_value");
                int useCount = rs.getInt("use_count");
                int maxUses = rs.getInt("max_uses");
                boolean isUsed = useCount >= maxUses;

                keys.add(key + "|" + useCount + "/" + maxUses + "|");
            }
        } catch (SQLException e) {
            System.err.println("Ошибка получения ключей: " + e.getMessage());
        }
        return keys;
    }

    public boolean deleteOneTimeKey(String key) {
        if (!validateShareKey(key)) {
            return false;
        }

        String sql = "DELETE FROM one_time_keys WHERE key_value = ?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, key);
            boolean deleted = pstmt.executeUpdate() > 0;
            if (deleted) {
                connection.commit();
            }
            return deleted;
        } catch (SQLException e) {
            System.err.println("Ошибка удаления ключа: " + e.getMessage());
            rollbackQuietly();
            return false;
        }
    }

    public boolean deleteAllUsedOneTimeKeysForConfig(String login, String configName) {
        if (!validateLogin(login) || !validateConfigName(configName)) {
            return false;
        }

        String sql = "DELETE FROM one_time_keys " +
                "WHERE use_count >= max_uses " +
                "AND config_id = (" +
                "    SELECT id FROM configs " +
                "    WHERE login = ? AND config_name = ?" +
                ")";

        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, login);
            pstmt.setString(2, configName);
            int deletedCount = pstmt.executeUpdate();
            if (deletedCount > 0) {
                connection.commit();
            }
            return deletedCount > 0;
        } catch (SQLException e) {
            System.err.println("Ошибка удаления использованных ключей для конфига: " + e.getMessage());
            rollbackQuietly();
            return false;
        }
    }

    public boolean saveConfig(String login, String configName, String configData) {
        if (!validateLogin(login) || !validateConfigName(configName) ||
                !validateNoSqlInjection(configData)) {
            return false;
        }

        saveUser(login);

        try {
            String checkSql = "SELECT COUNT(*) FROM configs WHERE login = ? AND config_name = ?";
            PreparedStatement pstmt = connection.prepareStatement(checkSql);
            pstmt.setString(1, login);
            pstmt.setString(2, configName);
            ResultSet rs = pstmt.executeQuery();

            boolean exists = rs.next() && rs.getInt(1) > 0;
            pstmt.close();

            if (exists) {
                String updateSql = "UPDATE configs SET config_data = ?, updated_at = CURRENT_TIMESTAMP " +
                        "WHERE login = ? AND config_name = ?";
                pstmt = connection.prepareStatement(updateSql);
                pstmt.setString(1, configData);
                pstmt.setString(2, login);
                pstmt.setString(3, configName);
            } else {
                String insertSql = "INSERT INTO configs (login, config_name, owner_name, config_data, permanent_key) " +
                        "VALUES (?, ?, ?, ?, ?)";
                pstmt = connection.prepareStatement(insertSql);
                pstmt.setString(1, login);
                pstmt.setString(2, configName);
                pstmt.setString(3, login);
                pstmt.setString(4, configData);
                pstmt.setString(5, generatePermanentKey());
            }

            boolean success = pstmt.executeUpdate() > 0;
            pstmt.close();

            if (success) {
                connection.commit();
            }
            return success;
        } catch (SQLException e) {
            System.err.println("Ошибка сохранения конфига: " + e.getMessage());
            rollbackQuietly();
            return false;
        }
    }

    public ShareKeyType validateKeyAndGetType(String key) {
        if (!validateShareKey(key)) {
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
        if (!validateShareKey(shareKey) || !validateLogin(targetLogin)) {
            return null;
        }

        ShareKeyType keyType = validateKeyAndGetType(shareKey);
        if (keyType == null) {
            return null;
        }

        try {
            if (keyType == ShareKeyType.PERMANENT) {
                return importUsingPermanentKey(shareKey, targetLogin, newConfigName);
            } else {
                return importUsingOneTimeKey(shareKey, targetLogin, newConfigName);
            }
        } catch (SQLException e) {
            System.err.println("Ошибка импорта конфига: " + e.getMessage());
            rollbackQuietly();
            return null;
        }
    }

    private String importUsingPermanentKey(String shareKey, String targetLogin, String newConfigName) throws SQLException {
        String sql = "SELECT login, config_name, config_data FROM configs WHERE permanent_key = ?";

        PreparedStatement pstmt = connection.prepareStatement(sql);
        pstmt.setString(1, shareKey);
        ResultSet rs = pstmt.executeQuery();

        if (rs.next()) {
            String originalLogin = rs.getString("login");
            String originalConfigName = rs.getString("config_name");
            String configData = rs.getString("config_data");
            pstmt.close();

            return importConfig(originalLogin, originalConfigName, configData, targetLogin, newConfigName);
        }
        pstmt.close();
        return null;
    }

    private String importUsingOneTimeKey(String shareKey, String targetLogin, String newConfigName) throws SQLException {
        String sql = "SELECT c.login, c.config_name, c.config_data, otk.id as key_id, otk.use_count, otk.max_uses " +
                "FROM configs c " +
                "JOIN one_time_keys otk ON c.id = otk.config_id " +
                "WHERE otk.key_value = ?";

        PreparedStatement pstmt = connection.prepareStatement(sql);
        pstmt.setString(1, shareKey);
        ResultSet rs = pstmt.executeQuery();

        if (rs.next()) {
            int useCount = rs.getInt("use_count");
            int maxUses = rs.getInt("max_uses");

            if (useCount >= maxUses) {
                pstmt.close();
                return null;
            }

            String originalLogin = rs.getString("login");
            String originalConfigName = rs.getString("config_name");
            String configData = rs.getString("config_data");
            int keyId = rs.getInt("key_id");
            pstmt.close();

            String imported = importConfig(originalLogin, originalConfigName, configData, targetLogin, newConfigName);
            if (imported != null) {
                PreparedStatement updateStmt = connection.prepareStatement(
                        "UPDATE one_time_keys SET use_count = use_count + 1, used_at = CURRENT_TIMESTAMP WHERE id = ?");
                updateStmt.setInt(1, keyId);
                updateStmt.executeUpdate();
                updateStmt.close();
            }
            return imported;
        }
        pstmt.close();
        return null;
    }

    private String importConfig(String originalLogin, String originalConfigName,
                                String configData, String targetLogin, String newConfigName) throws SQLException {

        String finalConfigName;
        if (newConfigName != null && validateConfigName(newConfigName)) {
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

        String insertSql = "INSERT INTO configs (login, config_name, owner_name, config_data, permanent_key) " +
                "VALUES (?, ?, ?, ?, ?)";

        PreparedStatement pstmt = connection.prepareStatement(insertSql);
        pstmt.setString(1, targetLogin);
        pstmt.setString(2, finalConfigName);
        pstmt.setString(3, originalLogin);
        pstmt.setString(4, configData);
        pstmt.setString(5, generatePermanentKey());

        int rows = pstmt.executeUpdate();
        pstmt.close();

        if (rows > 0) {
            connection.commit();
            return finalConfigName + "|" + originalLogin;
        }
        return null;
    }

    public boolean configExists(String login, String configName) {
        if (!validateLogin(login) || !validateConfigName(configName)) {
            return false;
        }

        String sql = "SELECT COUNT(*) FROM configs WHERE login = ? AND config_name = ?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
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
        if (!validateLogin(login)) {
            return false;
        }

        String sql = "INSERT OR IGNORE INTO users (login) VALUES (?)";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, login);
            boolean saved = pstmt.executeUpdate() > 0;
            if (saved) {
                connection.commit();
            }
            return saved;
        } catch (SQLException e) {
            System.err.println("Ошибка сохранения пользователя: " + e.getMessage());
            rollbackQuietly();
            return false;
        }
    }

    public String loadConfig(String login, String configName) {
        if (!validateLogin(login) || !validateConfigName(configName)) {
            return null;
        }

        String sql = "SELECT config_data FROM configs WHERE login = ? AND config_name = ?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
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
        if (!validateLogin(login)) {
            return configs;
        }

        String sql = "SELECT config_name FROM configs WHERE login = ? ORDER BY updated_at DESC";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, login);
            ResultSet rs = pstmt.executeQuery();
            while (rs.next()) {
                configs.add(rs.getString("config_name"));
            }
        } catch (SQLException e) {
            System.err.println("Ошибка получения списка: " + e.getMessage());
        }
        return configs;
    }

    public String getConfigInfo(String login, String configName) {
        if (!validateLogin(login) || !validateConfigName(configName)) {
            return null;
        }

        String sql = "SELECT login, owner_name, updated_at FROM configs WHERE login = ? AND config_name = ?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, login);
            pstmt.setString(2, configName);
            ResultSet rs = pstmt.executeQuery();
            if (rs.next()) {
                String author = rs.getString("login");
                String owner = rs.getString("owner_name");
                String updated = rs.getString("updated_at");
                return author + "|" + (owner != null ? owner : author) + "|" + updated;
            }
        } catch (SQLException e) {
            System.err.println("Ошибка получения информации: " + e.getMessage());
        }
        return null;
    }

    public boolean deleteConfig(String login, String configName) {
        if (!validateLogin(login) || !validateConfigName(configName)) {
            return false;
        }

        String sql = "DELETE FROM configs WHERE login = ? AND config_name = ?";
        try (PreparedStatement pstmt = connection.prepareStatement(sql)) {
            pstmt.setString(1, login);
            pstmt.setString(2, configName);
            boolean deleted = pstmt.executeUpdate() > 0;
            if (deleted) {
                connection.commit();
            }
            return deleted;
        } catch (SQLException e) {
            System.err.println("Ошибка удаления конфига: " + e.getMessage());
            rollbackQuietly();
            return false;
        }
    }

    private boolean validateLogin(String login) {
        if (login == null || login.trim().isEmpty()) return false;
        login = login.trim();
        if (login.length() < 3 || login.length() > 20) return false;
        if (!login.matches("^[a-zA-Z0-9_]+$")) return false;
        return validateNoSqlInjection(login);
    }

    private boolean validateConfigName(String configName) {
        if (configName == null || configName.trim().isEmpty()) return false;
        configName = configName.trim();
        if (configName.length() < 1 || configName.length() > 50) return false;
        if (!configName.matches("^[a-zA-Z0-9_\\- ]+$")) return false;
        return validateNoSqlInjection(configName);
    }

    private boolean validateShareKey(String key) {
        if (key == null || key.trim().isEmpty()) return false;
        key = key.trim();
        if (!key.matches("^(TF_PERM_[a-zA-Z0-9]{24}|TF_OT_[a-zA-Z0-9]{25})$")) return false;
        return validateNoSqlInjection(key);
    }

    private boolean validateNoSqlInjection(String input) {
        if (input == null) return false;
        String lower = input.toLowerCase();
        if (lower.contains("'") || lower.contains("\"") || lower.contains(";") || lower.contains("--")) {
            return false;
        }
        String[] dangerous = {"select", "insert", "update", "delete", "drop", "union", "exec", "declare", "truncate"};
        for (String word : dangerous) {
            if (lower.contains(word)) {
                return false;
            }
        }
        return true;
    }

    private void rollbackQuietly() {
        try {
            connection.rollback();
        } catch (SQLException e) {
            System.err.println("Ошибка при откате транзакции: " + e.getMessage());
        }
    }

    public void close() {
        try {
            if (connection != null && !connection.isClosed()) {
                connection.close();
            }
        } catch (SQLException e) {
            System.err.println("Ошибка закрытия соединения: " + e.getMessage());
        }
    }

    public static class ConfigInfo {
        private String configName;
        private String author;
        private String ownerName;
        private String createdAt;
        private String configData;
        private ShareKeyType keyType;

        public ConfigInfo(String configName, String author, String ownerName,
                          String createdAt, String configData, ShareKeyType keyType) {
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

        @Override
        public String toString() {
            if (configName != null) {
                return configName + "|" + author + "|" + (ownerName != null ? ownerName : author) + "|" + createdAt;
            }
            return author + "|" + (ownerName != null ? ownerName : author) + "|" + createdAt;
        }
    }
}