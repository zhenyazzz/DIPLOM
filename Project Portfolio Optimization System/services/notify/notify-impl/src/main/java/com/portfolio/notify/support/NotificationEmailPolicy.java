package com.portfolio.notify.support;

import com.portfolio.contracts.PortfolioEvents;
import java.util.Set;


public final class NotificationEmailPolicy {

    private static final Set<String> EMAIL_EVENTS = Set.of(
            PortfolioEvents.INITIATIVE_REGISTERED,
            PortfolioEvents.INITIATIVE_APPROVED,
            PortfolioEvents.INITIATIVE_RETURNED,
            PortfolioEvents.INITIATIVE_REJECTED,
            PortfolioEvents.IMPORT_FAILED);

    private NotificationEmailPolicy() {}

    public static boolean requiresEmail(String eventType) {
        return eventType != null && EMAIL_EVENTS.contains(eventType);
    }
}
