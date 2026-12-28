package com.narayam.audit;

import java.time.Instant;
import java.util.Collection;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Deliberately the bare Repository interface: it offers no update or delete. */
public interface AuditLogRepository extends Repository<AuditLog, Integer> {

    AuditLog save(AuditLog log);

    @Query(value = """
            select a from AuditLog a
            where a.occurredAt >= :from and a.occurredAt < :until
              and a.action in :actions and a.entityType in :entityTypes
              and (:userId is null or a.userId = :userId)
            order by a.occurredAt desc, a.id desc
            """,
            countQuery = """
            select count(a) from AuditLog a
            where a.occurredAt >= :from and a.occurredAt < :until
              and a.action in :actions and a.entityType in :entityTypes
              and (:userId is null or a.userId = :userId)
            """)
    Page<AuditLog> search(@Param("from") Instant from, @Param("until") Instant until,
            @Param("actions") Collection<AuditLog.Action> actions,
            @Param("entityTypes") Collection<AuditLog.EntityType> entityTypes,
            @Param("userId") Integer userId, Pageable pageable);
}
