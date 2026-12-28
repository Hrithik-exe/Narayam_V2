package com.narayam.audit;

import com.narayam.common.ApiException;
import com.narayam.common.ErrorCode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/audit")
@PreAuthorize("hasAnyRole('ADMIN','AUDITOR')")
public class AuditController {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final Instant EARLIEST = Instant.EPOCH;
    private static final Instant LATEST = Instant.parse("9999-12-31T23:59:59Z");
    private static final int MAX_SIZE = 200;

    record Entry(Integer id, Instant occurredAt, String username, String role, AuditLog.Action action,
            AuditLog.EntityType entityType, String entityId, String beforeJson, String afterJson, String reason) {
        static Entry of(AuditLog a) {
            return new Entry(a.getId(), a.getOccurredAt(), a.getUsername(), a.getRole(), a.getAction(),
                    a.getEntityType(), a.getEntityId(), a.getBeforeJson(), a.getAfterJson(), a.getReason());
        }
    }

    record Entries(List<Entry> items, int page, int size, long totalItems) {
    }

    private final AuditLogRepository logs;

    public AuditController(AuditLogRepository logs) {
        this.logs = logs;
    }

    /** from and to are IST business dates, both inclusive. */
    @GetMapping
    Entries search(
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(required = false) Integer userId,
            @RequestParam(required = false) AuditLog.Action action,
            @RequestParam(required = false) AuditLog.EntityType entityType,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        if (page < 0 || size < 1 || size > MAX_SIZE || !inRange(from) || !inRange(to)
                || (from != null && to != null && from.isAfter(to))) {
            throw new ApiException(ErrorCode.VALIDATION_FAILED);
        }
        Page<AuditLog> found = logs.search(
                from == null ? EARLIEST : startOfDay(from),
                to == null ? LATEST : startOfDay(to.plusDays(1)),
                action == null ? List.of(AuditLog.Action.values()) : List.of(action),
                entityType == null ? List.of(AuditLog.EntityType.values()) : List.of(entityType),
                userId,
                PageRequest.of(page, size));
        return new Entries(found.stream().map(Entry::of).toList(), page, size, found.getTotalElements());
    }

    private static boolean inRange(LocalDate date) {
        return date == null || (date.getYear() >= 2000 && date.getYear() <= 9998);
    }

    private static Instant startOfDay(LocalDate date) {
        return date.atStartOfDay(IST).toInstant();
    }
}
