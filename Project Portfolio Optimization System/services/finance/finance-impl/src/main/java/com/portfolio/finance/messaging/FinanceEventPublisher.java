package com.portfolio.finance.messaging;

import com.portfolio.contracts.PortfolioEvents;
import com.portfolio.contracts.Topics;
import com.portfolio.contracts.events.NotificationEvent;
import com.portfolio.contracts.events.SnapshotPublishedEvent;
import com.portfolio.contracts.support.KafkaTrace;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class FinanceEventPublisher {

    private final KafkaTemplate<String, byte[]> kafka;

    public void snapshotPublished(FinancialSnapshotPublished snapshot) {
        SnapshotPublishedEvent event = SnapshotPublishedEvent.newBuilder()
                .setSnapshotId(snapshot.id().toString())
                .setFileId(snapshot.fileId().toString())
                .setSha256(snapshot.sha256())
                .setPublishedBy(snapshot.publishedBy().toString())
                .setPublishedAt(snapshot.publishedAt().toString())
                .build();
        send(Topics.SNAPSHOTS, snapshot.id().toString(), event.toByteArray());
        notify(
                PortfolioEvents.IMPORT_PUBLISHED,
                snapshot.publishedBy(),
                "Финансовый снимок опубликован",
                snapshot.label() == null || snapshot.label().isBlank() ? snapshot.id().toString() : snapshot.label(),
                "FINANCIAL_SNAPSHOT",
                snapshot.id());
    }

    public void importFailed(UUID userId, UUID sessionId, String message) {
        notify(
                PortfolioEvents.IMPORT_FAILED,
                userId,
                "Импорт финансов не выполнен",
                message == null ? "" : message,
                "IMPORT_SESSION",
                sessionId);
    }

    private void notify(
            String eventType, UUID userId, String title, String body, String entityType, UUID entityId) {
        NotificationEvent event = NotificationEvent.newBuilder()
                .setEventId(UUID.randomUUID().toString())
                .setEventType(eventType)
                .setRecipientUserId(userId.toString())
                .setTitle(title)
                .setBody(body)
                .setRelatedEntityType(entityType)
                .setRelatedEntityId(entityId.toString())
                .build();
        send(Topics.NOTIFICATIONS, userId.toString(), event.toByteArray());
    }

    private void send(String topic, String key, byte[] payload) {
        ProducerRecord<String, byte[]> record = KafkaTrace.record(topic, key, payload);
        try {
            KafkaTrace.logPublish(log, topic, key);
            kafka.send(record).whenComplete((result, error) -> {
                if (error != null) {
                    log.warn("Kafka publish to {} failed: {}", topic, error.getMessage());
                }
            });
        } catch (RuntimeException ex) {
            log.warn("Kafka publish to {} failed: {}", topic, ex.getMessage());
        }
    }
}
