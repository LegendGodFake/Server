package ru.weximus;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;
import org.springframework.web.filter.CorsFilter;
import ru.weximus.dataBase.SecureDataBaseManager;
import ru.weximus.model.AccountDTO;
import ru.weximus.security.AuthFilter;
import ru.weximus.security.RateLimitFilter;

import java.util.List;

@SpringBootApplication
@RestController
@Configuration
public class ToffiServerApplication {

    private SecureDataBaseManager dbManager;

    public final static String SALT = System.getenv("TOFFI_SALT") != null ?
            System.getenv("TOFFI_SALT") : "KjH7sP9mN3bV5cX8zQ2wE4rT6yU1iO0pL";

    public final static String SECRET_KEY = System.getenv("TOFFI_SECRET_KEY") != null ?
            System.getenv("TOFFI_SECRET_KEY") : "Ae$8kLp#2qF9jM5nR3tW7yZ1xB4vG6hN8";

    public static void main(String[] args) {
        SpringApplication.run(ToffiServerApplication.class, args);
    }

    @Bean
    public SecureDataBaseManager dataBaseManager() {
        return dbManager = new SecureDataBaseManager();
    }

    @Bean
    public FilterRegistrationBean<CorsFilter> corsFilter() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
        CorsConfiguration config = new CorsConfiguration();
        config.setAllowCredentials(true);
        config.addAllowedOriginPattern("*");
        config.addAllowedHeader("*");
        config.addAllowedMethod("*");
        config.addExposedHeader("X-Token");
        config.addExposedHeader("X-Timestamp");
        config.addExposedHeader("X-Signature");
        source.registerCorsConfiguration("/**", config);

