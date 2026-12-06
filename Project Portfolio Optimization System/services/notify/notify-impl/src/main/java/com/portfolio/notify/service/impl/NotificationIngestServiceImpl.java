package com.portfolio.notify.service.impl;

import com.portfolio.contracts.events.NotificationEvent;
import com.portfolio.notify.api.NotificationResponse;
import com.portfolio.notify.entity.DeliveryAttemptEntity;
import com.portfolio.notify.entity.NotificationEntity;
import com.portfolio.notify.repository.DeliveryAttemptRepository;
import com.portfolio.notify.repository.NotificationRepository;
import com.portfolio.notify.service.NotificationEmailService;
import com.portfolio.notify.service.NotificationIngestService;
import com.portfolio.notify.service.NotificationPushService;
import com.portfolio.notify.support.NotificationChannels;
import com.portfolio.notify.support.NotificationEmailPolicy;
import com.portfolio.notify.support.NotificationMappings;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationIngestServiceImpl implements NotificationIngestService {

    private final NotificationRepository notifications;
    private final DeliveryAttemptRepository attempts;
    private final DeliveryAttemptWriter deliveries;
    private final NotificationPushService push;
    private final NotificationEmailService email;

    @Override
    @Transactional
    public void accept(NotificationEvent event) {
        UUID id;
        UUID userId;
        try {
            id = UUID.fromString(event.getEventId());
            userId = UUID.fromString(event.getRecipientUserId());
        } catch (IllegalArgumentException ex) {
            log.warn("Dropped notification event with a bad identifier");
            return;
        }
        if (notifications.existsById(id)) {
            return;
        }
        NotificationEntity notification = new NotificationEntity();
        notification.setId(id);
        notification.setUserId(userId);
        notification.setChannel(NotificationChannels.IN_APP);
        notification.setTitle(trim(event.getTitle(), 200));
        notification.setBody(event.getBody());
        notification.setEventType(trim(event.getEventType(), 80));
        notification.setRelatedEntityType(blankToNull(event.getRelatedEntityType()));
        if (!event.getRelatedEntityId().isBlank()) {
            notification.setRelatedEntityId(UUID.fromString(event.getRelatedEntityId()));
        }
        notification.setCreatedAt(Instant.now());
        notifications.save(notification);

        DeliveryAttemptEntity inApp = attempt(id, NotificationChannels.IN_APP, notification.getCreatedAt());
        inApp.setStatus(NotificationChannels.SENT);
        attempts.save(inApp);

        NotificationResponse response = NotificationMappings.toResponse(notification);
        boolean sendEmail = NotificationEmailPolicy.requiresEmail(notification.getEventType());
        afterCommit(() -> {
            try {
                recordWsDelivery(id, userId, response);
            } catch (RuntimeException ex) {
                log.warn("WebSocket delivery record failed for {}", id, ex);
            }
            if (sendEmail) {
                try {
                    recordEmailDelivery(notification);
                } catch (RuntimeException ex) {
                    log.warn("Email delivery record failed for {}", id, ex);
                }
            }
        });
    }

    private void recordWsDelivery(UUID notificationId, UUID userId, NotificationResponse response) {
        int delivered;
        try {
            delivered = push.push(userId, response);
        } catch (RuntimeException ex) {
            log.warn("WebSocket push failed for notification {}", notificationId);
            delivered = 0;
        }
        DeliveryAttemptEntity ws = attempt(notificationId, NotificationChannels.WS, Instant.now());
        if (delivered >= 1) {
            ws.setStatus(NotificationChannels.SENT);
        } else {
            ws.setStatus(NotificationChannels.FAILED);
            ws.setErrorCode(NotificationChannels.NO_SUBSCRIBERS);
            ws.setErrorMessage("No WebSocket subscribers");
        }
        deliveries.save(ws);
    }

    private void recordEmailDelivery(NotificationEntity notification) {
        NotificationEmailService.EmailSendResult result;
        try {
            result = email.send(new NotificationEmailService.EmailContent(
                    notification.getUserId(),
                    notification.getEventType(),
                    notification.getTitle(),
                    notification.getBody(),
                    notification.getRelatedEntityType(),
                    notification.getRelatedEntityId() == null
                            ? null
                            : notification.getRelatedEntityId().toString()));
        } catch (RuntimeException ex) {
            log.warn("Email delivery failed for notification {}", notification.getId(), ex);
            result = NotificationEmailService.EmailSendResult.failed(
                    NotificationChannels.SMTP_ERROR, trim(ex.getMessage(), 500));
        }
        DeliveryAttemptEntity mail = attempt(notification.getId(), NotificationChannels.EMAIL, Instant.now());
        if (result.sent()) {
            mail.setStatus(NotificationChannels.SENT);
        } else {
            mail.setStatus(NotificationChannels.FAILED);
            mail.setErrorCode(result.errorCode());
            mail.setErrorMessage(result.errorMessage());
        }
        deliveries.save(mail);
    }

    private static DeliveryAttemptEntity attempt(UUID notificationId, String channel, Instant attemptedAt) {
        DeliveryAttemptEntity attempt = new DeliveryAttemptEntity();
        attempt.setId(UUID.randomUUID());
        attempt.setNotificationId(notificationId);
        attempt.setChannel(channel);
        attempt.setAttemptNumber((short) 1);
        attempt.setAttemptedAt(attemptedAt);
        return attempt;
    }

    private static void afterCommit(Runnable action) {
        if (!TransactionSynchronizationManager.isSynchronizationActive()) {
            action.run();
            return;
        }
        TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
            @Override
            public void afterCommit() {
                try {
                    action.run();
                } catch (RuntimeException ex) {
                    log.warn("Post-commit notification delivery failed", ex);
                }
            }
        });
    }

    private static String trim(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
