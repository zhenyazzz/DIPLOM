package com.portfolio.notify.support;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "notify.email")
public class NotifyEmailProperties {

    /** stub = log only; smtp = JavaMailSender */
    private String mode = "stub";

    /** From address; defaults to spring.mail.username when blank. */
    private String from = "";

    /** If set, all emails go here (demo / self-test). */
    private String overrideTo = "";

    /** Optional frontend base URL for CTA links in HTML mail. */
    private String appBaseUrl = "";

    public boolean smtpEnabled() {
        return "smtp".equalsIgnoreCase(mode);
    }
}
