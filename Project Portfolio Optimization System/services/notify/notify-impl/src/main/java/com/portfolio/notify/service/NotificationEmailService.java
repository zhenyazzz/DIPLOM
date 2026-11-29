package com.portfolio.notify.service;

import java.util.UUID;

public interface NotificationEmailService {

    EmailSendResult send(UUID userId, String title, String body);

    record EmailSendResult(boolean sent, String errorCode, String errorMessage) {

        public static EmailSendResult ok() {
            return new EmailSendResult(true, null, null);
        }

        public static EmailSendResult failed(String code, String message) {
            return new EmailSendResult(false, code, message);
        }
    }
}
