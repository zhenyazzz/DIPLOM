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

export function listNotifications(): Promise<AppNotification[]> {
  return api<AppNotification[]>("/api/v1/notifications");
}

export function markNotificationRead(id: string): Promise<void> {
  return api<void>(`/api/v1/notifications/${id}/read`, { method: "POST" });
}

export function notificationsSocketUrl(): string | null {
  const token = getToken();
  if (!token || typeof window === "undefined") return null;
  const protocol = window.location.protocol === "https:" ? "wss:" : "ws:";
  return `${protocol}//${window.location.host}/ws/notifications?access_token=${encodeURIComponent(token)}`;
}

export function isAppNotification(value: unknown): value is AppNotification {
  if (!value || typeof value !== "object") return false;
  const item = value as Partial<AppNotification>;
  return typeof item.id === "string" && typeof item.title === "string" && typeof item.createdAt === "string";
}

export function notificationErrorDetail(err: unknown): string {
  const apiError = err as ApiError;
  return apiError.detail ?? "Не удалось загрузить уведомления";
}
