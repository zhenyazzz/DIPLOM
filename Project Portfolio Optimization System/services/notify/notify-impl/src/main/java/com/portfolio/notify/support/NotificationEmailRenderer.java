package com.portfolio.notify.support;

import com.portfolio.contracts.PortfolioEvents;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.time.Year;
import java.util.Objects;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

@Component
public class NotificationEmailRenderer {

    private static final String TEMPLATE = "mail/notification.html";

    private final String layout;

    public NotificationEmailRenderer() {
        this.layout = loadLayout();
    }

    public String render(
            String eventType,
            String title,
            String body,
            String relatedEntityType,
            String relatedEntityId,
            String appBaseUrl) {
        NotificationEmailCopy.Model copy = NotificationEmailCopy.forEvent(eventType);
        String safeTitle = escape(blankTo(title, "Уведомление PORTFEL"));
        String safeBody = escape(blankTo(body, "—")).replace("\n", "<br/>");
        String html = layout
                .replace("{{subject}}", safeTitle)
                .replace("{{eventLabel}}", escape(copy.eventLabel()))
                .replace("{{eyebrow}}", escape(copy.eyebrow()))
                .replace("{{title}}", safeTitle)
                .replace("{{lead}}", escape(copy.lead()))
                .replace("{{body}}", safeBody)
                .replace("{{accent}}", copy.accent())
                .replace("{{entityBlock}}", entityBlock(relatedEntityType, relatedEntityId))
                .replace("{{ctaBlock}}", ctaBlock(appBaseUrl, copy.ctaLabel(), eventType))
                .replace("{{year}}", String.valueOf(Year.now().getValue()));
        return html;
    }

    private static String entityBlock(String type, String id) {
        if ((type == null || type.isBlank()) && (id == null || id.isBlank())) {
            return "";
        }
        StringBuilder sb = new StringBuilder();
        sb.append("<p style=\"margin:12px 0 0;font-family:'Source Sans 3',Helvetica,Arial,sans-serif;")
                .append("font-size:12px;line-height:1.45;color:#73726c;\">");
        if (type != null && !type.isBlank()) {
            sb.append("<span style=\"font-weight:500;color:#3d3d3a;\">")
                    .append(escape(type))
                    .append("</span>");
        }
        if (id != null && !id.isBlank()) {
            if (type != null && !type.isBlank()) {
                sb.append(" · ");
            }
            sb.append("<span style=\"font-family:'JetBrains Mono',Consolas,monospace;font-size:11px;color:#d97757;\">")
                    .append(escape(id))
                    .append("</span>");
        }
        sb.append("</p>");
        return sb.toString();
    }

    private static String ctaBlock(String appBaseUrl, String label, String eventType) {
        String href = resolveHref(appBaseUrl, eventType);
        if (href == null) {
            return "";
        }
        return """
            <tr>
              <td class="pad" style="padding:20px 32px 8px;">
                <a href="%s" style="display:inline-block;background:#141413;color:#faf9f5;text-decoration:none;\
font-family:'Source Sans 3',Helvetica,Arial,sans-serif;font-size:14px;font-weight:500;\
padding:10px 18px;border-radius:8px;">%s</a>
              </td>
            </tr>
            """
                .formatted(escapeAttr(href), escape(label));
    }

    private static String resolveHref(String appBaseUrl, String eventType) {
        if (appBaseUrl == null || appBaseUrl.isBlank()) {
            return null;
        }
        String base = appBaseUrl.endsWith("/") ? appBaseUrl.substring(0, appBaseUrl.length() - 1) : appBaseUrl.trim();
        if (PortfolioEvents.IMPORT_FAILED.equals(eventType)) {
            return base + "/finance";
        }
        return base + "/projects";
    }

    private static String loadLayout() {
        try (InputStream in = new ClassPathResource(TEMPLATE).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new IllegalStateException("Missing classpath template " + TEMPLATE, ex);
        }
    }

    private static String blankTo(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }

    private static String escape(String value) {
        return Objects.requireNonNullElse(value, "")
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
                .replace("\"", "&quot;");
    }

    private static String escapeAttr(String value) {
        return escape(value).replace("'", "&#39;");
    }
}
