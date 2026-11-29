import { useCallback, useEffect, useState } from "react";
import { Bell, Check } from "lucide-react";
import { motion } from "motion/react";
import { Button } from "../components/ui/Button";
import { api, type ApiError } from "../lib/api";
import { fadeUp, listItem, staggerContainer, staggerFast } from "../lib/motion";

type Notification = {
  id: string;
  title: string;
  body: string;
  eventType: string;
  relatedEntityType: string | null;
  relatedEntityId: string | null;
  readAt: string | null;
  createdAt: string;
};

export function NotificationsPage() {
  const [items, setItems] = useState<Notification[]>([]);
  const [error, setError] = useState<string | null>(null);

  const load = useCallback(async () => {
    setItems(await api<Notification[]>("/api/v1/notifications"));
  }, []);

  useEffect(() => {
    load().catch((err: ApiError) => setError(err.detail ?? "Не удалось загрузить уведомления"));
  }, [load]);

  async function markRead(id: string) {
    await api<void>(`/api/v1/notifications/${id}/read`, { method: "POST" });
    await load();
  }

  const unread = items.filter((n) => !n.readAt).length;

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
      default:
        return "Событие";
    }
  }

  return (
    <motion.div variants={staggerContainer} initial="hidden" animate="show">
      <motion.div variants={fadeUp} className="mb-7 flex flex-wrap items-end justify-between gap-4 border-b border-hairline pb-6">
        <div>
          <p className="meta mb-3">События</p>
          <h1 className="font-display text-4xl text-paper sm:text-5xl">Уведомления</h1>
          <p className="mt-2 text-[15px] text-mute">
            {unread > 0 ? `${unread} непрочитанных` : "Все прочитаны"} · импорт финансов и смена статусов
          </p>
        </div>
        <Button variant="line" onClick={() => load().catch(() => undefined)}>
          <Bell size={14} />
          Обновить
        </Button>
      </motion.div>

      {error && <p className="mb-4 text-[14px] text-reject">{error}</p>}

      <motion.ul variants={staggerFast} initial="hidden" animate="show" className="space-y-2">
        {items.map((item) => (
          <motion.li
            key={item.id}
            variants={listItem}
            className={`rounded-lg border border-hairline bg-panel p-4 ${item.readAt ? "opacity-70" : ""}`}
          >
            <div className="flex flex-wrap items-start justify-between gap-3">
              <div>
                <p className="text-[12px] font-medium text-mute">{eventLabel(item.eventType)}</p>
                <h2 className="mt-1 text-[16px] font-medium text-paper">{item.title}</h2>
                <p className="mt-1 text-[14px] text-dim">{item.body}</p>
                <p className="mt-2 text-[12px] text-mute">
                  {new Date(item.createdAt).toLocaleString("ru-RU")}
                </p>
              </div>
              {!item.readAt && (
                <Button variant="ghost" onClick={() => markRead(item.id)}>
                  <Check size={14} />
                  Прочитано
                </Button>
              )}
            </div>
          </motion.li>
        ))}
        {items.length === 0 && !error && (
          <li className="rounded-lg border border-hairline bg-panel px-4 py-10 text-center text-[14px] text-mute">
            Уведомлений пока нет. Они появятся после импорта или смены статуса инициативы.
          </li>
        )}
      </motion.ul>
    </motion.div>
  );
}
