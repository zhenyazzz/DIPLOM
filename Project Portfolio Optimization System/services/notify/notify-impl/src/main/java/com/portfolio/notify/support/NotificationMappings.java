package com.portfolio.notify.support;

import com.portfolio.notify.api.NotificationResponse;
import com.portfolio.notify.entity.NotificationEntity;

public final class NotificationMappings {

    private NotificationMappings() {}

    public static NotificationResponse toResponse(NotificationEntity entity) {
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
