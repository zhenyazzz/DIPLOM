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
  listNotifications,
  markNotificationRead,
  mergeIncomingNotification,
  notificationErrorDetail,
  notificationsSocketUrl,
  parseSocketNotification,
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

type NotificationsProviderProps = Readonly<{
  children: ReactNode;
}>;

export function NotificationsProvider({ children }: NotificationsProviderProps) {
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

    const onMessage = (event: MessageEvent) => {
      const incoming = parseSocketNotification(String(event.data));
      if (!incoming) return;
      setItems((prev) => mergeIncomingNotification(prev, incoming));
    };

    const scheduleReconnect = () => {
      if (!stopped) retry = window.setTimeout(connect, 3000);
    };

    const connect = () => {
      const url = notificationsSocketUrl();
      if (!url || stopped) return;
      socket = new WebSocket(url);
      socket.onmessage = onMessage;
      socket.onclose = scheduleReconnect;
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
