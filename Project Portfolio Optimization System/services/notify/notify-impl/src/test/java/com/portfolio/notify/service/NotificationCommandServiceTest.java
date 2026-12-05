package com.portfolio.notify.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portfolio.common.security.context.SecuritySupport;
import com.portfolio.notify.entity.NotificationEntity;
import com.portfolio.notify.repository.NotificationRepository;
import com.portfolio.notify.service.impl.NotificationCommandServiceImpl;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@ExtendWith(MockitoExtension.class)
class NotificationCommandServiceTest {

    private static final UUID USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID OTHER_ID = UUID.fromString("00000000-0000-4000-8000-000000000002");
    private static final UUID NOTIFICATION_ID = UUID.fromString("00000000-0000-4000-8000-000000000701");

    @Mock
    private NotificationRepository notifications;

    @Mock
    private SecuritySupport security;

    @InjectMocks
    private NotificationCommandServiceImpl service;

    @Test
    void markReadMissingIsNotFound() {
        when(security.requireUserId()).thenReturn(USER_ID);
        when(notifications.findById(NOTIFICATION_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.markRead(NOTIFICATION_ID))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.NOT_FOUND);
    }

    @Test
    void markReadOfAnotherUserIsForbidden() {
        when(security.requireUserId()).thenReturn(USER_ID);
        when(notifications.findById(NOTIFICATION_ID)).thenReturn(Optional.of(notification(OTHER_ID, null)));

        assertThatThrownBy(() -> service.markRead(NOTIFICATION_ID))
                .isInstanceOf(ResponseStatusException.class)
                .extracting(ex -> ((ResponseStatusException) ex).getStatusCode())
                .isEqualTo(HttpStatus.FORBIDDEN);

        verify(notifications, never()).save(org.mockito.ArgumentMatchers.any());
    }

    @Test
    void markReadSetsReadAt() {
        when(security.requireUserId()).thenReturn(USER_ID);
        NotificationEntity notification = notification(USER_ID, null);
        when(notifications.findById(NOTIFICATION_ID)).thenReturn(Optional.of(notification));

        service.markRead(NOTIFICATION_ID);

        assertThat(notification.getReadAt()).isNotNull();
        verify(notifications).save(notification);
    }

    @Test
    void markAllReadDelegatesToRepository() {
        when(security.requireUserId()).thenReturn(USER_ID);
        when(notifications.markAllUnreadRead(org.mockito.ArgumentMatchers.eq(USER_ID), org.mockito.ArgumentMatchers.any()))
                .thenReturn(3);

        service.markAllRead();

        verify(notifications)
                .markAllUnreadRead(org.mockito.ArgumentMatchers.eq(USER_ID), org.mockito.ArgumentMatchers.any());
    }

    @Test
    void deleteAllDelegatesToRepository() {
        when(security.requireUserId()).thenReturn(USER_ID);
        when(notifications.deleteAllByUserId(USER_ID)).thenReturn(5);

        service.deleteAll();

        verify(notifications).deleteAllByUserId(USER_ID);
    }

    private static NotificationEntity notification(UUID userId, Instant readAt) {
        NotificationEntity notification = new NotificationEntity();
        notification.setId(NOTIFICATION_ID);
        notification.setUserId(userId);
        notification.setChannel("IN_APP");
        notification.setTitle("Title");
        notification.setBody("Body");
        notification.setEventType("RUN_COMPLETED");
        notification.setCreatedAt(Instant.parse("2026-11-29T12:00:00Z"));
        notification.setReadAt(readAt);
        return notification;
    }
}
