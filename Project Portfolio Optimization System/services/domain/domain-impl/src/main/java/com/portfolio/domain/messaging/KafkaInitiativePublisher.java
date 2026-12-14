package com.portfolio.domain.messaging;

import com.portfolio.contracts.PortfolioEvents;
import com.portfolio.contracts.Topics;
import com.portfolio.contracts.events.NotificationEvent;
import com.portfolio.domain.api.project.dto.ProjectCardResponse;
import com.portfolio.domain.project.service.ProjectEventPublisher;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class KafkaInitiativePublisher implements ProjectEventPublisher {

    private final KafkaTemplate<String, byte[]> kafka;

    @Value("${portfolio.notify.portfolio-manager-user-ids:00000000-0000-4000-8000-000000000022}")
    private List<String> portfolioManagerUserIds;

    @Override
    public void initiativeChanged(ProjectCardResponse card, String eventType, String reason) {
        String body = card.code() + " " + card.title() + ": " + card.status();
        if (reason != null && !reason.isBlank()) {
            body = body + ". " + reason.trim();
        }
        Set<UUID> recipients = new LinkedHashSet<>();
        if (card.ownerId() != null) {
            recipients.add(card.ownerId());
        }
        if (PortfolioEvents.INITIATIVE_SUBMITTED.equals(eventType)) {
            for (String raw : portfolioManagerUserIds) {
                UUID managerId = parseUuid(raw);
                if (managerId != null) {
                    recipients.add(managerId);
                }
            }
        }
        for (UUID recipientId : recipients) {
            NotificationEvent event = NotificationEvent.newBuilder()
                    .setEventId(UUID.randomUUID().toString())
                    .setEventType(eventType)
                    .setRecipientUserId(recipientId.toString())
                    .setTitle(title(eventType, recipientId.equals(card.ownerId())))
                    .setBody(body)
                    .setRelatedEntityType("PROJECT")
                    .setRelatedEntityId(card.id().toString())
                    .build();
            publish(Topics.NOTIFICATIONS, recipientId.toString(), event.toByteArray(), card.id().toString());
        }
    }

    private void publish(String topic, String key, byte[] payload, String contextId) {
        try {
            kafka.send(topic, key, payload).whenComplete((result, error) -> {
                if (error != null) {
                    log.warn("Notification publish failed for {}: {}", contextId, error.getMessage());
                }
            });
        } catch (RuntimeException ex) {
            log.warn("Notification publish failed for {}: {}", contextId, ex.getMessage());
        }
    }

    private static UUID parseUuid(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(raw.trim());
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private static String title(String eventType, boolean owner) {
        if (PortfolioEvents.INITIATIVE_SUBMITTED.equals(eventType) && !owner) {
            return "Инициатива отправлена на оценку";
        }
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
