package com.portfolio.notify.ws;

import com.portfolio.notify.service.NotificationPushService;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

@Component
@RequiredArgsConstructor
public class NotificationWebSocketHandler extends TextWebSocketHandler {

    private final NotificationPushService push;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        Object raw = session.getAttributes().get(NotificationHandshakeInterceptor.USER_ID);
        if (!(raw instanceof UUID userId)) {
            session.close(CloseStatus.POLICY_VIOLATION);
            return;
        }
        push.register(userId, session);
        synchronized (session) {
            session.sendMessage(new TextMessage("{\"type\":\"connected\"}"));
        }
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        push.unregister(session);
    }

    @Override
    public void handleTransportError(WebSocketSession session, Throwable exception) throws Exception {
        push.unregister(session);
        if (session.isOpen()) {
            session.close(CloseStatus.SERVER_ERROR);
        }
    }
}
