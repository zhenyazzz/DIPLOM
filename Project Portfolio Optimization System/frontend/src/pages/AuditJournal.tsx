import { useCallback, useEffect, useState } from "react";
import { Button } from "../components/ui/Button";
import { Field, Input } from "../components/ui/Input";
import { listAudit, type AuditEntry, type AuditOutcome } from "../lib/api";
import { humanError } from "../lib/errors";
import { cn } from "../lib/cn";

type Filters = {
  actor: string;
  entityType: string;
  entityId: string;
  from: string;
  to: string;
};

const EMPTY_FILTERS: Filters = {
  actor: "",
  entityType: "",
  entityId: "",
  from: "",
  to: "",
};

const UUID_PATTERN = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;

const ACTION_LABELS: Record<string, string> = {
  PROJECT_SUBMITTED: "Отправка",
  PROJECT_REVIEW_STARTED: "Начало экспертизы",
  PROJECT_EVALUATED: "Оценка завершена",
  PROJECT_APPROVED: "Утверждение",
  PROJECT_RETURNED: "Возврат на доработку",
  PROJECT_REJECTED: "Отклонение",
  PROJECT_ARCHIVED: "Архивация",
  PROJECT_UNARCHIVED: "Возврат из архива",
};

export function AuditJournal() {
  const [filters, setFilters] = useState<Filters>(EMPTY_FILTERS);
  const [entries, setEntries] = useState<AuditEntry[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const load = useCallback(async (next: Filters) => {
    const problem = validate(next);
    if (problem) {
      setError(problem);
      return;
    }
    setBusy(true);
    setError(null);
    try {
      setEntries(await listAudit(toQuery(next)));
    } catch (err) {
      setError(humanError(err, "Не удалось загрузить журнал аудита"));
    } finally {
      setBusy(false);
    }
  }, []);

  useEffect(() => {
    load(EMPTY_FILTERS).catch((err) => setError(humanError(err, "Не удалось загрузить журнал аудита")));
  }, [load]);

  return (
    <div className="flex min-h-0 flex-1 flex-col gap-4">
      <form
        className="grid gap-3 rounded-lg border border-hairline bg-panel p-4 md:grid-cols-2 xl:grid-cols-6"
        onSubmit={(event) => {
          event.preventDefault();
          load(filters).catch((err) => setError(humanError(err, "Не удалось загрузить журнал аудита")));
        }}
      >
        <Field label="Актор" htmlFor="audit-actor">
          <Input
            id="audit-actor"
            value={filters.actor}
            placeholder="UUID"
            onChange={(event) => setFilters((current) => ({ ...current, actor: event.target.value }))}
          />
        </Field>
        <Field label="Тип сущности" htmlFor="audit-entity-type">
          <Input
            id="audit-entity-type"
            value={filters.entityType}
            placeholder="PROJECT"
            onChange={(event) =>
              setFilters((current) => ({ ...current, entityType: event.target.value }))
            }
          />
        </Field>
        <Field label="ID сущности" htmlFor="audit-entity-id">
          <Input
            id="audit-entity-id"
            value={filters.entityId}
            placeholder="UUID"
            onChange={(event) =>
              setFilters((current) => ({ ...current, entityId: event.target.value }))
            }
          />
        </Field>
        <Field label="С" htmlFor="audit-from">
          <Input
            id="audit-from"
            type="datetime-local"
            value={filters.from}
            onChange={(event) => setFilters((current) => ({ ...current, from: event.target.value }))}
          />
        </Field>
        <Field label="По" htmlFor="audit-to">
          <Input
            id="audit-to"
            type="datetime-local"
            value={filters.to}
            onChange={(event) => setFilters((current) => ({ ...current, to: event.target.value }))}
          />
        </Field>
        <div className="flex items-end gap-2">
          <Button type="submit" disabled={busy}>
            Показать
          </Button>
          <Button
            variant="ghost"
            disabled={busy}
            onClick={() => {
              setFilters(EMPTY_FILTERS);
              load(EMPTY_FILTERS).catch((err) =>
                setError(humanError(err, "Не удалось загрузить журнал аудита")),
              );
            }}
          >
            Сбросить
          </Button>
        </div>
      </form>

      {error && <p className="text-[14px] text-reject">{error}</p>}

      <div className="overflow-x-auto rounded-lg border border-hairline bg-panel">
        <table className="w-full min-w-[720px] text-left text-[13px]">
          <thead className="border-b border-hairline text-mute">
            <tr>
              <th className="px-4 py-3 font-medium">Время</th>
              <th className="px-4 py-3 font-medium">Действие</th>
              <th className="px-4 py-3 font-medium">Сущность</th>
              <th className="px-4 py-3 font-medium">Актор</th>
              <th className="px-4 py-3 font-medium">Исход</th>
              <th className="px-4 py-3 font-medium">Контекст</th>
            </tr>
          </thead>
          <tbody>
            {entries.map((entry) => (
              <tr key={entry.id} className="border-b border-hairline align-top last:border-0">
                <td className="whitespace-nowrap px-4 py-3 text-paper">{formatWhen(entry.occurredAt)}</td>
                <td className="px-4 py-3 text-paper">{actionLabel(entry.action)}</td>
                <td className="px-4 py-3">
                  <p className="text-paper">{entityLabel(entry.entityType)}</p>
                  <p className="font-mono text-[11px] text-mute">{entry.entityId ?? "—"}</p>
                </td>
                <td className="px-4 py-3 font-mono text-[11px] text-dim">{entry.actorId ?? "система"}</td>
                <td className="px-4 py-3">
                  <span
                    className={cn(
                      "rounded-full px-2 py-0.5 text-[11px]",
                      outcomeClass(entry.outcome),
                    )}
                  >
                    {outcomeLabel(entry.outcome)}
                  </span>
                </td>
                <td className="max-w-[18rem] px-4 py-3">
                  <p className="truncate font-mono text-[11px] text-dim" title={payloadText(entry)}>
                    {payloadText(entry)}
                  </p>
                </td>
              </tr>
            ))}
            {!busy && entries.length === 0 && (
              <tr>
                <td colSpan={6} className="px-4 py-8 text-mute">
                  Записей нет
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>
    </div>
  );
}

function validate(filters: Filters): string | null {
  if (filters.actor.trim() && !UUID_PATTERN.test(filters.actor.trim())) {
    return "Актор должен быть UUID";
  }
  if (filters.entityId.trim() && !UUID_PATTERN.test(filters.entityId.trim())) {
    return "ID сущности должен быть UUID";
  }
  const from = instantOf(filters.from);
  const to = instantOf(filters.to);
  if (filters.from.trim() && !from) return "Некорректное начало интервала";
  if (filters.to.trim() && !to) return "Некорректный конец интервала";
  if (from && to && from > to) return "Начало интервала позже конца";
  return null;
}

function toQuery(filters: Filters) {
  return {
    actor: filters.actor.trim() || undefined,
    entityType: filters.entityType.trim() || undefined,
    entityId: filters.entityId.trim() || undefined,
    from: instantOf(filters.from),
    to: instantOf(filters.to),
  };
}

function instantOf(value: string): string | undefined {
  const trimmed = value.trim();
  if (!trimmed) return undefined;
  const date = new Date(trimmed);
  if (Number.isNaN(date.getTime())) return undefined;
  return date.toISOString();
}

function formatWhen(iso: string): string {
  const date = new Date(iso);
  if (Number.isNaN(date.getTime())) return iso;
  return date.toLocaleString("ru-RU", { dateStyle: "short", timeStyle: "medium" });
}

function actionLabel(action: string): string {
  return ACTION_LABELS[action] ?? action;
}

function entityLabel(entityType: string): string {
  if (entityType === "PROJECT") return "Проект";
  return entityType;
}

function outcomeLabel(outcome: AuditOutcome): string {
  if (outcome === "SUCCESS") return "Успех";
  if (outcome === "DENIED") return "Отказ";
  return "Ошибка";
}

function outcomeClass(outcome: AuditOutcome): string {
  if (outcome === "SUCCESS") return "bg-signal/15 text-signal";
  return "bg-reject/15 text-reject";
}

function payloadText(entry: AuditEntry): string {
  const payload = entry.payload ?? {};
  if (Object.keys(payload).length === 0) return "—";
  return JSON.stringify(payload);
}
