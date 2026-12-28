package com.narayam.auth;

import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;

@Entity
@Table(name = "users")
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    private String username;
    private String passwordHash;
    private String displayName;

    @Enumerated(EnumType.STRING)
    private Role role;

    private boolean active;
    private Instant createdAt;
    private Instant updatedAt;

    @Version
    private Integer version;

    protected User() {
    }

    static User create(String username, String passwordHash, String displayName, Role role, Instant now) {
        User user = new User();
        user.username = username;
        user.passwordHash = passwordHash;
        user.displayName = displayName;
        user.role = role;
        user.active = true;
        user.createdAt = now;
        user.updatedAt = now;
        return user;
    }

    /** Users are never deleted, only deactivated. */
    void update(String newDisplayName, Role newRole, boolean newActive, Instant now) {
        this.displayName = newDisplayName;
        this.role = newRole;
        this.active = newActive;
        this.updatedAt = now;
    }

    public Integer getId() {
        return id;
    }

    public String getUsername() {
        return username;
    }

    public String getPasswordHash() {
        return passwordHash;
    }

    public String getDisplayName() {
        return displayName;
    }

    public Role getRole() {
        return role;
    }

    public boolean isActive() {
        return active;
    }

    public Integer getVersion() {
        return version;
    }

    public void changePassword(String newHash, Instant now) {
        this.passwordHash = newHash;
        this.updatedAt = now;
    }
}
