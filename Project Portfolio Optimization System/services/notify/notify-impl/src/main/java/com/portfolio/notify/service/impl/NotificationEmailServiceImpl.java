package com.portfolio.notify.service.impl;

import com.portfolio.notify.integration.IdentityClient;
import com.portfolio.notify.service.NotificationEmailService;
import com.portfolio.notify.support.NotificationEmailRenderer;
import com.portfolio.notify.support.NotifyEmailProperties;
import jakarta.mail.internet.MimeMessage;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class NotificationEmailServiceImpl implements NotificationEmailService {

    private final NotifyEmailProperties properties;
    private final IdentityClient identity;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final NotificationEmailRenderer renderer;

    @Override
    public EmailSendResult send(EmailContent content) {
        String to = resolveTo(content.userId());
        if (to == null) {
            return EmailSendResult.failed("NO_RECIPIENT", "Recipient email not resolved");
        }
        String subject = content.title() == null || content.title().isBlank() ? "PORTFEL" : content.title();
        String html = renderer.render(
                content.eventType(),
                content.title(),
                content.body(),
                content.relatedEntityType(),
                content.relatedEntityId(),
                properties.getAppBaseUrl());
        if (!properties.smtpEnabled()) {
            log.info("email stub: to={} user={} event={} title={}", to, content.userId(), content.eventType(), subject);
            return EmailSendResult.ok();
        }
        JavaMailSender sender = mailSender.getIfAvailable();
        if (sender == null) {
            return EmailSendResult.failed("MAIL_NOT_CONFIGURED", "JavaMailSender is not available");
        }
        try {
            MimeMessage message = sender.createMimeMessage();
            MimeMessageHelper helper = new MimeMessageHelper(message, false, "UTF-8");
            String from = properties.getFrom() == null || properties.getFrom().isBlank()
                    ? null
                    : properties.getFrom().trim();
            if (from != null) {
                helper.setFrom(from);
            }
            helper.setTo(to);
            helper.setSubject(subject);
            helper.setText(html, true);
            sender.send(message);
            log.info("email sent: to={} user={} event={} title={}", to, content.userId(), content.eventType(), subject);
            return EmailSendResult.ok();
        } catch (Exception ex) {
            log.warn("email send failed: to={} user={}: {}", to, content.userId(), ex.getMessage());
            return EmailSendResult.failed("SMTP_ERROR", trim(ex.getMessage(), 500));
        }
    }

    private String resolveTo(java.util.UUID userId) {
        String override = properties.getOverrideTo();
        if (override != null && !override.isBlank()) {
            return override.trim();
        }
        return identity.findEmail(userId).orElse(null);
    }

    private static String trim(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
