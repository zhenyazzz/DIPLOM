import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from "react";
import { useAuth } from "../auth/AuthContext";
import {
  isAppNotification,
  listNotifications,
  markNotificationRead,
  notificationErrorDetail,
  notificationsSocketUrl,
  type AppNotification,
} from "../lib/notifications";

type NotificationsState = {
  items: AppNotification[];
  unread: number;
  error: string | null;
  refresh: () => Promise<void>;
  markRead: (id: string) => Promise<void>;
};

const NotificationsContext = createContext<NotificationsState | null>(null);

export function NotificationsProvider({ children }: { children: ReactNode }) {
  const { user } = useAuth();
  const [items, setItems] = useState<AppNotification[]>([]);
  const [error, setError] = useState<string | null>(null);

  const refresh = useCallback(async () => {
    try {
      setItems(await listNotifications());
      setError(null);
    } catch (err) {
      setError(notificationErrorDetail(err));
      throw err;
    }
  }, []);

  const markRead = useCallback(async (id: string) => {
    await markNotificationRead(id);
    const readAt = new Date().toISOString();
    setItems((prev) => prev.map((item) => (item.id === id && !item.readAt ? { ...item, readAt } : item)));
  }, []);

  useEffect(() => {
    if (!user) {
      setItems([]);
      setError(null);
      return;
    }
    refresh().catch(() => undefined);
  }, [user, refresh]);

  useEffect(() => {
    if (!user) return;
    let socket: WebSocket | null = null;
    let stopped = false;
    let retry: number | undefined;

    const connect = () => {
      const url = notificationsSocketUrl();
      if (!url || stopped) return;
      socket = new WebSocket(url);
      socket.onmessage = (event) => {
        let parsed: unknown;
        try {
          parsed = JSON.parse(String(event.data));
        } catch {
          return;
        }
        if (!isAppNotification(parsed)) return;
        const incoming = parsed;
        setItems((prev) => {
          const index = prev.findIndex((item) => item.id === incoming.id);
          if (index === -1) return [incoming, ...prev];
          const next = prev.slice();
          next[index] = { ...next[index], ...incoming };
          return next;
        });
      };
      socket.onclose = () => {
        if (!stopped) retry = window.setTimeout(connect, 3000);
      };
    };

    connect();
    return () => {
      stopped = true;
      if (retry !== undefined) window.clearTimeout(retry);
      socket?.close();
    };
  }, [user]);

  const unread = useMemo(() => items.filter((item) => !item.readAt).length, [items]);

  const value = useMemo(
    () => ({ items, unread, error, refresh, markRead }),
    [items, unread, error, refresh, markRead],
  );

  return <NotificationsContext.Provider value={value}>{children}</NotificationsContext.Provider>;
}

export function useNotifications() {
  const ctx = useContext(NotificationsContext);
  if (!ctx) throw new Error("useNotifications outside NotificationsProvider");
  return ctx;
}
