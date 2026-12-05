package com.portfolio.notify.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.portfolio.contracts.PortfolioEvents;
import com.portfolio.notify.integration.IdentityClient;
import com.portfolio.notify.service.impl.NotificationEmailServiceImpl;
import com.portfolio.notify.support.NotificationEmailRenderer;
import com.portfolio.notify.support.NotifyEmailProperties;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;

@ExtendWith(MockitoExtension.class)
class NotificationEmailServiceTest {

    private static final UUID USER_ID = UUID.fromString("00000000-0000-4000-8000-000000000001");

    @Mock
    private IdentityClient identity;

    @Mock
    private ObjectProvider<JavaMailSender> mailSender;

    private NotifyEmailProperties properties;
    private NotificationEmailServiceImpl service;

    @BeforeEach
    void setUp() {
        properties = new NotifyEmailProperties();
        properties.setMode("stub");
        properties.setAppBaseUrl("http://localhost:5173");
        service = new NotificationEmailServiceImpl(properties, identity, mailSender, new NotificationEmailRenderer());
    }

    @Test
    void stubUsesOverrideToWithoutSmtp() {
        properties.setOverrideTo("me@example.com");

        NotificationEmailService.EmailSendResult result = service.send(content());

        assertThat(result.sent()).isTrue();
        verify(identity, never()).findEmail(USER_ID);
        verify(mailSender, never()).getIfAvailable();
    }

    @Test
    void stubResolvesEmailViaIdentity() {
        when(identity.findEmail(USER_ID)).thenReturn(Optional.of("user@example.com"));

        NotificationEmailService.EmailSendResult result = service.send(content());

        assertThat(result.sent()).isTrue();
        verify(identity).findEmail(USER_ID);
    }

    @Test
    void failsWhenRecipientUnknown() {
        when(identity.findEmail(USER_ID)).thenReturn(Optional.empty());

        NotificationEmailService.EmailSendResult result = service.send(content());

        assertThat(result.sent()).isFalse();
        assertThat(result.errorCode()).isEqualTo("NO_RECIPIENT");
    }

    private static NotificationEmailService.EmailContent content() {
        return new NotificationEmailService.EmailContent(
                USER_ID,
                PortfolioEvents.INITIATIVE_REGISTERED,
                "Hi",
                "Body",
                "PROJECT",
                "00000000-0000-4000-8000-000000000601");
    }
}
