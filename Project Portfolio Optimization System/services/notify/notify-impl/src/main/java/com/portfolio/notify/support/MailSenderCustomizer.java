package com.portfolio.notify.support;

import java.util.Properties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.config.BeanPostProcessor;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.stereotype.Component;

/**
 * Gmail shows an app password in groups of four. SMTP must receive the 16 characters without spaces.
 */
@Slf4j
@Component
public class MailSenderCustomizer implements BeanPostProcessor {

    @Override
    public Object postProcessAfterInitialization(Object bean, String beanName) {
        if (!(bean instanceof JavaMailSenderImpl mail)) {
            return bean;
        }
        String password = mail.getPassword();
        if (password != null) {
            String normalized = password.replace(" ", "");
            mail.setPassword(normalized);
            log.info("SMTP password loaded, length={}", normalized.length());
        }
        Properties props = mail.getJavaMailProperties();
        props.put("mail.smtp.auth", "true");
        props.put("mail.smtp.starttls.enable", "true");
        props.put("mail.smtp.starttls.required", "true");
        props.put("mail.smtp.connectiontimeout", "10000");
        props.put("mail.smtp.timeout", "15000");
        props.put("mail.smtp.writetimeout", "15000");
        if (mail.getHost() != null && !mail.getHost().isBlank()) {
            props.put("mail.smtp.ssl.trust", mail.getHost());
        }
        log.info("SMTP sender host={} port={} user={}", mail.getHost(), mail.getPort(), mail.getUsername());
        return mail;
    }
}
