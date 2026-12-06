package com.portfolio.notify.support;

public final class NotificationEmailPolicy {

    private NotificationEmailPolicy() {}

    public static boolean requiresEmail(String eventType) {
        return eventType != null && !eventType.isBlank();
    }
}
