package com.portfolio.notify.web;

import com.portfolio.notify.api.NotificationResponse;
import com.portfolio.notify.api.NotificationsApi;
import com.portfolio.notify.service.NotificationCommandService;
import com.portfolio.notify.service.NotificationQueryService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class NotificationsController implements NotificationsApi {

    private final NotificationQueryService notifications;
    private final NotificationCommandService commands;

    @Override
    public List<NotificationResponse> list() {
        return notifications.listMine();
    }

    @Override
    public void deleteAll() {
        commands.deleteAll();
    }

    @Override
    public void markAllRead() {
        commands.markAllRead();
    }

    @Override
    public void markRead(UUID id) {
        commands.markRead(id);
    }
}
