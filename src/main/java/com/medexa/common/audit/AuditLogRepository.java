package com.medexa.common.audit;

import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {

    @Query("""
            SELECT a FROM AuditLog a
            WHERE (:actorUserId IS NULL OR a.actorUserId = :actorUserId)
              AND (:action IS NULL OR :action = '' OR UPPER(a.action) = UPPER(:action))
              AND (:entityType IS NULL OR :entityType = '' OR UPPER(a.entityType) = UPPER(:entityType))
              AND (:entityId IS NULL OR :entityId = '' OR a.entityId = :entityId)
              AND (:from IS NULL OR a.createdAt >= :from)
              AND (:to IS NULL OR a.createdAt <= :to)
              AND (:q IS NULL OR :q = ''
                   OR LOWER(a.action) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(a.entityType) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(a.actorName, '')) LIKE LOWER(CONCAT('%', :q, '%'))
                   OR LOWER(COALESCE(a.details, '')) LIKE LOWER(CONCAT('%', :q, '%')))
            ORDER BY a.createdAt DESC, a.id DESC
            """)
    Page<AuditLog> search(
            @Param("actorUserId") Long actorUserId,
            @Param("action") String action,
            @Param("entityType") String entityType,
            @Param("entityId") String entityId,
            @Param("from") Instant from,
            @Param("to") Instant to,
            @Param("q") String q,
            Pageable pageable);
}
