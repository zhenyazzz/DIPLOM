package com.portfolio.notify.messaging;

import com.google.protobuf.InvalidProtocolBufferException;
import com.portfolio.contracts.Topics;
import com.portfolio.contracts.events.NotificationEvent;
import com.portfolio.contracts.support.KafkaTrace;
import com.portfolio.notify.service.NotificationIngestService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationInbox {

    private final NotificationIngestService ingest;

    @KafkaListener(topics = Topics.NOTIFICATIONS, groupId = "portfolio-notify")
    public void onNotification(ConsumerRecord<String, byte[]> record) {
        try {
            KafkaTrace.installFrom(record);
            KafkaTrace.logConsume(log, Topics.NOTIFICATIONS, record.key());
            NotificationEvent event;
            try {
                event = NotificationEvent.parseFrom(record.value());
            } catch (InvalidProtocolBufferException ex) {
                log.warn("Dropped malformed notification event");
                return;
            }
            try {
                ingest.accept(event);
            } catch (RuntimeException ex) {
                log.warn("Failed to ingest notification {}: {}", event.getEventId(), ex.getMessage());
            }
        } finally {
            KafkaTrace.clear();
        }
    }
}
