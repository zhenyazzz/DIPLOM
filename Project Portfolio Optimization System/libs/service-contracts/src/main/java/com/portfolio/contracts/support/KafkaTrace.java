package com.portfolio.contracts.support;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import org.apache.kafka.clients.consumer.ConsumerRecord;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.apache.kafka.common.header.Header;
import org.slf4j.Logger;
import org.slf4j.MDC;

public final class KafkaTrace {

    public static final String HEADER_TRACE_ID = "traceId";

    private KafkaTrace() {}

    public static ProducerRecord<String, byte[]> record(String topic, String key, byte[] payload) {
        ProducerRecord<String, byte[]> record = new ProducerRecord<>(topic, key, payload);
        String traceId = currentOrNew();
        record.headers().add(HEADER_TRACE_ID, traceId.getBytes(StandardCharsets.UTF_8));
        return record;
    }

    public static void installFrom(ConsumerRecord<?, ?> record) {
        Header header = record.headers().lastHeader(HEADER_TRACE_ID);
        if (header == null || header.value() == null) {
            currentOrNew();
            return;
        }
        String traceId = new String(header.value(), StandardCharsets.UTF_8).trim();
        if (traceId.isEmpty()) {
            currentOrNew();
            return;
        }
        MDC.put(GrpcTrace.MDC_TRACE_ID, traceId);
        if (MDC.get(GrpcTrace.MDC_SPAN_ID) == null) {
            MDC.put(GrpcTrace.MDC_SPAN_ID, UUID.randomUUID().toString().replace("-", ""));
        }
    }

    public static void clear() {
        MDC.remove(GrpcTrace.MDC_TRACE_ID);
        MDC.remove(GrpcTrace.MDC_SPAN_ID);
    }

    public static void logPublish(Logger log, String topic, String key) {
        log.info("kafka publish topic={} key={} traceId={}", topic, key, MDC.get(GrpcTrace.MDC_TRACE_ID));
    }

    public static void logConsume(Logger log, String topic, String key) {
        log.info("kafka consume topic={} key={} traceId={}", topic, key, MDC.get(GrpcTrace.MDC_TRACE_ID));
    }

    private static String currentOrNew() {
        String existing = MDC.get(GrpcTrace.MDC_TRACE_ID);
        if (existing != null && !existing.isBlank()) {
            return existing;
        }
        String generated = UUID.randomUUID().toString().replace("-", "");
        MDC.put(GrpcTrace.MDC_TRACE_ID, generated);
        MDC.put(GrpcTrace.MDC_SPAN_ID, UUID.randomUUID().toString().replace("-", ""));
        return generated;
    }
}
