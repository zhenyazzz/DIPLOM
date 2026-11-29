package com.portfolio.notify.inbox;

import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.notify.api.NotificationResponse;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@RequiredArgsConstructor
public class NotificationService {

    private final NotificationRepository notifications;
    private final SecuritySupport security;

    @Transactional(readOnly = true)
    public List<NotificationResponse> listMine() {
        UUID userId = security.requireUserId();
        return notifications.findByUserIdOrderByCreatedAtDesc(userId).stream()
                .map(this::toResponse)
                .toList();
    }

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

    private NotificationResponse toResponse(NotificationEntity entity) {
        return new NotificationResponse(
                entity.getId(),
                entity.getChannel(),
                entity.getTitle(),
                entity.getBody(),
                entity.getEventType(),
                entity.getRelatedEntityType(),
                entity.getRelatedEntityId(),
                entity.getReadAt(),
                entity.getCreatedAt());
    }
}
