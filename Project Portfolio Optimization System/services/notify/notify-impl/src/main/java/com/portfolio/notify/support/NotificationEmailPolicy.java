package com.portfolio.notify.support;

/** Every ingested notification with an event type is also sent by email. */
public final class NotificationEmailPolicy {

    private NotificationEmailPolicy() {}

    public static boolean requiresEmail(String eventType) {
        return eventType != null && !eventType.isBlank();
    }
}
