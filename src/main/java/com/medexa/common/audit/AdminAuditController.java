package com.medexa.common.audit;

import com.medexa.common.api.ApiResponse;
import com.medexa.common.audit.AuditService.AuditLogResponse;
import com.medexa.config.OpenApiConfig;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/admin/audit-logs")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Admin Audit Logs", description = "Platform security and business operation audit trail")
public class AdminAuditController {

    private final AuditService auditService;

    @GetMapping
    @Operation(summary = "Search paginated audit logs by actor, action, entity, or time range")
    public ApiResponse<List<AuditLogResponse>> list(
            @RequestParam(required = false) Long actorUserId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) String entityId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) Instant to,
            @RequestParam(required = false) String q,
            Pageable pageable) {
        Page<AuditLogResponse> page = auditService.search(
                actorUserId, action, entityType, entityId, from, to, q, pageable
        );
        return ApiResponse.paged("Audit logs fetched.", page);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single audit log record")
    public ApiResponse<AuditLogResponse> getOne(@PathVariable Long id) {
        return ApiResponse.ok(auditService.getById(id));
    }
}
