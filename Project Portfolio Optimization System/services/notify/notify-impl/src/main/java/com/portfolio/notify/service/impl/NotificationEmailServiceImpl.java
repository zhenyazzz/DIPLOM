package com.portfolio.notify.service.impl;

import com.portfolio.notify.integration.IdentityClient;
import com.portfolio.notify.service.NotificationEmailService;
import com.portfolio.notify.support.NotifyEmailProperties;
import jakarta.mail.internet.MimeMessage;
import java.util.UUID;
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

    @Override
    public EmailSendResult send(UUID userId, String title, String body) {
        String to = resolveTo(userId);
        if (to == null) {
            return EmailSendResult.failed("NO_RECIPIENT", "Recipient email not resolved");
        }
        if (!properties.smtpEnabled()) {
            log.info("email stub: to={} user={} title={}", to, userId, title);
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
            helper.setSubject(title == null ? "PORTFEL" : title);
            helper.setText(body == null ? "" : body, false);
            sender.send(message);
            log.info("email sent: to={} user={} title={}", to, userId, title);
            return EmailSendResult.ok();
        } catch (Exception ex) {
            log.warn("email send failed: to={} user={}: {}", to, userId, ex.getMessage());
            return EmailSendResult.failed("SMTP_ERROR", trim(ex.getMessage(), 500));
        }
    }

    private String resolveTo(UUID userId) {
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
