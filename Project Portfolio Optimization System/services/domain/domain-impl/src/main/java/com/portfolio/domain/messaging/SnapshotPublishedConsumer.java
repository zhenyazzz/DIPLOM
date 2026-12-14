package com.portfolio.domain.messaging;

import com.google.protobuf.InvalidProtocolBufferException;
import com.portfolio.contracts.Topics;
import com.portfolio.contracts.events.SnapshotPublishedEvent;
import com.portfolio.domain.audit.service.AuditService;
import com.portfolio.domain.audit.support.AuditActions;
import com.portfolio.domain.audit.support.AuditEntities;
import com.portfolio.domain.audit.support.AuditOutcomes;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.integration.FinanceClient;
import com.portfolio.domain.portfolio.service.PortfolioNotifier;
import com.portfolio.contracts.finance.PublishedSnapshot;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class SnapshotPublishedConsumer {

    private final FinanceClient finance;
    private final StaleRunMarker runs;
    private final AuditService audit;
    private final PortfolioNotifier notifier;

    @KafkaListener(topics = Topics.SNAPSHOTS, groupId = "portfolio-domain")
    public void onSnapshot(ConsumerRecord<String, byte[]> record) {
        SnapshotPublishedEvent event;
        try {
            event = SnapshotPublishedEvent.parseFrom(record.value());
        } catch (InvalidProtocolBufferException ex) {
            log.warn("Dropped malformed snapshot event");
            return;
        }
        try {
            try {
                PublishedSnapshot snapshot = finance.publishedSnapshot();
                log.info(
                        "Snapshot {} published, current published snapshot is {}",
                        event.getSnapshotId(),
                        snapshot.getId());
            } catch (DomainException ex) {
                log.warn(
                        "Finance snapshot check failed for {}: {}",
                        event.getSnapshotId(),
                        ex.getCode());
            }
            int updated = runs.markStale();
            UUID snapshotId = parseUuid(event.getSnapshotId());
            UUID actorId = parseUuid(event.getPublishedBy());
            if (snapshotId != null) {
                audit.record(
                        actorId,
                        AuditActions.IMPORT_PUBLISHED,
                        AuditEntities.FINANCIAL_SNAPSHOT,
                        snapshotId,
                        AuditOutcomes.SUCCESS,
                        "{\"staleRuns\":" + updated + "}");
                if (updated > 0) {
                    audit.record(
                            actorId,
                            AuditActions.RUN_STALE,
                            AuditEntities.FINANCIAL_SNAPSHOT,
                            snapshotId,
                            AuditOutcomes.SUCCESS,
                            "{\"staleRuns\":" + updated + "}");
                    notifier.snapshotStale(actorId, snapshotId, updated);
                }
            }
            log.info("Marked {} optimization runs STALE after snapshot {}", updated, event.getSnapshotId());
        } catch (RuntimeException ex) {
            log.warn("Snapshot event handling failed for {}: {}", event.getSnapshotId(), ex.getMessage());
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
}
