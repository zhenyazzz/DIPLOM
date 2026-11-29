package com.portfolio.notify.web;

import com.portfolio.notify.api.NotificationResponse;
import com.portfolio.notify.api.NotificationsApi;
import com.portfolio.notify.inbox.NotificationService;
import java.util.List;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
public class NotificationsController implements NotificationsApi {

    private final NotificationService notifications;

    @Override
    public List<NotificationResponse> list() {
        return notifications.listMine();
    }

    @Override
    public void markRead(UUID id) {
        notifications.markRead(id);
    }
}
