package com.portfolio.notify.inbox;

import com.google.protobuf.InvalidProtocolBufferException;
import com.portfolio.contracts.Topics;
import com.portfolio.contracts.events.NotificationEvent;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationInbox {

    private final NotificationRepository notifications;
    private final DeliveryAttemptRepository attempts;

    @Transactional
    @KafkaListener(topics = Topics.NOTIFICATIONS, groupId = "portfolio-notify")
    public void onNotification(byte[] payload) {
        NotificationEvent event;
        try {
            event = NotificationEvent.parseFrom(payload);
        } catch (InvalidProtocolBufferException ex) {
            log.warn("Dropped malformed notification event");
            return;
        }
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
        notification.setChannel("IN_APP");
        notification.setTitle(trim(event.getTitle(), 200));
        notification.setBody(event.getBody());
        notification.setEventType(trim(event.getEventType(), 80));
        notification.setRelatedEntityType(blankToNull(event.getRelatedEntityType()));
        if (!event.getRelatedEntityId().isBlank()) {
            notification.setRelatedEntityId(UUID.fromString(event.getRelatedEntityId()));
        }
        notification.setCreatedAt(Instant.now());
        notifications.save(notification);

        DeliveryAttemptEntity attempt = new DeliveryAttemptEntity();
        attempt.setId(UUID.randomUUID());
        attempt.setNotificationId(id);
        attempt.setChannel("IN_APP");
        attempt.setStatus("SENT");
        attempt.setAttemptNumber((short) 1);
        attempt.setAttemptedAt(notification.getCreatedAt());
        attempts.save(attempt);
        log.info("email stub: user={} type={} title={}", userId, event.getEventType(), notification.getTitle());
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
