package com.narayam.audit;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

/** One append-only row. Database triggers also reject updates and deletes. */
@Entity
@Immutable
@Table(name = "audit_logs")
public class AuditLog {

    public enum Action {
        CREATE, UPDATE, DEACTIVATE, DELETE, CANCEL, PRINT, SETUP, LOGIN, LOGOUT,
        PASSWORD_CHANGE, PASSWORD_RESET, IMPORT, BACKUP, RESTORE
    }

    public enum EntityType {
        USER, SETTINGS, DEITY, CATEGORY, POOJA, CALENDAR_ENTRY, RECEIPT, BOOKING,
        OCCURRENCE, CLOSURE, BACKUP
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Integer id;

    @Column(updatable = false, nullable = false)
    private Instant occurredAt;

    @Column(updatable = false)
    private Integer userId;

    @Column(updatable = false, nullable = false)
    private String username;

    @Column(updatable = false, nullable = false)
    private String role;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false, nullable = false)
    private Action action;

    @Enumerated(EnumType.STRING)
    @Column(updatable = false, nullable = false)
    private EntityType entityType;

    @Column(updatable = false)
    private String entityId;

    @Column(updatable = false)
    private String beforeJson;

    @Column(updatable = false)
    private String afterJson;

    @Column(updatable = false)
    private String reason;

    protected AuditLog() {
    }

    AuditLog(Instant occurredAt, Integer userId, String username, String role, Action action,
            EntityType entityType, String entityId, String beforeJson, String afterJson, String reason) {
        this.occurredAt = occurredAt;
        this.userId = userId;
        this.username = username;
        this.role = role;
        this.action = action;
        this.entityType = entityType;
        this.entityId = entityId;
        this.beforeJson = beforeJson;
        this.afterJson = afterJson;
        this.reason = reason;
    }

    public Integer getId() {
        return id;
    }

    public Instant getOccurredAt() {
        return occurredAt;
    }

    public String getUsername() {
        return username;
    }

    public String getRole() {
        return role;
    }

    public Action getAction() {
        return action;
    }

    public EntityType getEntityType() {
        return entityType;
    }

    public String getEntityId() {
        return entityId;
    }

    public String getBeforeJson() {
        return beforeJson;
    }

    public String getAfterJson() {
        return afterJson;
    }

    public String getReason() {
        return reason;
    }
}
