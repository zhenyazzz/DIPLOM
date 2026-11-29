package com.portfolio.notify.service.impl;

import com.portfolio.notify.api.NotificationResponse;
import com.portfolio.notify.service.NotificationPushService;
import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationPushServiceImpl implements NotificationPushService {

    private final JsonMapper json;
    private final Map<UUID, Set<WebSocketSession>> sessions = new ConcurrentHashMap<>();
    private final Map<String, UUID> sessionOwners = new ConcurrentHashMap<>();

    @Override
    public void register(UUID userId, WebSocketSession session) {
        sessions.computeIfAbsent(userId, id -> ConcurrentHashMap.newKeySet()).add(session);
        sessionOwners.put(session.getId(), userId);
    }

    @Override
    public void unregister(WebSocketSession session) {
        UUID userId = sessionOwners.remove(session.getId());
        if (userId == null) {
            return;
        }
        sessions.computeIfPresent(userId, (id, open) -> {
            open.remove(session);
            return open.isEmpty() ? null : open;
        });
    }

    @Override
    public int push(UUID userId, NotificationResponse notification) {
        Set<WebSocketSession> open = sessions.get(userId);
        if (open == null || open.isEmpty()) {
            return 0;
        }
        String payload = write(notification);
        int delivered = 0;
        for (WebSocketSession session : List.copyOf(open)) {
            if (!session.isOpen()) {
                unregister(session);
                continue;
            }
            try {
                synchronized (session) {
                    session.sendMessage(new TextMessage(payload));
                }
                delivered++;
            } catch (IOException ex) {
                log.debug("Dropped closed notification socket {}", session.getId());
                unregister(session);
            }
        }
        return delivered;
    }

    private String write(NotificationResponse notification) {
        try {
            return json.writeValueAsString(notification);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Notification JSON failed", ex);
        }
    }
}
