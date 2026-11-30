package com.medexa.notification.dto;

import com.medexa.notification.Notification;
import java.time.Instant;

public final class NotificationDtos {

    private NotificationDtos() {
    }

    public record NotificationResponse(
            Long id,
            Long userId,
            String notificationType,
            String title,
            String message,
            boolean read,
            String referenceType,
            Long referenceId,
            Instant createdAt
    ) {
        public static NotificationResponse from(Notification n) {
            return new NotificationResponse(
                    n.getId(),
                    n.getUserId(),
                    n.getNotificationType(),
                    n.getTitle(),
                    n.getMessage(),
                    n.isRead(),
                    n.getReferenceType(),
                    n.getReferenceId(),
                    n.getCreatedAt()
            );
        }
    }

    public record UnreadCountResponse(long unreadCount) {
    }
}
