package com.portfolio.notify.support;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;

@Getter
@Setter
@ConfigurationProperties(prefix = "notify.email")
public class NotifyEmailProperties {


    private String mode = "stub";


    private String from = "";


    private String overrideTo = "";


    private String appBaseUrl = "";

    public boolean smtpEnabled() {
        return "smtp".equalsIgnoreCase(mode);
    }
}
