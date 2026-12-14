package com.portfolio.domain.portfolio.service;

import com.portfolio.contracts.PortfolioEvents;
import com.portfolio.contracts.Topics;
import com.portfolio.contracts.events.NotificationEvent;
import com.portfolio.domain.portfolio.support.AfterCommit;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class PortfolioNotifier {

    private final KafkaTemplate<String, byte[]> kafka;
    private final AfterCommit afterCommit;

    public void runFinished(UUID recipientId, UUID runId, String scenarioCode, boolean success) {
        String eventType = success ? PortfolioEvents.RUN_COMPLETED : PortfolioEvents.RUN_FAILED;
        String title = success ? "Расчёт портфеля завершён" : "Расчёт портфеля не выполнен";
        send(recipientId, eventType, "OPTIMIZATION_RUN", runId, title, scenarioCode + ": " + eventType);
    }

    public void runsStale(UUID recipientId, UUID scenarioId, String scenarioCode) {
        send(
                recipientId,
                PortfolioEvents.RUN_STALE,
                "SCENARIO",
                scenarioId,
                "Результаты оптимизации устарели",
                scenarioCode + ": RUN_STALE");
    }

    public void decided(UUID recipientId, UUID scenarioId, String scenarioCode, String decision) {
        String eventType = switch (decision) {
            case "APPROVED" -> PortfolioEvents.SCENARIO_APPROVED;
            case "REJECTED" -> PortfolioEvents.SCENARIO_REJECTED;
            default -> "SCENARIO_RETURNED";
        };
        String title = "APPROVED".equals(decision) ? "Сценарий утверждён" : "Решение по сценарию записано";
        send(recipientId, eventType, "SCENARIO", scenarioId, title, scenarioCode + ": " + decision);
    }

    public void modelActivated(UUID recipientId, UUID modelId, String modelCode, int staleRuns) {
        send(
                recipientId,
                PortfolioEvents.MODEL_ACTIVATED,
                "SCORING_MODEL",
                modelId,
                "Активирована модель оценки",
                modelCode + ": MODEL_ACTIVATED");
        if (staleRuns > 0) {
            send(
                    recipientId,
                    PortfolioEvents.RUN_STALE,
                    "SCORING_MODEL",
                    modelId,
                    "Результаты оптимизации устарели",
                    modelCode + ": RUN_STALE (" + staleRuns + ")");
        }
    }

    public void snapshotStale(UUID recipientId, UUID snapshotId, int staleRuns) {
        if (staleRuns <= 0) {
            return;
        }
        send(
                recipientId,
                PortfolioEvents.RUN_STALE,
                "FINANCIAL_SNAPSHOT",
                snapshotId,
                "Результаты оптимизации устарели",
                "Snapshot published: RUN_STALE (" + staleRuns + ")");
    }

    private void send(
            UUID recipientId, String eventType, String entityType, UUID entityId, String title, String body) {
        if (recipientId == null || entityId == null) {
            return;
        }
        afterCommit.run(() -> publish(recipientId, eventType, entityType, entityId, title, body));
    }

    private void publish(
            UUID recipientId, String eventType, String entityType, UUID entityId, String title, String body) {
        NotificationEvent event = NotificationEvent.newBuilder()
                .setEventId(UUID.randomUUID().toString())
                .setEventType(eventType)
                .setRecipientUserId(recipientId.toString())
                .setTitle(title)
                .setBody(body)
                .setRelatedEntityType(entityType)
                .setRelatedEntityId(entityId.toString())
                .build();
        try {
            kafka.send(Topics.NOTIFICATIONS, recipientId.toString(), event.toByteArray())
                    .whenComplete((result, error) -> {
                        if (error != null) {
                            log.warn("Portfolio notification failed for {}: {}", entityId, error.getMessage());
                        }
                    });
        } catch (RuntimeException ex) {
            log.warn("Portfolio notification failed for {}: {}", entityId, ex.getMessage());
        }
    }
}
