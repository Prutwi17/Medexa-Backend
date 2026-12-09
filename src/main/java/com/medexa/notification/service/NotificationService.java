package com.medexa.notification.service;

import com.medexa.common.exception.ResourceNotFoundException;
import com.medexa.notification.Notification;
import com.medexa.notification.NotificationRepository;
import com.medexa.notification.NotificationType;
import com.medexa.notification.dto.NotificationDtos.NotificationResponse;
import com.medexa.notification.dto.NotificationDtos.UnreadCountResponse;
import com.medexa.notification.service.NotificationEmailDispatcher.NotificationEmailEvent;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notificationRepository;
    private final ApplicationEventPublisher eventPublisher;

    @Transactional
    public NotificationResponse send(
            Long userId,
            NotificationType type,
            String title,
            String message,
            String referenceType,
            Long referenceId) {
        String typeName = type != null ? type.name() : NotificationType.GENERAL.name();
        return send(userId, typeName, title, message, referenceType, referenceId);
    }

    @Transactional
    public NotificationResponse send(
            Long userId,
            NotificationType type,
            String title,
            String message) {
        return send(userId, type, title, message, null, null);
    }

    @Transactional
    public NotificationResponse sendAndEmail(
            Long userId,
            NotificationType type,
            String title,
            String message,
            String referenceType,
            Long referenceId) {
        NotificationResponse saved = send(userId, type, title, message, referenceType, referenceId);
        eventPublisher.publishEvent(new NotificationEmailEvent(userId, title, message));
        return saved;
    }

    @Transactional
    public NotificationResponse send(
            Long userId,
            String notificationType,
            String title,
            String message,
            String referenceType,
            Long referenceId) {
        Notification notification = Notification.builder()
                .userId(userId)
                .notificationType(truncate(
                        notificationType != null && !notificationType.isBlank()
                                ? notificationType.trim()
                                : NotificationType.GENERAL.name(),
                        60))
                .title(truncate(title, 200))
                .message(truncate(message, 1000))
                .read(false)
                .referenceType(referenceType != null ? truncate(referenceType, 60) : null)
                .referenceId(referenceId)
                .createdAt(Instant.now())
                .build();
        return NotificationResponse.from(notificationRepository.save(notification));
    }

    @Transactional(readOnly = true)
    public Page<NotificationResponse> listForUser(Long userId, Pageable pageable) {
        return notificationRepository.findByUserIdOrderByCreatedAtDesc(userId, pageable)
                .map(NotificationResponse::from);
    }

    @Transactional
    public NotificationResponse markAsRead(Long userId, Long notificationId) {
        Notification notification = notificationRepository.findByIdAndUserId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found."));
        if (!notification.isRead()) {
            notification.setRead(true);
            notification = notificationRepository.save(notification);
        }
        return NotificationResponse.from(notification);
    }

    @Transactional
    public int markAllRead(Long userId) {
        return notificationRepository.markAllRead(userId);
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse getUnreadCount(Long userId) {
        return new UnreadCountResponse(notificationRepository.countByUserIdAndReadFalse(userId));
    }

    private String truncate(String value, int maxLen) {
        if (value == null) {
            return "";
        }
        return value.length() <= maxLen ? value : value.substring(0, maxLen);
    }
}
