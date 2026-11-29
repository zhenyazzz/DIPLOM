package com.portfolio.notify.service.impl;

import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.notify.api.NotificationResponse;
import com.portfolio.notify.repository.NotificationRepository;
import com.portfolio.notify.service.NotificationQueryService;
import com.portfolio.notify.support.NotificationMappings;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class NotificationQueryServiceImpl implements NotificationQueryService {

    private final NotificationRepository notifications;
    private final SecuritySupport security;

    @Override
    @Transactional(readOnly = true)
    public List<NotificationResponse> listMine() {
        return notifications.findByUserIdUnreadFirst(security.requireUserId()).stream()
                .map(NotificationMappings::toResponse)
                .toList();
    }
}
