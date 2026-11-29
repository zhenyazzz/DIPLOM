package com.portfolio.notify.api;

import java.time.Instant;
import java.util.UUID;

public record NotificationResponse(
        UUID id,
        String channel,
        String title,
        String body,
        String eventType,
        String relatedEntityType,
        UUID relatedEntityId,
        Instant readAt,
        Instant createdAt) {}
