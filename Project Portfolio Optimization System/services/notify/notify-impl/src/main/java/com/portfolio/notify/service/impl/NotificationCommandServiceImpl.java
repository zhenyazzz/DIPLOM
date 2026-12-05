package com.portfolio.notify.service.impl;

import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.notify.entity.NotificationEntity;
import com.portfolio.notify.repository.NotificationRepository;
import com.portfolio.notify.service.NotificationCommandService;
import java.time.Instant;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class NotificationCommandServiceImpl implements NotificationCommandService {

    private final NotificationRepository notifications;
    private final SecuritySupport security;

    @Override
    @Transactional
    public void markRead(UUID id) {
        UUID userId = security.requireUserId();
        NotificationEntity notification = notifications
                .findById(id)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "NOTIFICATION_NOT_FOUND"));
        if (!notification.getUserId().equals(userId)) {
            throw new ResponseStatusException(HttpStatus.FORBIDDEN, "FORBIDDEN");
        }
        if (notification.getReadAt() == null) {
            notification.setReadAt(Instant.now());
            notifications.save(notification);
        }
    }

    @Override
    @Transactional
    public void markAllRead() {
        UUID userId = security.requireUserId();
        notifications.markAllUnreadRead(userId, Instant.now());
    }

    @Override
    @Transactional
    public void deleteAll() {
        UUID userId = security.requireUserId();
        notifications.deleteAllByUserId(userId);
    }
}
