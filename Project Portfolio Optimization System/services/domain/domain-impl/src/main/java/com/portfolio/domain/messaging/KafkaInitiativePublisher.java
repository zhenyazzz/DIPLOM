package com.portfolio.domain.messaging;

import com.portfolio.contracts.PortfolioEvents;
import com.portfolio.contracts.Topics;
import com.portfolio.contracts.events.NotificationEvent;
import com.portfolio.contracts.support.KafkaTrace;
import com.portfolio.domain.api.project.dto.ProjectCardResponse;
import com.portfolio.domain.project.service.ProjectEventPublisher;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class KafkaInitiativePublisher implements ProjectEventPublisher {

    private final KafkaTemplate<String, byte[]> kafka;

    @Override
    public void initiativeChanged(ProjectCardResponse card, String eventType, String reason) {
        String body = card.code() + " " + card.title() + ": " + card.status();
        if (reason != null && !reason.isBlank()) {
            body = body + ". " + reason.trim();
        }
        NotificationEvent event = NotificationEvent.newBuilder()
                .setEventId(UUID.randomUUID().toString())
                .setEventType(eventType)
                .setRecipientUserId(card.ownerId().toString())
                .setTitle(title(eventType))
                .setBody(body)
                .setRelatedEntityType("PROJECT")
                .setRelatedEntityId(card.id().toString())
                .build();
        String key = card.ownerId().toString();
        publish(Topics.NOTIFICATIONS, key, event.toByteArray(), card.id().toString());
    }

    private void publish(String topic, String key, byte[] payload, String contextId) {
        ProducerRecord<String, byte[]> record = KafkaTrace.record(topic, key, payload);
        try {
            KafkaTrace.logPublish(log, topic, key);
            kafka.send(record).whenComplete((result, error) -> {
                if (error != null) {
                    log.warn("Notification publish failed for {}: {}", contextId, error.getMessage());
                }
            });
        } catch (RuntimeException ex) {
            log.warn("Notification publish failed for {}: {}", contextId, ex.getMessage());
        }
    }

    private static String title(String eventType) {
        return switch (eventType) {
            case PortfolioEvents.INITIATIVE_REGISTERED -> "Зарегистрирована инициатива";
            case PortfolioEvents.INITIATIVE_SUBMITTED -> "Инициатива отправлена";
            case PortfolioEvents.INITIATIVE_REVIEW_STARTED -> "Начата экспертиза";
            case PortfolioEvents.INITIATIVE_EVALUATED -> "Оценка завершена";
            case PortfolioEvents.INITIATIVE_APPROVED -> "Инициатива включена в портфель";
            case PortfolioEvents.INITIATIVE_RETURNED -> "Инициатива возвращена";
            case PortfolioEvents.INITIATIVE_REJECTED -> "Инициатива отклонена";
            case PortfolioEvents.INITIATIVE_ARCHIVED -> "Инициатива в архиве";
            case PortfolioEvents.INITIATIVE_UNARCHIVED -> "Инициатива возвращена из архива";
            default -> "Событие инициативы";
        };
    }
}
