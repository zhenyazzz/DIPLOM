import { useEffect, useMemo, useState } from "react";
import { Bell, Check, CheckCheck, ChevronLeft, ChevronRight } from "lucide-react";
import { motion } from "motion/react";
import { Button } from "../components/ui/Button";
import { fadeUp, listItem, staggerContainer, staggerFast } from "../lib/motion";
import {
  NOTIFICATIONS_PAGE_SIZE,
  isUnread,
  paginateNotifications,
} from "../lib/notifications";
import { useNotifications } from "../notifications/NotificationsProvider";

export function NotificationsPage() {
  const { items, unread, error, refresh, markRead, clearAll } = useNotifications();
  const [page, setPage] = useState(1);
  const [busyId, setBusyId] = useState<string | null>(null);
  const [clearing, setClearing] = useState(false);

  const { pageItems, page: safePage, totalPages } = useMemo(
    () => paginateNotifications(items, page, NOTIFICATIONS_PAGE_SIZE),
    [items, page],
  );

  useEffect(() => {
    setPage(safePage);
  }, [safePage]);

  function eventLabel(type: string): string {
    switch (type) {
      case "IMPORT_PUBLISHED":
        return "Финансовый снимок";
      case "IMPORT_FAILED":
        return "Ошибка импорта";
      case "RUN_COMPLETED":
        return "Расчёт завершён";
      case "RUN_FAILED":
        return "Ошибка расчёта";
      case "RUN_STALE":
        return "Сценарий устарел";
      case "INITIATIVE_APPROVED":
        return "Инициатива в портфеле";
      case "INITIATIVE_EVALUATED":
        return "Оценка";
      case "INITIATIVE_REVIEW_STARTED":
        return "Экспертиза";
      default:
        return "Событие";
    }
  }

  async function onMarkRead(id: string) {
    setBusyId(id);
    try {
      await markRead(id);
    } catch {
      /* error text is in provider */
    } finally {
      setBusyId(null);
    }
  }

  async function onClear() {
    setClearing(true);
    try {
      await clearAll();
    } catch {
      /* error text is in provider */
    } finally {
      setClearing(false);
    }
  }

  return (
    <motion.div variants={staggerContainer} initial="hidden" animate="show">
      <motion.div
        variants={fadeUp}
        className="mb-7 flex flex-wrap items-end justify-between gap-4 border-b border-hairline pb-6"
      >
        <div>
          <p className="meta mb-3 text-accent">События</p>
          <h1 className="font-display text-4xl tracking-[-0.04em] text-paper sm:text-5xl">
            Уведомления
          </h1>
          <p className="mt-2 text-[15px] text-mute">
            {unread > 0 ? `${unread} непрочитанных` : "Все прочитаны"} · {items.length} всего · по{" "}
            {NOTIFICATIONS_PAGE_SIZE} на странице
          </p>
        </div>
        <div className="flex flex-wrap gap-2">
          <Button variant="line" onClick={() => refresh().catch(() => undefined)}>
            <Bell size={14} />
            Обновить
          </Button>
          <Button variant="danger" disabled={items.length === 0 || clearing} onClick={() => void onClear()}>
            <CheckCheck size={14} />
            {clearing ? "Очистка…" : "Очистить"}
          </Button>
        </div>
      </motion.div>

      {error && <p className="mb-4 text-[14px] text-reject">{error}</p>}

      <motion.ul variants={staggerFast} initial="hidden" animate="show" className="space-y-2">
        {pageItems.map((item) => (
          <motion.li
            key={item.id}
            variants={listItem}
            className={`rounded-xl border border-hairline bg-panel p-4 shadow-card ${isUnread(item) ? "border-l-2 border-l-accent" : "opacity-70"}`}
          >
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <p className="text-[12px] font-medium text-mute">{eventLabel(item.eventType)}</p>
                <h2 className="mt-1 text-[16px] font-medium text-paper">{item.title}</h2>
                <p className="mt-1 text-[14px] text-dim">{item.body}</p>
                <p className="mt-2 text-[12px] text-mute">
                  {new Date(item.createdAt).toLocaleString("ru-RU")}
                  {!isUnread(item) && " · прочитано"}
                </p>
              </div>
              {isUnread(item) && (
                <Button
                  variant="ghost"
                  disabled={busyId === item.id}
                  onClick={() => void onMarkRead(item.id)}
                >
                  <Check size={14} />
                  {busyId === item.id ? "…" : "Прочитано"}
                </Button>
              )}
            </div>
          </motion.li>
        ))}
        {items.length === 0 && !error && (
          <li className="rounded-xl border border-hairline bg-panel px-4 py-10 text-center text-[14px] text-mute shadow-card">
            Уведомлений пока нет. Они появятся после импорта или смены статуса инициативы.
          </li>
        )}
      </motion.ul>

      {items.length > 0 && (
        <div className="mt-6 flex flex-wrap items-center justify-between gap-3 border-t border-hairline pt-4">
          <p className="text-[13px] text-mute">
            Страница {safePage} из {totalPages}
          </p>
          <div className="flex gap-2">
            <Button
              variant="line"
              disabled={safePage <= 1}
              onClick={() => setPage((current) => Math.max(1, current - 1))}
            >
              <ChevronLeft size={14} />
              Назад
            </Button>
            <Button
              variant="line"
              disabled={safePage >= totalPages}
              onClick={() => setPage((current) => Math.min(totalPages, current + 1))}
            >
              Вперёд
              <ChevronRight size={14} />
            </Button>
          </div>
        </div>
      )}
    </motion.div>
  );
}
