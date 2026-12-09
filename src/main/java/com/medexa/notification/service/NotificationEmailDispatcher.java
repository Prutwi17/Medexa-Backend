package com.medexa.notification.service;

import com.medexa.auth.config.MailProperties;
import com.medexa.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationEmailDispatcher {

    public record NotificationEmailEvent(Long userId, String subject, String body) {
    }

    private final UserRepository userRepository;
    private final ObjectProvider<JavaMailSender> mailSenderProvider;
    private final MailProperties mailProperties;

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT, fallbackExecution = true)
    public void onNotificationEmail(NotificationEmailEvent event) {
        try {
            JavaMailSender mailSender = mailSenderProvider.getIfAvailable();
            if (!mailProperties.isEnabled() || mailSender == null) {
                return;
            }
            userRepository.findById(event.userId()).ifPresent(user -> {
                if (user.getEmail() != null && !user.getEmail().isBlank()) {
                    SimpleMailMessage mail = new SimpleMailMessage();
                    mail.setFrom(mailProperties.getFromAddress());
                    mail.setTo(user.getEmail());
                    mail.setSubject("[Medexa] " + event.subject());
                    mail.setText("Hello " + user.getFullName() + ",\n\n" + event.body() + "\n\n— Medexa Team");
                    mailSender.send(mail);
                }
            });
        } catch (Exception ex) {
            log.warn("Failed to dispatch notification email to user {}: {}", event.userId(), ex.getMessage());
        }
    }
}
