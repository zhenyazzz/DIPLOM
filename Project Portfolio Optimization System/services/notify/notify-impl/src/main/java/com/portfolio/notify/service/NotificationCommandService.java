package com.portfolio.notify.service;

import java.util.UUID;

public interface NotificationCommandService {

    void markRead(UUID id);
}
