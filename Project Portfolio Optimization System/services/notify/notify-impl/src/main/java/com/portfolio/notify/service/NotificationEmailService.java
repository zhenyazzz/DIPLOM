package com.portfolio.notify.service;

import java.util.UUID;

public interface NotificationEmailService {

    EmailSendResult send(EmailContent content);

    record EmailContent(
            UUID userId,
            String eventType,
            String title,
            String body,
            String relatedEntityType,
            String relatedEntityId) {}

    record EmailSendResult(boolean sent, String errorCode, String errorMessage) {

        public static EmailSendResult ok() {
            return new EmailSendResult(true, null, null);
        }

        public static EmailSendResult failed(String code, String message) {
            return new EmailSendResult(false, code, message);
        }
    }
}
