package com.portfolio.notify;

import com.portfolio.common.web.config.EnableCommonWeb;
import com.portfolio.notify.support.NotifyEmailProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.data.jpa.repository.config.EnableJpaAuditing;

@SpringBootApplication
@EnableCommonWeb(problemDetails = false)
@EnableJpaAuditing
@EnableConfigurationProperties(NotifyEmailProperties.class)
public class NotifyApplication {

    public static void main(String[] args) {
        SpringApplication.run(NotifyApplication.class, args);
    }
}
