package com.portfolio.domain.messaging;

import com.google.protobuf.InvalidProtocolBufferException;
import com.portfolio.contracts.Topics;
import com.portfolio.contracts.events.SnapshotPublishedEvent;
import com.portfolio.domain.integration.FinanceClient;
import io.grpc.StatusRuntimeException;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class SnapshotPublishedConsumer {

    private final FinanceClient finance;
    private final StaleRunMarker runs;

    @KafkaListener(topics = Topics.SNAPSHOTS, groupId = "portfolio-domain")
    public void onSnapshot(byte[] payload) {
        SnapshotPublishedEvent event;
        try {
            event = SnapshotPublishedEvent.parseFrom(payload);
        } catch (InvalidProtocolBufferException ex) {
            log.warn("Dropped malformed snapshot event");
            return;
        }
        try {
            var snapshot = finance.publishedSnapshot();
            log.info("Snapshot {} published, current published snapshot is {}", event.getSnapshotId(), snapshot.getId());
        } catch (StatusRuntimeException ex) {
            log.warn("Finance snapshot check failed for {}: {}", event.getSnapshotId(), ex.getStatus().getCode());
        }
        int updated = runs.markStale();
        log.info("Marked {} optimization runs STALE after snapshot {}", updated, event.getSnapshotId());
    }
}
