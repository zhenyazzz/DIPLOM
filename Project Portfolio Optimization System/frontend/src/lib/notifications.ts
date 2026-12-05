import { api, getToken, type ApiError } from "./api";

export type AppNotification = {
  id: string;
  channel?: string;
  title: string;
  body: string;
  eventType: string;
  relatedEntityType: string | null;
  relatedEntityId: string | null;
  readAt: string | null;
  createdAt: string;
};

export const NOTIFICATIONS_PAGE_SIZE = 10;

/** Compact JWT shape only — rejects arbitrary strings before opening a socket. */
const JWT_SHAPE = /^[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+$/;

export function listNotifications(): Promise<AppNotification[]> {
  return api<AppNotification[]>("/api/v1/notifications");
}

export function markNotificationRead(id: string): Promise<void> {
  return api<void>(`/api/v1/notifications/${id}/read`, { method: "POST" });
}

export function markAllNotificationsRead(): Promise<void> {
  return api<void>("/api/v1/notifications/read-all", { method: "POST" });
}

export function deleteAllNotifications(): Promise<void> {
  return api<void>("/api/v1/notifications", { method: "DELETE" });
}

export function notificationsSocketUrl(): string | null {
  const token = getToken();
  if (!token || typeof window === "undefined") return null;
  if (!JWT_SHAPE.test(token)) return null;

  const url = new URL("/ws/notifications", window.location.origin);
  url.protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
  url.searchParams.set("access_token", token);
  return url.toString();
}

export function isAppNotification(value: unknown): value is AppNotification {
  if (!value || typeof value !== "object") return false;
  const item = value as Partial<AppNotification>;
  return typeof item.id === "string" && typeof item.title === "string" && typeof item.createdAt === "string";
}

export function isUnread(item: AppNotification): boolean {
  return item.readAt == null || item.readAt === "";
}

export function countUnread(items: AppNotification[]): number {
  return items.reduce((sum, item) => sum + (isUnread(item) ? 1 : 0), 0);
}

export function mergeIncomingNotification(
  prev: AppNotification[],
  incoming: AppNotification,
): AppNotification[] {
  const index = prev.findIndex((item) => item.id === incoming.id);
  if (index === -1) return [incoming, ...prev];
  const next = prev.slice();
  next[index] = { ...next[index], ...incoming };
  return next;
}

export function markLocalRead(prev: AppNotification[], id: string, readAt: string): AppNotification[] {
  return prev.map((item) => (item.id === id && isUnread(item) ? { ...item, readAt } : item));
}

export function markLocalAllRead(prev: AppNotification[], readAt: string): AppNotification[] {
  return prev.map((item) => (isUnread(item) ? { ...item, readAt } : item));
}

export function paginateNotifications(
  items: AppNotification[],
  page: number,
  pageSize = NOTIFICATIONS_PAGE_SIZE,
): { pageItems: AppNotification[]; page: number; totalPages: number } {
  const totalPages = Math.max(1, Math.ceil(items.length / pageSize) || 1);
  const safePage = Math.min(Math.max(1, page), totalPages);
  const start = (safePage - 1) * pageSize;
  return {
    page: safePage,
    totalPages,
    pageItems: items.slice(start, start + pageSize),
  };
}

export function parseSocketNotification(raw: string): AppNotification | null {
  try {
    const parsed: unknown = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object") return null;
    if ("type" in parsed && (parsed as { type?: string }).type === "connected") return null;
    return isAppNotification(parsed) ? parsed : null;
  } catch {
    return null;
  }
}

export function notificationErrorDetail(err: unknown): string {
  const apiError = err as ApiError;
  return apiError.detail ?? "Не удалось загрузить уведомления";
}
