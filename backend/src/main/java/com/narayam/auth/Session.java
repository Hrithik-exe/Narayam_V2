package com.narayam.auth;

import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "sessions")
public class Session {

    @Id
    private String tokenHash;

    private Integer userId;
    private String csrfToken;
    private Instant createdAt;
    private Instant lastSeenAt;
    private Instant expiresAt;

    protected Session() {
    }

    Session(String tokenHash, Integer userId, String csrfToken, Instant now, Instant expiresAt) {
        this.tokenHash = tokenHash;
        this.userId = userId;
        this.csrfToken = csrfToken;
        this.createdAt = now;
        this.lastSeenAt = now;
        this.expiresAt = expiresAt;
    }

    public Integer getUserId() {
        return userId;
    }

    public String getCsrfToken() {
        return csrfToken;
    }

    public Instant getLastSeenAt() {
        return lastSeenAt;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    void touch(Instant now) {
        this.lastSeenAt = now;
    }
}
