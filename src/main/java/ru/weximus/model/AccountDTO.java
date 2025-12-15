package ru.weximus.model;

import com.fasterxml.jackson.annotation.JsonProperty;

public class AccountDTO {

    private String accountName;
    private long dateAdded;
    private long timeAdded;
    private boolean favor;
    private String login;

    public AccountDTO() {}

    public AccountDTO(String accountName, long dateAdded, long timeAdded, boolean favor, String login) {
        this.accountName = accountName;
        this.dateAdded = dateAdded;
        this.timeAdded = timeAdded;
        this.favor = favor;
        this.login = login;
    }

    @JsonProperty("accountName")
    public String getAccountName() {
        return accountName;
    }

    public void setAccountName(String accountName) {
        this.accountName = accountName;
    }

    @JsonProperty("dateAdded")
    public long getDateAdded() {
        return dateAdded;
    }

    public void setDateAdded(long dateAdded) {
        this.dateAdded = dateAdded;
    }

    @JsonProperty("timeAdded")
    public long getTimeAdded() {
        return timeAdded;
    }

    public void setTimeAdded(long timeAdded) {
        this.timeAdded = timeAdded;
    }

    @JsonProperty("favor")
    public boolean isFavor() {
        return favor;
    }

    public void setFavor(boolean favor) {
        this.favor = favor;
    }

    @JsonProperty("login")
    public String getLogin() {
        return login;
    }

    public void setLogin(String login) {
        this.login = login;
    }

    @Override
    public String toString() {
        return accountName + "|" + dateAdded + "|" + timeAdded + "|" + favor;
    }

    public static AccountDTO fromString(String data, String login) {
        String[] parts = data.split("\\|");
        if (parts.length >= 4) {
            return new AccountDTO(
                    parts[0],
                    Long.parseLong(parts[1]),
                    Long.parseLong(parts[2]),
                    Boolean.parseBoolean(parts[3]),
                    login
            );
        }
        return null;
    }
}