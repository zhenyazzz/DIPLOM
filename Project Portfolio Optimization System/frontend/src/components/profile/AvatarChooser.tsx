import { useRef, useState } from "react";
import { Camera } from "lucide-react";
import { motion } from "motion/react";
import { AVATAR_PRESETS } from "../../data/avatarPresets";
import { saveAvatarChoice, type StoredAvatar } from "../../lib/avatar";
import { cn } from "../../lib/cn";
import { Button } from "../ui/Button";

const VIEW = 280;
const OUTPUT = 512;
const MAX_SOURCE_BYTES = 15 * 1024 * 1024;
const MAX_UPLOAD_BYTES = 1_048_576;

type Props = {
  userId: string;
  initials: string;
  choice: StoredAvatar;
  open: boolean;
  onClose: () => void;
  onMessage: (text: string) => void;
};

function clamp(value: number, display: number) {
  const limit = Math.max(0, (display - VIEW) / 2);
  return Math.min(limit, Math.max(-limit, value));
}

async function cropToDataUrl(image: HTMLImageElement, zoom: number, offsetX: number, offsetY: number) {
  const cover = Math.max(VIEW / image.naturalWidth, VIEW / image.naturalHeight);
  const scale = cover * zoom;
  const displayW = image.naturalWidth * scale;
  const displayH = image.naturalHeight * scale;
  const left = (VIEW - displayW) / 2 + offsetX;
  const top = (VIEW - displayH) / 2 + offsetY;
  const canvas = document.createElement("canvas");
  canvas.width = OUTPUT;
  canvas.height = OUTPUT;
  const context = canvas.getContext("2d");
  if (!context) throw new Error("Не удалось подготовить фото");
  const ratio = OUTPUT / VIEW;
  context.drawImage(image, left * ratio, top * ratio, displayW * ratio, displayH * ratio);

  for (const quality of [0.92, 0.8, 0.68, 0.55]) {
    const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, "image/jpeg", quality));
    if (blob && blob.size <= MAX_UPLOAD_BYTES) {
      return blobToDataUrl(blob);
    }
  }
  throw new Error("После кадрирования фото всё ещё больше 1 МБ");
}

function blobToDataUrl(blob: Blob) {
  return new Promise<string>((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => resolve(String(reader.result));
    reader.onerror = () => reject(new Error("Не удалось прочитать фото"));
    reader.readAsDataURL(blob);
  });
}

function fileToDataUrl(file: File) {
  return blobToDataUrl(file);
}

