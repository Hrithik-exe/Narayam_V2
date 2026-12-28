package com.narayam.audit;

import com.narayam.auth.AuthService;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.json.JsonMapper;

/** The only way to write audit rows. There is no update or delete. */
@Service
public class AuditService {

    private static final List<String> SECRET_KEY_PARTS = List.of("password", "hash", "token", "secret", "csrf");

    private final AuditLogRepository logs;
    private final JsonMapper json;

    public AuditService(AuditLogRepository logs, JsonMapper json) {
        this.logs = logs;
        this.json = json;
    }

    /**
     * Joins the caller's transaction, so the row commits or rolls back with the change.
     * Keep the default propagation: the pool has one connection, so REQUIRES_NEW would hang.
     *
     * @param actor  the user acting, or null for the system itself
     * @param before object or map before the change, or null
     * @param after  object or map after the change, or null
     * @param reason free text stored as given; never put a secret in it
     */
    @Transactional
    public void record(AuthService.Principal actor, AuditLog.Action action, AuditLog.EntityType entityType,
            String entityId, Object before, Object after, String reason) {
        logs.save(new AuditLog(
                Instant.now(),
                actor == null ? null : actor.id(),
                actor == null ? "system" : actor.username(),
                actor == null ? "SYSTEM" : actor.role().name(),
                Objects.requireNonNull(action),
                Objects.requireNonNull(entityType),
                Objects.requireNonNull(entityId),
                toSafeJson(before),
                toSafeJson(after),
                reason));
    }

    /** Serialises and drops any field whose name looks like a credential, at every depth. */
    private String toSafeJson(Object value) {
        if (value == null) {
            return null;
        }
        Object tree = json.readValue(json.writeValueAsString(value), Object.class);
        // A bare string or number has no field name to check, so it is not accepted
        if (!(tree instanceof Map<?, ?> || tree instanceof List<?>)) {
            throw new IllegalArgumentException("AUDIT_DETAIL_MUST_BE_OBJECT");
        }
        scrub(tree);
        return json.writeValueAsString(tree);
    }

    private static void scrub(Object node) {
        if (node instanceof Map<?, ?> map) {
            map.keySet().removeIf(key -> isSecret(String.valueOf(key)));
            map.values().forEach(AuditService::scrub);
        } else if (node instanceof List<?> list) {
            list.forEach(AuditService::scrub);
        }
    }

    private static boolean isSecret(String key) {
        String lower = key.toLowerCase(Locale.ROOT);
        return SECRET_KEY_PARTS.stream().anyMatch(lower::contains);
    }
}
