package models;

import security.PasswordUtil;

public abstract class User {

    private final String userId;
    private String name;
    private final String username;
    private String passwordHash;

    /** The 4th argument is a PBKDF2 hash produced by {@link PasswordUtil#hash}, never a plain password. */
    public User(String userId, String name, String username, String passwordHash) {
        this.userId = userId;
        this.name = name;
        this.username = username;
        this.passwordHash = passwordHash;
    }

    public String getUserId() {
        return userId;
    }

    public String getName() {
        return name;
    }

    public void setName(String name) {
        this.name = name;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public void setPasswordHash(String passwordHash) {
        this.passwordHash = passwordHash;
    }

    /** Checks the supplied credentials against the stored salted hash. */
    public boolean checkCredentials(String username, String password) {
        return this.username.equals(username) && PasswordUtil.verify(password, passwordHash);
    }

    public abstract void displayDashboardHeader();

    public abstract String getRole();
}
