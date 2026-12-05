package com.portfolio.notify.support;

import com.portfolio.contracts.PortfolioEvents;
import java.util.Set;

/** Which event types also get EMAIL; everything else is IN_APP + WS only. */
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
