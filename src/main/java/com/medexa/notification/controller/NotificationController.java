package com.medexa.notification.controller;

import com.medexa.common.api.ApiResponse;
import com.medexa.config.OpenApiConfig;
import com.medexa.notification.dto.NotificationDtos.NotificationResponse;
import com.medexa.notification.dto.NotificationDtos.UnreadCountResponse;
import com.medexa.notification.service.NotificationService;
import com.medexa.security.MedexaUserPrincipal;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/notifications")
@RequiredArgsConstructor
@SecurityRequirement(name = OpenApiConfig.BEARER_AUTH_SCHEME)
@Tag(name = "Notifications", description = "In-app notifications and unread inbox counters")
public class NotificationController {

    private final NotificationService notificationService;

    @GetMapping
    @Operation(summary = "List notifications for the authenticated user")
    public ApiResponse<List<NotificationResponse>> list(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            Pageable pageable) {
        Page<NotificationResponse> page = notificationService.listForUser(principal.getUserId(), pageable);
        return ApiResponse.paged("Notifications fetched.", page);
    }

    @GetMapping("/unread-count")
    @Operation(summary = "Get unread notification count for the authenticated user")
    public ApiResponse<UnreadCountResponse> unreadCount(
            @AuthenticationPrincipal MedexaUserPrincipal principal) {
        return ApiResponse.ok(notificationService.getUnreadCount(principal.getUserId()));
    }

    @PutMapping("/{id}/read")
    @Operation(summary = "Mark a specific notification as read")
    public ApiResponse<NotificationResponse> markAsRead(
            @AuthenticationPrincipal MedexaUserPrincipal principal,
            @PathVariable Long id) {
        return ApiResponse.ok(
                "Notification marked as read.",
                notificationService.markAsRead(principal.getUserId(), id)
        );
    }

    @PutMapping("/read-all")
    @Operation(summary = "Mark all unread notifications as read")
    public ApiResponse<Map<String, Integer>> markAllRead(
            @AuthenticationPrincipal MedexaUserPrincipal principal) {
        int updated = notificationService.markAllRead(principal.getUserId());
        return ApiResponse.ok("All notifications marked as read.", Map.of("updatedCount", updated));
    }
}
