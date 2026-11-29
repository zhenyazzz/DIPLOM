import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { CheckCircle2, Upload } from "lucide-react";
import { motion } from "motion/react";
import { useAuth } from "../auth/AuthContext";
import { Button } from "../components/ui/Button";
import { Field, Input } from "../components/ui/Input";
import { api, graphql } from "../lib/api";
import { humanError } from "../lib/errors";
import { IMPORT_STATUS_LABEL, formatDiscountRate, money } from "../lib/status";
import { fadeUp, staggerContainer } from "../lib/motion";

type ImportSession = {
  id: string;
  fileId: string;
  sha256: string;
  status: string;
  rowCount: number | null;
  errorCount: number | null;
  publishedSnapshotId: string | null;
  createdAt: string;
  errors: { rowNo: number | null; columnName: string | null; code: string; message: string }[];
};

type Snapshot = {
  id: string;
  label: string | null;
  discountRate: number;
  npv: number;
  publishedAt: string;
  projects: { projectId: string; npv: number; cashFlows: { periodIndex: number; amount: number }[] }[];
};

type ProjectRef = { id: string; code: string; title: string };

function importTitle(item: ImportSession, index: number): string {
  const date = new Date(item.createdAt).toLocaleString("ru-RU", {
    day: "2-digit",
    month: "short",
    hour: "2-digit",
    minute: "2-digit",
  });
  return `Импорт ${index} · ${date}`;
}

function snapshotTitle(snap: Snapshot, index: number): string {
  if (snap.label && snap.label.trim()) return snap.label.trim();
  return `Финансовый снимок ${index}`;
}

function errorLabel(code: string): string {
  switch (code) {
    case "INVALID_PROJECT_ID":
    case "INVALID_PROJECT_CODE":
    case "UNKNOWN_PROJECT_CODE":
      return "Неизвестный код проекта";
    case "INVALID_PERIOD":
      return "Неверный период";
    case "INVALID_AMOUNT":
      return "Неверная сумма";
    case "MISSING_VALUE":
      return "Пустое значение";
    case "DUPLICATE_PERIOD":
      return "Дубликат периода";
    case "BAD_HEADER":
      return "Неверный заголовок файла";
    case "EMPTY_IMPORT":
      return "Пустой файл";
    default:
      return "Ошибка в строке";
  }
}

