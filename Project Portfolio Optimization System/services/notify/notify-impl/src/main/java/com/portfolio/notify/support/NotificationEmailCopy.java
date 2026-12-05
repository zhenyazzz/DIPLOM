package com.portfolio.notify.support;

import com.portfolio.contracts.PortfolioEvents;

/** Per-event copy and accent for HTML mail (PORTFEL light theme). */
public final class NotificationEmailCopy {

    public static final String ACCENT = "#d97757";
    public static final String SIGNAL = "#788c5d";
    public static final String AMBER = "#b58a3c";
    public static final String REJECT = "#a73d39";

    private NotificationEmailCopy() {}

    public record Model(String eventLabel, String eyebrow, String lead, String accent, String ctaLabel) {}

    public static Model forEvent(String eventType) {
        if (eventType == null) {
            return generic();
        }
        return switch (eventType) {
            case PortfolioEvents.INITIATIVE_REGISTERED -> new Model(
                    "Инициатива",
                    "Регистрация",
                    "Новая инициатива зарегистрирована в реестре PORTFEL. Карточка доступна в разделе проектов.",
                    ACCENT,
                    "Открыть проекты");
            case PortfolioEvents.INITIATIVE_APPROVED -> new Model(
                    "Портфель",
                    "Включение в портфель",
                    "Инициатива одобрена и включена в портфель. Дальнейшие сценарии можно строить на её основе.",
                    SIGNAL,
                    "Открыть проекты");
            case PortfolioEvents.INITIATIVE_RETURNED -> new Model(
                    "Доработка",
                    "Возврат на доработку",
                    "Инициатива возвращена инициатору. Проверьте замечания и обновите материалы перед повторной подачей.",
                    AMBER,
                    "Открыть проекты");
            case PortfolioEvents.INITIATIVE_REJECTED -> new Model(
                    "Решение",
                    "Отклонение",
                    "Инициатива отклонена. Подробности решения указаны ниже.",
                    REJECT,
                    "Открыть проекты");
            case PortfolioEvents.IMPORT_FAILED -> new Model(
                    "Финансы",
                    "Сбой импорта",
                    "Импорт финансового файла не выполнен. Исправьте данные и повторите загрузку.",
                    REJECT,
                    "Открыть финансы");
            default -> generic();
        };
    }

    private static Model generic() {
        return new Model("Событие", "Уведомление", "В PORTFEL произошло событие, требующее внимания.", ACCENT, "Открыть PORTFEL");
    }
}
