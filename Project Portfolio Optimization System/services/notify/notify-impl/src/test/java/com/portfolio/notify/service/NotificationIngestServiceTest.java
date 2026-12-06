package com.portfolio.notify.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portfolio.contracts.PortfolioEvents;
import com.portfolio.contracts.events.NotificationEvent;
import com.portfolio.notify.entity.DeliveryAttemptEntity;
import com.portfolio.notify.entity.NotificationEntity;
import com.portfolio.notify.repository.DeliveryAttemptRepository;
import com.portfolio.notify.repository.NotificationRepository;
import com.portfolio.notify.service.impl.DeliveryAttemptWriter;
import com.portfolio.notify.service.impl.NotificationIngestServiceImpl;
import com.portfolio.notify.support.NotificationChannels;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class NotificationIngestServiceTest {

    private static final UUID EVENT_ID = UUID.fromString("00000000-0000-4000-8000-000000000801");
    private static final UUID USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");
    private static final UUID PROJECT_ID = UUID.fromString("00000000-0000-4000-8000-000000000601");

    @Mock
    private NotificationRepository notifications;

    @Mock
    private DeliveryAttemptRepository attempts;

    @Mock
    private DeliveryAttemptWriter deliveries;

    @Mock
    private NotificationPushService push;

    @Mock
    private NotificationEmailService email;

    @InjectMocks
    private NotificationIngestServiceImpl service;

    @Test
    void acceptIsIdempotentByEventId() {
        when(notifications.existsById(EVENT_ID)).thenReturn(true);

        service.accept(event(PortfolioEvents.INITIATIVE_REGISTERED));

        verify(notifications, never()).save(any());
        verify(attempts, never()).save(any());
        verify(deliveries, never()).save(any());
        verify(push, never()).push(any(), any());
        verify(email, never()).send(any());
    }

    @Test
    void acceptSubmittedEventAlsoSendsEmail() {
        when(notifications.existsById(EVENT_ID)).thenReturn(false);
        when(push.push(any(), any())).thenReturn(1);
        when(email.send(any())).thenReturn(NotificationEmailService.EmailSendResult.ok());

        service.accept(event(PortfolioEvents.INITIATIVE_SUBMITTED));

        ArgumentCaptor<NotificationEntity> savedNotification = ArgumentCaptor.forClass(NotificationEntity.class);
        verify(notifications).save(savedNotification.capture());
        NotificationEntity notification = savedNotification.getValue();
        assertThat(notification.getId()).isEqualTo(EVENT_ID);
        assertThat(notification.getUserId()).isEqualTo(USER_ID);
        assertThat(notification.getChannel()).isEqualTo(NotificationChannels.IN_APP);
        assertThat(notification.getRelatedEntityId()).isEqualTo(PROJECT_ID);

        ArgumentCaptor<DeliveryAttemptEntity> savedAttempts = ArgumentCaptor.forClass(DeliveryAttemptEntity.class);
        verify(attempts, times(1)).save(savedAttempts.capture());
        verify(deliveries, times(2)).save(savedAttempts.capture());
        List<DeliveryAttemptEntity> recorded = savedAttempts.getAllValues();

        DeliveryAttemptEntity inApp = recorded.get(0);
        assertThat(inApp.getChannel()).isEqualTo(NotificationChannels.IN_APP);
        assertThat(inApp.getStatus()).isEqualTo(NotificationChannels.SENT);

        DeliveryAttemptEntity ws = recorded.get(1);
        assertThat(ws.getChannel()).isEqualTo(NotificationChannels.WS);
        assertThat(ws.getStatus()).isEqualTo(NotificationChannels.SENT);
        verify(push).push(eq(USER_ID), any());
        verify(email).send(any());
    }

    @Test
    void acceptEmailWorthyEventPushesAndRecordsEmailAttempt() {
        when(notifications.existsById(EVENT_ID)).thenReturn(false);
        when(push.push(any(), any())).thenReturn(1);
        when(email.send(any())).thenReturn(NotificationEmailService.EmailSendResult.ok());

        service.accept(event(PortfolioEvents.INITIATIVE_REGISTERED));

        ArgumentCaptor<DeliveryAttemptEntity> savedAttempts = ArgumentCaptor.forClass(DeliveryAttemptEntity.class);
        verify(attempts, times(1)).save(savedAttempts.capture());
        verify(deliveries, times(2)).save(savedAttempts.capture());
        DeliveryAttemptEntity mail = savedAttempts.getAllValues().get(2);
        assertThat(mail.getChannel()).isEqualTo(NotificationChannels.EMAIL);
        assertThat(mail.getStatus()).isEqualTo(NotificationChannels.SENT);

        ArgumentCaptor<NotificationEmailService.EmailContent> content =
                ArgumentCaptor.forClass(NotificationEmailService.EmailContent.class);
        verify(email).send(content.capture());
        assertThat(content.getValue().userId()).isEqualTo(USER_ID);
        assertThat(content.getValue().eventType()).isEqualTo(PortfolioEvents.INITIATIVE_REGISTERED);
        assertThat(content.getValue().title()).isEqualTo("Расчёт завершён");
        assertThat(content.getValue().body()).isEqualTo("Сценарий посчитан");
        assertThat(content.getValue().relatedEntityId()).isEqualTo(PROJECT_ID.toString());
    }

    @Test
    void acceptRecordsFailedWebSocketAttemptWhenNobodyIsConnected() {
        when(notifications.existsById(EVENT_ID)).thenReturn(false);
        when(push.push(any(), any())).thenReturn(0);
        when(email.send(any())).thenReturn(NotificationEmailService.EmailSendResult.ok());

        service.accept(event(PortfolioEvents.INITIATIVE_SUBMITTED));

        ArgumentCaptor<DeliveryAttemptEntity> savedAttempts = ArgumentCaptor.forClass(DeliveryAttemptEntity.class);
        verify(attempts, times(1)).save(savedAttempts.capture());
        verify(deliveries, times(2)).save(savedAttempts.capture());
        DeliveryAttemptEntity ws = savedAttempts.getAllValues().get(1);
        assertThat(ws.getChannel()).isEqualTo(NotificationChannels.WS);
        assertThat(ws.getStatus()).isEqualTo(NotificationChannels.FAILED);
        assertThat(ws.getErrorCode()).isEqualTo(NotificationChannels.NO_SUBSCRIBERS);
        verify(email).send(any());
    }

    @Test
    void acceptRecordsFailedEmailAttempt() {
        when(notifications.existsById(EVENT_ID)).thenReturn(false);
        when(push.push(any(), any())).thenReturn(0);
        when(email.send(any()))
                .thenReturn(NotificationEmailService.EmailSendResult.failed(
                        NotificationChannels.NO_RECIPIENT, "Recipient email not resolved"));

        service.accept(event(PortfolioEvents.INITIATIVE_REJECTED));

        ArgumentCaptor<DeliveryAttemptEntity> savedAttempts = ArgumentCaptor.forClass(DeliveryAttemptEntity.class);
        verify(attempts, times(1)).save(savedAttempts.capture());
        verify(deliveries, times(2)).save(savedAttempts.capture());
        DeliveryAttemptEntity mail = savedAttempts.getAllValues().get(2);
        assertThat(mail.getChannel()).isEqualTo(NotificationChannels.EMAIL);
        assertThat(mail.getStatus()).isEqualTo(NotificationChannels.FAILED);
        assertThat(mail.getErrorCode()).isEqualTo(NotificationChannels.NO_RECIPIENT);
    }

    private static NotificationEvent event(String eventType) {
        return NotificationEvent.newBuilder()
                .setEventId(EVENT_ID.toString())
                .setEventType(eventType)
                .setRecipientUserId(USER_ID.toString())
                .setTitle("Расчёт завершён")
                .setBody("Сценарий посчитан")
                .setRelatedEntityType("PROJECT")
                .setRelatedEntityId(PROJECT_ID.toString())
                .build();
    }
}