export function FinancePage() {
  const { user } = useAuth();
  const fileRef = useRef<HTMLInputElement>(null);
  const canWrite = user?.role === "EXPERT_ANALYST" || user?.role === "ADMIN";
  const [imports, setImports] = useState<ImportSession[]>([]);
  const [snapshots, setSnapshots] = useState<Snapshot[]>([]);
  const [projects, setProjects] = useState<ProjectRef[]>([]);
  const [selected, setSelected] = useState<ImportSession | null>(null);
  const [rate, setRate] = useState("0.10");
  const [label, setLabel] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const projectName = useMemo(() => {
    const map = new Map<string, string>();
    for (const project of projects) {
      map.set(project.id, `${project.code} · ${project.title}`);
    }
    return map;
  }, [projects]);

  const load = useCallback(async () => {
    const [imp, snap, catalog] = await Promise.all([
      api<ImportSession[]>("/api/v1/finance/imports"),
      api<Snapshot[]>("/api/v1/finance/snapshots"),
      graphql<{ projects: ProjectRef[] }>(`{ projects { id code title } }`).catch(() => ({
        projects: [] as ProjectRef[],
      })),
    ]);
    setImports(imp);
    setSnapshots(snap);
    setProjects(catalog.projects);
  }, []);

  useEffect(() => {
    load().catch((err) => setError(humanError(err, "Не удалось загрузить финансы")));
  }, [load]);

  async function onUpload(file: File | null) {
    if (!file || !canWrite) return;
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const form = new FormData();
      form.append("file", file);
      const created = await api<ImportSession>("/api/v1/finance/imports", {
        method: "POST",
        body: form,
      });
      setSelected(created);
      if ((created.errorCount ?? 0) > 0) {
        setMessage(`Файл принят с замечаниями: ${created.errorCount} ошибок в ${created.rowCount ?? 0} строках.`);
      } else {
        setMessage(`Файл проверен. Найдено ${created.rowCount ?? 0} денежных потоков. Можно публиковать снимок.`);
      }
      await load();
    } catch (err) {
      setError(humanError(err, "Не удалось загрузить файл"));
    } finally {
      setBusy(false);
      if (fileRef.current) fileRef.current.value = "";
    }
  }

  async function onPublish() {
    if (!selected || !canWrite) return;
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const snap = await api<Snapshot>(`/api/v1/finance/imports/${selected.id}/publish`, {
        method: "POST",
        body: JSON.stringify({ discountRate: rate, label: label || null }),
      });
      setMessage(`Финансовый снимок сохранён. Чистая приведённая стоимость: ${money(snap.npv)}.`);
      await load();
      const refreshed = await api<ImportSession>(`/api/v1/finance/imports/${selected.id}`);
      setSelected(refreshed);
    } catch (err) {
      setError(humanError(err, "Не удалось опубликовать снимок"));
    } finally {
      setBusy(false);
    }
  }

  const selectedIndex = selected ? imports.findIndex((item) => item.id === selected.id) + 1 : 0;

  return (
    <motion.div className="grid gap-5 xl:grid-cols-[1.1fr_0.9fr]" variants={staggerContainer} initial="hidden" animate="show">
      <motion.section variants={fadeUp} className="min-w-0">
        <div className="mb-7 flex flex-wrap items-end justify-between gap-4 border-b border-hairline pb-6">
          <div className="max-w-2xl">
            <p className="meta mb-3">Денежные потоки</p>
            <h1 className="font-display text-4xl text-paper sm:text-5xl">Финансы</h1>
            <p className="mt-2 text-[15px] leading-relaxed text-mute">
              CSV: <span className="text-paper">project_code, period_index, amount</span> — код
              инициативы из реестра (например PRJ-PORTAL), период с 0 и сумма. После проверки
              считается чистая приведённая стоимость и сохраняется снимок.
            </p>
          </div>
          {canWrite && (
            <>
              <input
                ref={fileRef}
                type="file"
                accept=".csv,text/csv"
                className="hidden"
                onChange={(e) => onUpload(e.target.files?.[0] ?? null)}
              />
              <Button disabled={busy} onClick={() => fileRef.current?.click()}>
                <Upload size={14} />
                Загрузить файл
              </Button>
            </>
          )}
        </div>

        {(error || message) && (
          <p className={`mb-4 text-[14px] ${error ? "text-reject" : "text-signal"}`}>
            {error ?? message}
          </p>
        )}

        <div className="overflow-hidden rounded-lg border border-hairline bg-panel">
          <table className="w-full text-left text-[13px]">
            <thead className="border-b border-hairline text-mute">
              <tr>
                <th className="px-4 py-3 font-medium">Загрузка</th>
                <th className="px-4 py-3 font-medium">Статус</th>
                <th className="px-4 py-3 font-medium">Потоки</th>
                <th className="px-4 py-3 font-medium">Ошибки</th>
              </tr>
            </thead>
            <tbody>
              {imports.map((item, index) => (
                <tr
                  key={item.id}
                  className={`cursor-pointer border-b border-hairline last:border-0 hover:bg-panel-2/60 ${
                    selected?.id === item.id ? "bg-panel-2" : ""
                  }`}
                  onClick={() => setSelected(item)}
                >
                  <td className="px-4 py-3 text-paper">{importTitle(item, index + 1)}</td>
                  <td className="px-4 py-3 text-dim">{IMPORT_STATUS_LABEL[item.status] ?? item.status}</td>
                  <td className="px-4 py-3 text-dim">{item.rowCount ?? "—"}</td>
                  <td className="px-4 py-3 text-dim">{item.errorCount ?? "—"}</td>
                </tr>
              ))}
              {imports.length === 0 && (
                <tr>
                  <td colSpan={4} className="px-4 py-8 text-center text-mute">
                    Загрузок пока нет
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>

        <div className="mt-5 overflow-hidden rounded-lg border border-hairline bg-panel">
          <div className="border-b border-hairline px-4 py-3 text-[13px] font-medium text-mute">
            Сохранённые финансовые снимки
          </div>
          <ul className="divide-y divide-hairline">
            {snapshots.map((snap, index) => (
              <li key={snap.id} className="flex flex-wrap items-center justify-between gap-3 px-4 py-3">
                <div>
                  <p className="text-[14px] text-paper">{snapshotTitle(snap, snapshots.length - index)}</p>
                  <p className="text-[12px] text-mute">
                    Ставка {formatDiscountRate(snap.discountRate)} ·{" "}
                    {new Date(snap.publishedAt).toLocaleString("ru-RU")}
                  </p>
                </div>
                <p className="text-[14px] font-medium text-accent">{money(snap.npv)}</p>
              </li>
            ))}
            {snapshots.length === 0 && (
              <li className="px-4 py-8 text-center text-[13px] text-mute">Снимков пока нет</li>
            )}
          </ul>
        </div>
      </motion.section>

      <motion.aside variants={fadeUp} className="rounded-xl border border-hairline bg-panel p-5 sm:p-6">
        <p className="meta mb-3">Проверка загрузки</p>
        {!selected ? (
          <p className="text-[14px] text-mute">Выберите загрузку слева или загрузите новый файл.</p>
        ) : (
          <div className="space-y-4">
            <div>
              <h2 className="font-display text-2xl text-paper">
                {IMPORT_STATUS_LABEL[selected.status] ?? selected.status}
              </h2>
              <p className="mt-1 text-[13px] text-mute">{importTitle(selected, selectedIndex)}</p>
            </div>

            {selected.errors.length > 0 && (
              <ul className="space-y-2 rounded-md border border-reject/25 bg-reject/5 p-3 text-[13px]">
                {selected.errors.map((err) => (
                  <li key={`${err.code}-${err.rowNo}-${err.message}`}>
                    <span className="font-medium text-reject">{errorLabel(err.code)}</span>
                    {err.rowNo != null ? ` · строка ${err.rowNo}` : ""}
                    {err.columnName ? ` · поле «${err.columnName}»` : ""}
                    <div className="text-dim">{err.message}</div>
                  </li>
                ))}
              </ul>
            )}

            {canWrite && selected.status === "READY_FOR_REVIEW" && (
              <div className="grid gap-3 border-t border-hairline pt-4">
                <Field label="Ставка дисконта (например 0.10 = 10%)" htmlFor="rate">
                  <Input id="rate" value={rate} onChange={(e) => setRate(e.target.value)} />
                </Field>
                <Field label="Название снимка" htmlFor="label">
                  <Input
                    id="label"
                    value={label}
                    onChange={(e) => setLabel(e.target.value)}
                    placeholder="Бюджет 2026"
                  />
                </Field>
                <Button disabled={busy} onClick={onPublish}>
                  <CheckCircle2 size={14} />
                  Сохранить финансовый снимок
                </Button>
              </div>
            )}

            {selected.status === "PUBLISHED" && (
              <p className="text-[14px] text-signal">
                Снимок уже сохранён. Повторное сохранение не создаст копию.
              </p>
            )}

            {snapshots[0] && selected.publishedSnapshotId === snapshots[0].id && (
              <div className="rounded-md border border-hairline bg-panel-2 p-3 text-[13px] text-dim">
                <p className="font-medium text-paper">По проектам в последнем снимке</p>
                <ul className="mt-2 space-y-1">
                  {snapshots[0].projects.map((project) => (
                    <li key={project.projectId} className="flex justify-between gap-3">
                      <span>{projectName.get(project.projectId) ?? "Инициатива"}</span>
                      <span className="text-paper">{money(project.npv)}</span>
                    </li>
                  ))}
                </ul>
              </div>
            )}
          </div>
        )}
      </motion.aside>
    </motion.div>
  );
}
