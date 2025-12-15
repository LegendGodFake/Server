package ru.weximus.security;

import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

@Component
public class InputValidator {

    private static final Pattern SQL_INJECTION_PATTERN = Pattern.compile(
            "([';\"])|(--[\\r\\n]?)|(\\b(SELECT|INSERT|UPDATE|DELETE|DROP|UNION|EXEC|DECLARE|TRUNCATE)\\b)",
            Pattern.CASE_INSENSITIVE
    );

    private static final Pattern CONFIG_NAME_PATTERN = Pattern.compile("^[a-zA-Z0-9_\\- ]{1,50}$");
    private static final Pattern LOGIN_PATTERN = Pattern.compile("^[a-zA-Z0-9_]{3,20}$");
    private static final Pattern KEY_PATTERN = Pattern.compile("^(TF_PERM_[a-zA-Z0-9]{24}|TF_OT_[a-zA-Z0-9]{25})$");

    public boolean validateLogin(String login) {
        if (login == null) return false;
        return LOGIN_PATTERN.matcher(login.trim()).matches() &&
                !SQL_INJECTION_PATTERN.matcher(login).find();
    }

    public boolean validateConfigName(String configName) {
        if (configName == null) return false;
        return CONFIG_NAME_PATTERN.matcher(configName.trim()).matches() &&
                !SQL_INJECTION_PATTERN.matcher(configName).find();
    }

    public boolean validateShareKey(String key) {
        if (key == null) return false;
        return KEY_PATTERN.matcher(key.trim()).matches() &&
                !SQL_INJECTION_PATTERN.matcher(key).find();
    }

    public boolean validateNoSqlInjection(String input) {
        if (input == null) return false;
        return !SQL_INJECTION_PATTERN.matcher(input).find();
    }

    public String sanitizeInput(String input) {
        if (input == null) return "";
        return input.trim()
                .replace("'", "")
                .replace("\"", "")
                .replace(";", "")
                .replace("--", "");
    }
}