export function AvatarChooser({ userId, initials, choice, open, onClose, onMessage }: Props) {
  const fileRef = useRef<HTMLInputElement>(null);
  const imageRef = useRef<HTMLImageElement>(null);
  const dragRef = useRef<{ x: number; y: number; ox: number; oy: number } | null>(null);
  const [step, setStep] = useState<"pick" | "crop">("pick");
  const [previewUrl, setPreviewUrl] = useState<string | null>(null);
  const [natural, setNatural] = useState<{ w: number; h: number } | null>(null);
  const [zoom, setZoom] = useState(1);
  const [offset, setOffset] = useState({ x: 0, y: 0 });
  const [sourceFile, setSourceFile] = useState<File | null>(null);
  const [editingExisting, setEditingExisting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  if (!open) return null;

  const cover = natural ? Math.max(VIEW / natural.w, VIEW / natural.h) : 1;
  const displayW = natural ? natural.w * cover * zoom : VIEW;
  const displayH = natural ? natural.h * cover * zoom : VIEW;
  const selectedPreset = choice.kind === "preset" ? choice.presetId : null;

  function resetCrop() {
    setStep("pick");
    setNatural(null);
    setZoom(1);
    setOffset({ x: 0, y: 0 });
    setSourceFile(null);
    setEditingExisting(false);
    if (previewUrl?.startsWith("blob:")) URL.revokeObjectURL(previewUrl);
    setPreviewUrl(null);
  }

  function closeAll() {
    resetCrop();
    setError(null);
    onClose();
  }

  function openCrop(file: File, existing = false) {
    if (!["image/png", "image/jpeg", "image/webp"].includes(file.type)) {
      setError("Можно загрузить PNG, JPEG или WebP");
      return;
    }
    if (file.size > MAX_SOURCE_BYTES) {
      setError("Файл больше 15 МБ");
      return;
    }
    setError(null);
    setNatural(null);
    setSourceFile(file);
    setEditingExisting(existing);
    if (!existing) {
      setZoom(1);
      setOffset({ x: 0, y: 0 });
    }
    if (previewUrl?.startsWith("blob:")) URL.revokeObjectURL(previewUrl);
    setPreviewUrl(URL.createObjectURL(file));
    setStep("crop");
  }

  function choosePreset(presetId: string | null) {
    saveAvatarChoice(userId, presetId ? { kind: "preset", presetId } : { kind: "initials" });
    onMessage(presetId ? "Аватар обновлён" : "Стоят инициалы");
    closeAll();
  }

  async function editCurrentPhoto() {
    if (choice.kind !== "photo") return;
    const response = await fetch(choice.source);
    const blob = await response.blob();
    const file = new File([blob], "photo", { type: blob.type || "image/jpeg" });
    setZoom(choice.zoom);
    setOffset({ x: choice.offsetX, y: choice.offsetY });
    openCrop(file, true);
  }

  async function saveCrop() {
    const image = imageRef.current;
    if (!image || !natural || !sourceFile) return;
    try {
      const photo = await cropToDataUrl(image, zoom, offset.x, offset.y);
      const source = sourceFile.size < 700_000 ? await fileToDataUrl(sourceFile) : photo;
      saveAvatarChoice(userId, {
        kind: "photo",
        photo,
        source,
        zoom,
        offsetX: offset.x,
        offsetY: offset.y,
      });
      onMessage("Фото сохранено");
      closeAll();
    } catch (err) {
      setError(err instanceof Error ? err.message : "Не удалось сохранить фото");
    }
  }

  return (
    <div className="fixed inset-0 z-50 grid place-items-center bg-black/70 p-4" onClick={closeAll}>
      <motion.div
        initial={{ opacity: 0, y: 12 }}
        animate={{ opacity: 1, y: 0 }}
        onClick={(event) => event.stopPropagation()}
        className="max-h-[90svh] w-full max-w-xl overflow-y-auto rounded-xl border border-hairline bg-panel p-5"
      >
        {step === "pick" ? (
          <>
            <p className="meta mb-1">Профиль</p>
            <h2 className="font-display text-3xl text-paper">Аватар</h2>
            <p className="mt-2 text-[14px] text-mute">Выберите портрет из набора или загрузите своё фото.</p>
            <div className="mt-4 flex flex-wrap gap-2">
              <Button variant="line" onClick={() => fileRef.current?.click()}>
                <Camera size={14} />
                Своё фото
              </Button>
              {choice.kind === "photo" && (
                <Button variant="ghost" onClick={() => void editCurrentPhoto()}>
                  Изменить кадр
                </Button>
              )}
              <Button variant="ghost" onClick={() => choosePreset(null)}>
                Инициалы {initials}
              </Button>
            </div>
            <div className="mt-4 grid grid-cols-4 gap-2 sm:grid-cols-8">
              {AVATAR_PRESETS.map((preset) => (
                <button
                  key={preset.id}
                  type="button"
                  title={preset.label}
                  onClick={() => choosePreset(preset.id)}
                  className={cn(
                    "overflow-hidden rounded-lg border bg-ink",
                    selectedPreset === preset.id ? "border-accent" : "border-hairline hover:border-hairline-strong",
                  )}
                >
                  <img src={preset.src} alt={preset.label} className="aspect-square w-full object-cover" />
                </button>
              ))}
            </div>
          </>
        ) : (
          <>
            <p className="meta mb-1">Своё фото</p>
            <h2 className="font-display text-3xl text-paper">Кадр</h2>
            <p className="mt-2 text-[14px] text-mute">Сдвиньте фото и измените размер.</p>
            <div
              className="relative mx-auto mt-4 overflow-hidden rounded-xl border border-hairline bg-ink"
              style={{ width: VIEW, height: VIEW, maxWidth: "100%" }}
              onPointerDown={(event) => {
                event.currentTarget.setPointerCapture(event.pointerId);
                dragRef.current = { x: event.clientX, y: event.clientY, ox: offset.x, oy: offset.y };
              }}
              onPointerMove={(event) => {
                const drag = dragRef.current;
                if (!drag) return;
                setOffset({
                  x: clamp(drag.ox + event.clientX - drag.x, displayW),
                  y: clamp(drag.oy + event.clientY - drag.y, displayH),
                });
              }}
              onPointerUp={() => {
                dragRef.current = null;
              }}
            >
              {previewUrl && (
                <img
                  ref={imageRef}
                  src={previewUrl}
                  alt=""
                  draggable={false}
                  onLoad={(event) =>
                    setNatural({
                      w: event.currentTarget.naturalWidth,
                      h: event.currentTarget.naturalHeight,
                    })
                  }
                  className="absolute max-w-none select-none"
                  style={{
                    width: displayW,
                    height: displayH,
                    left: (VIEW - displayW) / 2 + offset.x,
                    top: (VIEW - displayH) / 2 + offset.y,
                  }}
                />
              )}
            </div>
            <label className="mt-4 grid gap-2 text-[13px] text-mute">
              Размер
              <input
                type="range"
                min={1}
                max={3}
                step={0.01}
                value={zoom}
                onChange={(event) => {
                  const next = Number(event.target.value);
                  setZoom(next);
                  const nextW = natural ? natural.w * cover * next : VIEW;
                  const nextH = natural ? natural.h * cover * next : VIEW;
                  setOffset((current) => ({
                    x: clamp(current.x, nextW),
                    y: clamp(current.y, nextH),
                  }));
                }}
              />
            </label>
            <div className="mt-4 flex flex-wrap gap-2">
              {editingExisting && (
                <Button
                  variant="danger"
                  onClick={() => {
                    saveAvatarChoice(userId, { kind: "initials" });
                    onMessage("Фото удалено");
                    closeAll();
                  }}
                >
                  Удалить
                </Button>
              )}
              <Button variant="ghost" onClick={resetCrop}>
                Назад
              </Button>
              <Button disabled={!natural || !sourceFile} onClick={() => void saveCrop()}>
                Сохранить
              </Button>
            </div>
          </>
        )}
        {error && <p className="mt-3 text-[13px] text-reject">{error}</p>}
        <input
          ref={fileRef}
          type="file"
          accept="image/png,image/jpeg,image/webp"
          className="hidden"
          onChange={(event) => {
            const file = event.target.files?.[0];
            event.target.value = "";
            if (file) openCrop(file);
          }}
        />
      </motion.div>
    </div>
  );
}
