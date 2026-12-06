package com.portfolio.notify.service;

import com.portfolio.notify.api.NotificationResponse;
import java.util.UUID;
import org.springframework.web.socket.WebSocketSession;

public interface NotificationPushService {

    void register(UUID userId, WebSocketSession session);

    void unregister(WebSocketSession session);


    int push(UUID userId, NotificationResponse notification);
}
