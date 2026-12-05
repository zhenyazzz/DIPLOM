package com.portfolio.notify.support;

import static org.assertj.core.api.Assertions.assertThat;

import com.portfolio.contracts.PortfolioEvents;
import org.junit.jupiter.api.Test;

class NotificationEmailRendererTest {

    private final NotificationEmailRenderer renderer = new NotificationEmailRenderer();

    @Test
    void rendersRegisteredInitiativeInPortfelStyle() {
        String html = renderer.render(
                PortfolioEvents.INITIATIVE_REGISTERED,
                "Зарегистрирована инициатива",
                "PRJ-1 Demo: DRAFT",
                "PROJECT",
                "00000000-0000-4000-8000-000000000601",
                "http://localhost:5173");

        assertThat(html).contains("PORTFEL");
        assertThat(html).contains("Регистрация");
        assertThat(html).contains("Зарегистрирована инициатива");
        assertThat(html).contains("PRJ-1 Demo: DRAFT");
        assertThat(html).contains("#d97757");
        assertThat(html).contains("http://localhost:5173/projects");
        assertThat(html).contains("PROJECT");
    }

    @Test
    void rejectedUsesRejectAccentAndEscapesHtml() {
        String html = renderer.render(
                PortfolioEvents.INITIATIVE_REJECTED,
                "Отклонено <script>",
                "Причина: A & B",
                "PROJECT",
                null,
                null);

        assertThat(html).contains("#a73d39");
        assertThat(html).contains("Отклонено &lt;script&gt;");
        assertThat(html).contains("A &amp; B");
        assertThat(html).doesNotContain("{{title}}");
        assertThat(html).doesNotContain("href=");
    }

    @Test
    void importFailedLinksToFinance() {
        String html = renderer.render(
                PortfolioEvents.IMPORT_FAILED,
                "Импорт финансов не выполнен",
                "bad row",
                "IMPORT_SESSION",
                "sid",
                "https://app.example/");

        assertThat(html).contains("https://app.example/finance");
        assertThat(html).contains("Сбой импорта");
    }
}
