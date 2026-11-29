package com.portfolio.notify.service;

import com.portfolio.contracts.events.NotificationEvent;

public interface NotificationIngestService {

    void accept(NotificationEvent event);
}
