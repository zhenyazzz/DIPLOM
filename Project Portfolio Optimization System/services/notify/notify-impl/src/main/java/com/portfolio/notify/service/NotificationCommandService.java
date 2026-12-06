package com.portfolio.notify.service;

import java.util.UUID;

public interface NotificationCommandService {

    void markRead(UUID id);

    void markAllRead();

    void deleteAll();
}
