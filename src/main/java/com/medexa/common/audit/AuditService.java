package com.medexa.common.audit;

import com.medexa.common.exception.ResourceNotFoundException;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository auditLogRepository;

    public record AuditLogResponse(
            Long id,
            Long actorUserId,
            String actorRole,
            String actorName,
            String action,
            String entityType,
            String entityId,
            String details,
            String ipAddress,
            Instant createdAt
    ) {
        public static AuditLogResponse from(AuditLog a) {
            return new AuditLogResponse(
                    a.getId(),
                    a.getActorUserId(),
                    a.getActorRole(),
                    a.getActorName(),
                    a.getAction(),
                    a.getEntityType(),
                    a.getEntityId(),
                    a.getDetails(),
                    a.getIpAddress(),
                    a.getCreatedAt()
            );
        }
    }

    @Transactional
    public AuditLogResponse log(
            Long actorUserId,
            String actorRole,
            String actorName,
            String action,
            String entityType,
            Long entityId,
            String details,
            String ipAddress) {
        return log(
                actorUserId,
                actorRole,
                actorName,
                action,
                entityType,
                entityId != null ? String.valueOf(entityId) : null,
                details,
                ipAddress
        );
    }

    @Transactional
    public AuditLogResponse log(
            Long actorUserId,
            String actorRole,
            String actorName,
            String action,
            String entityType,
            String entityId,
            String details) {
        return log(actorUserId, actorRole, actorName, action, entityType, entityId, details, null);
    }

    @Transactional
    public AuditLogResponse log(
            Long actorUserId,
            String actorRole,
            String actorName,
            String action,
            String entityType,
            String entityId,
            String details,
            String ipAddress) {
        AuditLog entry = AuditLog.builder()
                .actorUserId(actorUserId)
                .actorRole(truncate(actorRole, 30))
                .actorName(truncate(actorName, 150))
                .action(truncate(action, 120))
                .entityType(truncate(entityType, 80))
                .entityId(truncate(entityId, 80))
                .details(truncate(details, 2000))
                .ipAddress(truncate(ipAddress, 64))
                .createdAt(Instant.now())
                .build();
        return AuditLogResponse.from(auditLogRepository.save(entry));
    }

    @Transactional(readOnly = true)
    public Page<AuditLogResponse> search(
            Long actorUserId,
            String action,
            String entityType,
            String entityId,
            Instant from,
            Instant to,
            String q,
            Pageable pageable) {
        return auditLogRepository.search(actorUserId, action, entityType, entityId, from, to, q, pageable)
                .map(AuditLogResponse::from);
    }

    @Transactional(readOnly = true)
    public AuditLogResponse getById(Long id) {
        AuditLog log = auditLogRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Audit log entry not found."));
        return AuditLogResponse.from(log);
    }

    private String truncate(String value, int maxLen) {
        if (value == null) {
            return null;
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