        FilterRegistrationBean<CorsFilter> bean = new FilterRegistrationBean<>(new CorsFilter(source));
        bean.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return bean;
    }

    @Bean
    public FilterRegistrationBean<AuthFilter> authFilterRegistration(AuthFilter authFilter) {
        FilterRegistrationBean<AuthFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(authFilter);
        registration.addUrlPatterns("/*");
        registration.setName("authFilter");
        registration.setOrder(1);
        return registration;
    }

    @Bean
    public FilterRegistrationBean<RateLimitFilter> rateLimitFilterRegistration(RateLimitFilter rateLimitFilter) {
        FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>();
        registration.setFilter(rateLimitFilter);
        registration.addUrlPatterns("/*");
        registration.setName("rateLimitFilter");
        registration.setOrder(0);
        return registration;
    }

    @Bean
    public AuthFilter authFilter() {
        return new AuthFilter();
    }

    @Bean
    public RateLimitFilter rateLimitFilter() {
        return new RateLimitFilter();
    }

    @GetMapping("/health")
    public ResponseEntity<String> healthCheck() {
        return ResponseEntity.ok("Server is running");
    }

    @PostMapping("/accounts/save")
    public ResponseEntity<String> saveAccount(
            @RequestParam("login") String login,
            @RequestParam("accountName") String accountName,
            @RequestParam(value = "favor", defaultValue = "false") boolean favor) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }
            if (accountName == null || accountName.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: ник аккаунта не может быть пустым");
            }

            boolean saved = dbManager.saveAccount(login.trim(), accountName.trim(), favor);
            return ResponseEntity.ok(saved ? "Аккаунт '" + accountName + "' сохранен"
                    : "Ошибка сохранения аккаунта");
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @GetMapping("/accounts/list")
    public ResponseEntity<List<AccountDTO>> listAccounts(@RequestParam("login") String login) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body(null);
            }

            List<AccountDTO> accounts = dbManager.getAccounts(login.trim());
            return ResponseEntity.ok(accounts);
        } catch (Exception e) {
            return ResponseEntity.status(500).body(null);
        }
    }

    @DeleteMapping("/accounts/delete")
    public ResponseEntity<String> deleteAccount(
            @RequestParam("login") String login,
            @RequestParam("accountName") String accountName) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }
            if (accountName == null || accountName.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: ник аккаунта не может быть пустым");
            }

            boolean deleted = dbManager.deleteAccount(login.trim(), accountName.trim());
            return ResponseEntity.ok(deleted ? "Аккаунт '" + accountName + "' удален"
                    : "Аккаунт не найден");
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @PutMapping("/accounts/favorite")
    public ResponseEntity<String> toggleFavorite(
            @RequestParam("login") String login,
            @RequestParam("accountName") String accountName,
            @RequestParam("favor") boolean favor) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }
            if (accountName == null || accountName.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: ник аккаунта не может быть пустым");
            }

            boolean updated = dbManager.updateAccountFavorite(login.trim(), accountName.trim(), favor);
            return ResponseEntity.ok(updated ? "Статус аккаунта обновлен"
                    : "Аккаунт не найден");
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @GetMapping("/save")
    public ResponseEntity<String> saveUser(@RequestParam String login) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }

            boolean saved = dbManager.saveUser(login.trim());
            if (saved) {
                return ResponseEntity.ok(login + ":save");
            } else {
                return ResponseEntity.ok(login + ":exits");
            }
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @PostMapping("/config/save")
    public ResponseEntity<String> saveConfig(
            @RequestParam("login") String login,
            @RequestParam("configName") String configName,
            @RequestBody String configData) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }
            if (configName == null || configName.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: название конфига не может быть пустым");
            }
            if (configData == null || configData.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: данные конфига не могут быть пустыми");
            }

            boolean saved = dbManager.saveConfig(login.trim(), configName.trim(), configData);
            return ResponseEntity.ok(saved ? "Конфиг '" + configName + "' успешно сохранен"
                    : "Ошибка сохранения конфига");
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @GetMapping("/config/load")
    public ResponseEntity<String> loadConfig(
            @RequestParam("login") String login,
            @RequestParam("configName") String configName) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }
            if (configName == null || configName.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: название конфига не может быть пустым");
            }

            String configData = dbManager.loadConfig(login.trim(), configName.trim());
            if (configData != null) {
                return ResponseEntity.ok(configData);
            } else {
                return ResponseEntity.ok("Конфиг не найден");
            }
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @GetMapping("/config/list")
    public ResponseEntity<String> listConfigs(@RequestParam("login") String login) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }

            var configs = dbManager.getConfigList(login.trim());
            if (configs.isEmpty()) {
                return ResponseEntity.ok("У вас нет сохраненных конфигов");
            }
            return ResponseEntity.ok(String.join("\n", configs));
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @GetMapping("/config/info")
    public ResponseEntity<String> getConfigInfo(
            @RequestParam("login") String login,
            @RequestParam("configName") String configName) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }
            if (configName == null || configName.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: название конфига не может быть пустым");
            }

            String info = dbManager.getConfigInfo(login.trim(), configName.trim());
            if (info != null) {
                return ResponseEntity.ok(info);
            } else {
                return ResponseEntity.ok("Конфиг не найден");
            }
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @DeleteMapping("/accounts/delete-all")
    public ResponseEntity<String> deleteAllAccounts(
            @RequestParam("login") String login) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }

            // Получаем все аккаунты
            List<AccountDTO> accounts = dbManager.getAccounts(login.trim());

            if (accounts.isEmpty()) {
                return ResponseEntity.ok("Нет аккаунтов для удаления");
            }

            // Удаляем все аккаунты
            boolean allDeleted = true;
            for (AccountDTO account : accounts) {
                boolean deleted = dbManager.deleteAccount(login.trim(), account.getAccountName());
                if (!deleted) {
                    allDeleted = false;
                }
            }

            return ResponseEntity.ok(allDeleted ?
                    "Все аккаунты успешно удалены" :
                    "Некоторые аккаунты не были удалены");
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @DeleteMapping("/accounts/delete-all-except-favorites")
    public ResponseEntity<String> deleteAllExceptFavorites(
            @RequestParam("login") String login) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }

            // Получаем все аккаунты
            List<AccountDTO> accounts = dbManager.getAccounts(login.trim());

            int deletedCount = 0;
            int totalCount = 0;

            for (AccountDTO account : accounts) {
                if (!account.isFavor()) {
                    totalCount++;
                    boolean deleted = dbManager.deleteAccount(login.trim(), account.getAccountName());
                    if (deleted) {
                        deletedCount++;
                    }
                }
            }

            if (totalCount == 0) {
                return ResponseEntity.ok("Нет не-избранных аккаунтов для удаления");
            }

            return ResponseEntity.ok("Удалено " + deletedCount + " из " + totalCount + " не-избранных аккаунтов");
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @DeleteMapping("/config/delete")
    public ResponseEntity<String> deleteConfig(
            @RequestParam("login") String login,
            @RequestParam("configName") String configName) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }
            if (configName == null || configName.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: название конфига не может быть пустым");
            }

            boolean deleted = dbManager.deleteConfig(login.trim(), configName.trim());
            if (deleted) {
                return ResponseEntity.ok().body("Конфиг '" + configName + "' успешно удален");
            } else {
                return ResponseEntity.ok().body("Конфиг '" + configName + "' не найден");
            }
        } catch (Exception e) {
            System.err.println("Ошибка в deleteConfig: " + e.getMessage());
            e.printStackTrace();
            return ResponseEntity.status(500).body("Внутренняя ошибка сервера: " + e.getMessage());
        }
    }

    @GetMapping("/config/share/get-permanent")
    public ResponseEntity<String> getPermanentKey(
            @RequestParam("login") String login,
            @RequestParam("configName") String configName) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }
            if (configName == null || configName.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: название конфига не может быть пустым");
            }

            String shareKey = dbManager.getPermanentKey(login.trim(), configName.trim());
            if (shareKey != null) {
                return ResponseEntity.ok(shareKey);
            } else {
                return ResponseEntity.ok("Конфиг не найден");
            }
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @PostMapping("/config/share/create-one-time")
    public ResponseEntity<String> createOneTimeKey(
            @RequestParam("login") String login,
            @RequestParam("configName") String configName,
            @RequestParam(value = "keyCount", required = false, defaultValue = "1") Integer keyCount,
            @RequestParam(value = "maxUses", required = false, defaultValue = "1") Integer maxUses) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }
            if (configName == null || configName.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: название конфига не может быть пустым");
            }

            List<String> createdKeys = dbManager.createOneTimeKeys(
                    login.trim(),
                    configName.trim(),
                    keyCount,
                    maxUses
            );

            if (createdKeys.isEmpty()) {
                return ResponseEntity.ok("Ошибка создания ключей или конфиг не найден");
            }

            StringBuilder response = new StringBuilder();
            for (int i = 0; i < createdKeys.size(); i++) {
                if (i > 0) {
                    response.append(":");
                }
                response.append(createdKeys.get(i));
            }

            return ResponseEntity.ok(response.toString());
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @GetMapping("/config/share/list-one-time")
    public ResponseEntity<String> listOneTimeKeys(
            @RequestParam("login") String login,
            @RequestParam("configName") String configName) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }
            if (configName == null || configName.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: название конфига не может быть пустым");
            }

            List<String> keys = dbManager.getOneTimeKeys(login.trim(), configName.trim());
            if (keys.isEmpty()) {
                return ResponseEntity.ok("Нет активных одноразовых ключей");
            } else {
                StringBuilder result = new StringBuilder();
                for (String key : keys) {
                    result.append(key).append(":");
                }
                return ResponseEntity.ok(result.toString());
            }
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @DeleteMapping("/config/share/delete-used-one-time")
    public ResponseEntity<String> deleteUsedOneTimeKeys(
            @RequestParam("login") String login,
            @RequestParam("configName") String configName) {
        try {
            if (login == null || login.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }
            if (configName == null || configName.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: имя конфига не может быть пустым");
            }

            boolean deleted = dbManager.deleteAllUsedOneTimeKeysForConfig(login.trim(), configName.trim());
            if (deleted) {
                return ResponseEntity.ok("Все использованные одноразовые ключи для конфига удалены");
            } else {
                return ResponseEntity.ok("Нет использованных ключей для удаления");
            }
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @DeleteMapping("/config/share/delete-one-time")
    public ResponseEntity<String> deleteOneTimeKey(@RequestParam("key") String key) {
        try {
            if (key == null || key.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: ключ не может быть пустым");
            }

            boolean deleted = dbManager.deleteOneTimeKey(key.trim());
            if (deleted) {
                return ResponseEntity.ok("Одноразовый ключ удален");
            } else {
                return ResponseEntity.ok("Ключ не найден или уже использован");
            }
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }

    @PostMapping("/config/share/import")
    public ResponseEntity<String> importConfigByShareKey(
            @RequestParam("key") String shareKey,
            @RequestParam("login") String targetLogin,
            @RequestParam(value = "newName", required = false) String newConfigName) {
        try {
            if (shareKey == null || shareKey.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: ключ не может быть пустым");
            }
            if (targetLogin == null || targetLogin.trim().isEmpty()) {
                return ResponseEntity.badRequest().body("Ошибка: логин не может быть пустым");
            }

            SecureDataBaseManager.ShareKeyType keyType = dbManager.validateKeyAndGetType(shareKey.trim());
            if (keyType == null) {
                return ResponseEntity.badRequest().body("Ошибка: неверный формат ключа. Используйте корректный ключ.");
            }

            String result = dbManager.importConfigFromShareKey(
                    shareKey.trim(),
                    targetLogin.trim(),
                    newConfigName
            );

            if (result != null) {
                String[] parts = result.split("\\|");
                String createdName = parts[0];
                String originalAuthor = parts[1];

                String keyTypeMessage;
                if (keyType == SecureDataBaseManager.ShareKeyType.ONE_TIME) {
                    keyTypeMessage = " (использован одноразовый ключ)";
                } else {
                    keyTypeMessage = " (использован постоянный ключ)";
                }

                return ResponseEntity.ok("Конфиг '" + createdName + "' импортирован от " + originalAuthor + keyTypeMessage);
            } else {
                if (keyType == SecureDataBaseManager.ShareKeyType.ONE_TIME) {
                    return ResponseEntity.ok("Конфиг не найден или ошибка импорта. Возможно, одноразовый ключ уже был использован или достиг лимита использований.");
                } else {
                    return ResponseEntity.ok("Конфиг не найден или ошибка импорта. Проверьте постоянный ключ.");
                }
            }
        } catch (Exception e) {
            return ResponseEntity.status(500).body("Ошибка сервера: " + e.getMessage());
        }
    }
}