import { useEffect, useState } from "react";
import { presetAvatarSrc } from "../data/avatarPresets";

const eventName = "portfolio-avatar";

export type StoredAvatar =
  | { kind: "initials" }
  | { kind: "preset"; presetId: string }
  | {
      kind: "photo";
      photo: string;
      source: string;
      zoom: number;
      offsetX: number;
      offsetY: number;
    };

function storageKey(userId: string) {
  return `portfolio.avatar.v2.${userId}`;
}

function legacyKey(userId: string) {
  return `portfolio.avatar.${userId}`;
}

function readRaw(userId: string): StoredAvatar {
  try {
    const raw = localStorage.getItem(storageKey(userId));
    if (raw) return JSON.parse(raw) as StoredAvatar;
    const legacy = localStorage.getItem(legacyKey(userId));
    if (legacy?.startsWith("data:")) {
      return { kind: "photo", photo: legacy, source: legacy, zoom: 1, offsetX: 0, offsetY: 0 };
    }
  } catch {
    /* ignore broken storage */
  }
  return { kind: "initials" };
}

function publish(userId: string, value: StoredAvatar) {
  localStorage.setItem(storageKey(userId), JSON.stringify(value));
  window.dispatchEvent(new Event(eventName));
}

export function saveAvatarChoice(userId: string, value: StoredAvatar) {
  publish(userId, value);
}

export function avatarImageSrc(choice: StoredAvatar): string | null {
  if (choice.kind === "preset") return presetAvatarSrc(choice.presetId);
  if (choice.kind === "photo") return choice.photo;
  return null;
}

export function useAvatarChoice(userId: string | undefined) {
  const [choice, setChoice] = useState<StoredAvatar>({ kind: "initials" });

  useEffect(() => {
    if (!userId) {
      setChoice({ kind: "initials" });
      return;
    }
    const sync = () => setChoice(readRaw(userId));
    sync();
    window.addEventListener(eventName, sync);
    window.addEventListener("storage", sync);
    return () => {
      window.removeEventListener(eventName, sync);
      window.removeEventListener("storage", sync);
    };
  }, [userId]);

  return choice;
}

export function useAvatar(userId: string | undefined) {
  return avatarImageSrc(useAvatarChoice(userId));
}
