package com.portfolio.notify.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portfolio.notify.api.NotificationResponse;
import com.portfolio.notify.service.impl.NotificationPushServiceImpl;
import java.time.Instant;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

class NotificationPushServiceTest {

    private static final UUID USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");

    private final JsonMapper json = JsonMapper.builder().build();
    private NotificationPushServiceImpl push;

    @BeforeEach
    void setUp() {
        push = new NotificationPushServiceImpl(json);
    }

    @Test
    void pushReturnsZeroWhenNobodyIsRegistered() {
        assertThat(push.push(USER_ID, sample())).isZero();
    }

    @Test
    void pushSendsCamelCaseJsonToEachOpenSession() throws Exception {
        WebSocketSession first = session("s1");
        WebSocketSession second = session("s2");
        push.register(USER_ID, first);
        push.register(USER_ID, second);

        int delivered = push.push(USER_ID, sample());

        assertThat(delivered).isEqualTo(2);
        ArgumentCaptor<TextMessage> message = ArgumentCaptor.forClass(TextMessage.class);
        verify(first).sendMessage(message.capture());
        JsonNode body = json.readTree(message.getValue().getPayload());
        assertThat(body.get("id").asString()).isEqualTo("00000000-0000-4000-8000-000000000801");
        assertThat(body.get("eventType").asString()).isEqualTo("RUN_COMPLETED");
        assertThat(body.get("relatedEntityId").asString()).isEqualTo("00000000-0000-4000-8000-000000000601");
        assertThat(body.get("createdAt").asString()).isEqualTo("2026-11-29T12:00:00Z");
        assertThat(body.has("event_type")).isFalse();
    }

    @Test
    void unregisterStopsFurtherPushes() throws Exception {
        WebSocketSession session = session("s1");
        push.register(USER_ID, session);
        push.unregister(session);

        assertThat(push.push(USER_ID, sample())).isZero();
        verify(session, never()).sendMessage(any());
    }

    private static WebSocketSession session(String id) {
        WebSocketSession session = mock(WebSocketSession.class);
        when(session.getId()).thenReturn(id);
        when(session.isOpen()).thenReturn(true);
        return session;
    }

    private static NotificationResponse sample() {
        return new NotificationResponse(
                UUID.fromString("00000000-0000-4000-8000-000000000801"),
                "IN_APP",
                "Расчёт завершён",
                "Сценарий посчитан",
                "RUN_COMPLETED",
                "PROJECT",
                UUID.fromString("00000000-0000-4000-8000-000000000601"),
                null,
                Instant.parse("2026-11-29T12:00:00Z"));
    }
}
