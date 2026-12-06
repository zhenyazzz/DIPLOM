package com.portfolio.domain.messaging;

import com.google.protobuf.InvalidProtocolBufferException;
import com.portfolio.contracts.Topics;
import com.portfolio.contracts.events.SnapshotPublishedEvent;
import com.portfolio.contracts.finance.PublishedSnapshot;
import com.portfolio.contracts.support.KafkaTrace;
import com.portfolio.domain.error.DomainException;
import com.portfolio.domain.integration.FinanceClient;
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

    @KafkaListener(topics = Topics.SNAPSHOTS, groupId = "portfolio-domain")
    public void onSnapshot(ConsumerRecord<String, byte[]> record) {
        try {
            KafkaTrace.installFrom(record);
            KafkaTrace.logConsume(log, Topics.SNAPSHOTS, record.key());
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
                log.info("Marked {} optimization runs STALE after snapshot {}", updated, event.getSnapshotId());
            } catch (RuntimeException ex) {
                log.warn("Snapshot event handling failed for {}: {}", event.getSnapshotId(), ex.getMessage());
            }
        } finally {
            KafkaTrace.clear();
        }
    }
}
