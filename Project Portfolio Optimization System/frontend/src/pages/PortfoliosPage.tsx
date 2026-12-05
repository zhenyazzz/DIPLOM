import { useCallback, useEffect, useMemo, useState } from "react";
import { Check, Plus, Trash2 } from "lucide-react";
import { motion } from "motion/react";
import { useAuth } from "../auth/AuthContext";
import { Button } from "../components/ui/Button";
import { Field, Input } from "../components/ui/Input";
import {
  approvePortfolio,
  deletePortfolio,
  listPortfolios,
  upsertPortfolio,
  type PortfolioItem,
  type PortfolioSummary,
} from "../data/portfoliosStore";
import { formatMoney, formatScore } from "../data/portfolio";
import { graphql } from "../lib/api";
import { PROJECT_STATUS_LABEL } from "../lib/status";
import { fadeUp, staggerContainer } from "../lib/motion";
import { cn } from "../lib/cn";

type Candidate = {
  projectId: string;
  code: string;
  title: string;
  department: string;
  status: string;
  budget: number;
  score?: number;
};

const CANDIDATES_QUERY = `
  query PortfolioCandidates {
    projects(filter: { statuses: [APPROVED_FOR_PORTFOLIO] }) {
      id code title status requestedBudget
      department { code name }
    }
  }
`;

function mergeCandidates(...groups: Candidate[][]): Candidate[] {
  const seen = new Set<string>();
  const merged: Candidate[] = [];
  for (const group of groups) {
    for (const candidate of group) {
      if (seen.has(candidate.projectId)) continue;
      seen.add(candidate.projectId);
      merged.push(candidate);
    }
  }
  return merged.sort((a, b) => a.code.localeCompare(b.code, "ru"));
}

function statusLabel(status: PortfolioSummary["status"]) {
  return status === "APPROVED" ? "Утверждён" : "Черновик";
}

export function PortfoliosPage() {
  const { user } = useAuth();
  const canEdit = user?.role === "DECISION_MAKER" || user?.role === "ADMIN";

  const [portfolios, setPortfolios] = useState<PortfolioSummary[]>([]);
  const [candidates, setCandidates] = useState<Candidate[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [editing, setEditing] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);

  const [name, setName] = useState("");
  const [description, setDescription] = useState("");
  const [budgetCap, setBudgetCap] = useState("28000000");
  const [picked, setPicked] = useState<Record<string, boolean>>({});

  const refresh = useCallback(() => {
    const list = listPortfolios();
    setPortfolios(list);
    if (selectedId && !list.some((p) => p.id === selectedId)) {
      setSelectedId(list[0]?.id ?? null);
    }
  }, [selectedId]);

  useEffect(() => {
    refresh();
  }, [refresh]);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const data = await graphql<{
          projects: {
            id: string;
            code: string;
            title: string;
            status: string;
            requestedBudget: string;
            department: { code: string; name: string };
          }[];
        }>(CANDIDATES_QUERY);
        if (cancelled) return;
        const approved = data.projects.map((p) => ({
          projectId: p.id,
          code: p.code,
          title: p.title,
          status: p.status,
          department: p.department.name,
          budget: Number(p.requestedBudget) || 0,
        }));
        setCandidates(mergeCandidates(approved));
        return;
      } catch {
        if (!cancelled) setError("Не удалось загрузить утверждённые инициативы");
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  const selected = useMemo(
    () => portfolios.find((p) => p.id === selectedId) ?? null,
    [portfolios, selectedId],
  );

  const visibleCandidates = useMemo(() => {
    if (!editing || !selected) return candidates;
    const already = selected.items.map((item) => ({
      projectId: item.projectId,
      code: item.code,
      title: item.title,
      department: item.department,
      status: "APPROVED_FOR_PORTFOLIO",
      budget: item.budget,
      score: item.score,
    }));
    return mergeCandidates(candidates, already);
  }, [candidates, editing, selected]);

  const draftItems = useMemo(() => {
    return visibleCandidates.filter((c) => picked[c.projectId]);
  }, [visibleCandidates, picked]);

  const draftBudget = draftItems.reduce((s, i) => s + i.budget, 0);
  const draftCap = Number(budgetCap) || 0;
  const overBudget = draftCap > 0 && draftBudget > draftCap;

  function startCreate() {
    setEditing(true);
    setSelectedId(null);
    setName(`Портфель ${new Date().toLocaleDateString("ru-RU")}`);
    setDescription("");
    setBudgetCap("28000000");
    setPicked({});
    setError(null);
    setMessage(null);
  }

  function startEdit(p: PortfolioSummary) {
    setEditing(true);
    setSelectedId(p.id);
    setName(p.name);
    setDescription(p.description);
    setBudgetCap(String(p.budgetCap));
    const map: Record<string, boolean> = {};
    for (const item of p.items) map[item.projectId] = true;
    setPicked(map);
    setError(null);
    setMessage(null);
  }

  function cancelEdit() {
    setEditing(false);
    setError(null);
  }

  function toggle(id: string) {
    setPicked((prev) => ({ ...prev, [id]: !prev[id] }));
  }

  function save() {
    if (!canEdit) {
      setError("Недостаточно прав для изменения портфелей");
      return;
    }
    if (!name.trim()) {
      setError("Укажите название портфеля");
      return;
    }
    if (draftItems.length === 0) {
      setError("Выберите хотя бы один проект");
      return;
    }
    const items: PortfolioItem[] = draftItems.map((c) => ({
      projectId: c.projectId,
      code: c.code,
      title: c.title,
      department: c.department,
      budget: c.budget,
      score: c.score,
    }));
    const saved = upsertPortfolio({
      id: selectedId ?? undefined,
      name,
      description,
      budgetCap: draftCap,
      items,
      source: "manual",
      status: selected?.status === "APPROVED" ? "APPROVED" : "DRAFT",
    });
    setEditing(false);
    setSelectedId(saved.id);
    setMessage(`Сохранено: ${saved.projectCount} проектов · ${formatMoney(saved.budgetUsed)}`);
    refresh();
  }

  function onApprove() {
    if (!canEdit) {
      setError("Недостаточно прав для утверждения");
      return;
    }
    if (!selected) return;
    const next = approvePortfolio(selected.id);
    if (next) {
      setMessage(`Портфель «${next.name}» утверждён`);
      refresh();
    }
  }

  function onDelete() {
    if (!canEdit || !selected) return;
    deletePortfolio(selected.id);
    setSelectedId(null);
    setEditing(false);
    setMessage("Портфель удалён");
    refresh();
  }

  return (
    <motion.div
      className="flex min-h-[calc(100svh-5.5rem)] flex-col gap-4"
      variants={staggerContainer}
      initial="hidden"
      animate="show"
    >
      <motion.div
        variants={fadeUp}
        className="flex flex-wrap items-end justify-between gap-4 border-b border-hairline pb-4"
      >
        <div>
          <p className="meta mb-2">Портфели · локальное проектирование</p>
          <h1 className="font-display text-3xl text-paper sm:text-4xl">Портфели</h1>
          <p className="mt-2 max-w-xl text-[15px] text-mute">
            Создавайте состав портфеля вручную, смотрите бюджет и список проектов.
          </p>
        </div>
        <Button disabled={!canEdit} onClick={startCreate} data-cursor-label="Новый">
          <Plus size={14} />
          Новый портфель
        </Button>
      </motion.div>

      {(error || message) && (
        <p className={cn("text-[13px]", error ? "text-reject" : "text-signal")}>
          {error ?? message}
        </p>
      )}

      <div className="grid min-h-0 flex-1 gap-4 lg:grid-cols-[minmax(0,22rem)_1fr]">
        <section className="overflow-hidden rounded-xl border border-hairline bg-panel">
          <header className="border-b border-hairline px-4 py-3">
            <h2 className="text-[14px] font-medium text-paper">Список</h2>
            <p className="mt-1 font-mono text-[10px] text-mute">{portfolios.length} шт.</p>
          </header>
          <ul className="max-h-[70svh] overflow-y-auto">
            {portfolios.length === 0 && (
              <li className="px-4 py-8 text-sm text-mute">Пока нет портфелей — создайте первый.</li>
            )}
            {portfolios.map((p) => (
              <li key={p.id}>
                <button
                  type="button"
                  onClick={() => {
                    setEditing(false);
                    setSelectedId(p.id);
                    setError(null);
                  }}
                  className={cn(
                    "flex w-full flex-col gap-1 border-b border-hairline px-4 py-3 text-left transition-colors hover:bg-panel-2",
                    selectedId === p.id && !editing && "bg-panel-2",
                  )}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="truncate text-[14px] text-paper">{p.name}</span>
                    <span
                      className={cn(
                        "shrink-0 rounded-full px-2 py-0.5 text-[10px]",
                        p.status === "APPROVED"
                          ? "bg-signal/15 text-signal"
                          : "bg-panel-2 text-mute",
                      )}
                    >
                      {statusLabel(p.status)}
                    </span>
                  </div>
                  <p className="font-mono text-[11px] text-mute">
                    {p.projectCount} пр. · {formatMoney(p.budgetUsed)} / {formatMoney(p.budgetCap)}
                  </p>
                </button>
              </li>
            ))}
          </ul>
        </section>

        <section className="min-h-0 overflow-hidden rounded-xl border border-hairline bg-panel">
          {editing ? (
            <div className="flex h-full flex-col">
              <header className="flex flex-wrap items-center justify-between gap-2 border-b border-hairline px-4 py-3">
                <h2 className="text-[14px] font-medium text-paper">
                  {selectedId ? "Редактирование" : "Новый портфель"}
                </h2>
                <div className="flex gap-2">
                  <Button variant="ghost" onClick={cancelEdit}>
                    Отмена
                  </Button>
                  <Button disabled={!canEdit || overBudget} onClick={save}>
                    Сохранить
                  </Button>
                </div>
              </header>
              <div className="grid gap-4 overflow-y-auto p-4 lg:grid-cols-2">
                <div className="space-y-3">
                  <Field label="Название" htmlFor="pf-name">
                    <Input
                      id="pf-name"
                      value={name}
                      onChange={(e) => setName(e.target.value)}
                    />
                  </Field>
                  <Field label="Описание" htmlFor="pf-desc">
                    <Input
                      id="pf-desc"
                      value={description}
                      onChange={(e) => setDescription(e.target.value)}
                      placeholder="Опционально"
                    />
                  </Field>
                  <Field label="Бюджетный лимит" htmlFor="pf-budget">
                    <Input
                      id="pf-budget"
                      type="number"
                      value={budgetCap}
                      onChange={(e) => setBudgetCap(e.target.value)}
                    />
                  </Field>
                  <div className="rounded-md border border-hairline bg-panel-2 px-3 py-2 text-[13px]">
                    <p className="text-mute">Состав</p>
                    <p className={cn("mt-1 num text-paper", overBudget && "text-reject")}>
                      {draftItems.length} проектов · {formatMoney(draftBudget)}
                      {draftCap > 0 ? ` / ${formatMoney(draftCap)}` : ""}
                    </p>
                    {overBudget && (
                      <p className="mt-1 text-[12px] text-reject">Превышен бюджетный лимит</p>
                    )}
                  </div>
                </div>
                <div>
                  <p className="meta mb-2">Кандидаты</p>
                  <ul className="max-h-[52svh] space-y-1 overflow-y-auto">
                    {visibleCandidates.map((c) => {
                      const on = !!picked[c.projectId];
                      return (
                        <li key={c.projectId}>
                          <button
                            type="button"
                            onClick={() => toggle(c.projectId)}
                            className={cn(
                              "flex w-full items-start justify-between gap-3 rounded-md border px-3 py-2 text-left transition-colors",
                              on
                                ? "border-accent/40 bg-accent-soft"
                                : "border-hairline hover:border-hairline-strong",
                            )}
                          >
                            <div className="min-w-0">
                              <p className="truncate text-[13px] text-paper">{c.title}</p>
                              <p className="mt-0.5 font-mono text-[10px] text-mute">
                                {c.code} · {c.department}
                                {c.status ? ` · ${PROJECT_STATUS_LABEL[c.status] ?? c.status}` : ""}
                              </p>
                            </div>
                            <div className="shrink-0 text-right">
                              <p className="num text-[12px] text-paper">{formatMoney(c.budget)}</p>
                              {c.score != null && (
                                <p className="font-mono text-[10px] text-mute">
                                  Балл {formatScore(c.score)}
                                </p>
                              )}
                            </div>
                          </button>
                        </li>
                      );
                    })}
                  </ul>
                </div>
              </div>
            </div>
          ) : selected ? (
            <div className="flex h-full flex-col">
              <header className="flex flex-wrap items-start justify-between gap-3 border-b border-hairline px-4 py-3">
                <div>
                  <div className="flex flex-wrap items-center gap-2">
                    <h2 className="font-display text-2xl text-paper">{selected.name}</h2>
                    <span
                      className={cn(
                        "rounded-full px-2.5 py-0.5 text-[11px]",
                        selected.status === "APPROVED"
                          ? "bg-signal/15 text-signal"
                          : "bg-panel-2 text-mute",
                      )}
                    >
                      {statusLabel(selected.status)}
                    </span>
                  </div>
                  {selected.description && (
                    <p className="mt-1 text-[13px] text-mute">{selected.description}</p>
                  )}
                  <p className="mt-2 font-mono text-[11px] text-mute">
                    Обновлён {new Date(selected.updatedAt).toLocaleString("ru-RU")} · источник{" "}
                    {selected.source === "optimization" ? "оптимизация" : "вручную"}
                  </p>
                </div>
                <div className="flex flex-wrap gap-2">
                  <Button variant="ghost" disabled={!canEdit} onClick={() => startEdit(selected)}>
                    Изменить
                  </Button>
                  {selected.status !== "APPROVED" && (
                    <Button variant="line" disabled={!canEdit} onClick={onApprove}>
                      <Check size={14} />
                      Утвердить
                    </Button>
                  )}
                  <Button variant="danger" disabled={!canEdit} onClick={onDelete}>
                    <Trash2 size={14} />
                    Удалить
                  </Button>
                </div>
              </header>
              <div className="grid grid-cols-2 gap-px border-b border-hairline bg-hairline sm:grid-cols-4">
                {[
                  { label: "Лимит", value: formatMoney(selected.budgetCap) },
                  {
                    label: "Использовано",
                    value: `${formatMoney(selected.budgetUsed)} (${Math.round(selected.utilization * 100)}%)`,
                  },
                  { label: "Проектов", value: String(selected.projectCount) },
                  {
                    label: "Сумма баллов",
                    value: selected.scoreSum > 0 ? formatScore(selected.scoreSum) : "—",
                  },
                ].map((m) => (
                  <div key={m.label} className="bg-panel px-4 py-3">
                    <p className="meta">{m.label}</p>
                    <p className="num mt-1 text-sm text-paper">{m.value}</p>
                  </div>
                ))}
              </div>
              <ul className="flex-1 overflow-y-auto">
                {selected.items.map((item) => (
                  <li
                    key={item.projectId}
                    className="flex items-center justify-between gap-3 border-b border-hairline px-4 py-3"
                  >
                    <div className="min-w-0">
                      <p className="truncate text-[14px] text-paper">{item.title}</p>
                      <p className="mt-0.5 font-mono text-[11px] text-mute">
                        {item.code} · {item.department}
                      </p>
                    </div>
                    <div className="shrink-0 text-right">
                      <p className="num text-[13px] text-paper">{formatMoney(item.budget)}</p>
                      {item.score != null && (
                        <p className="font-mono text-[10px] text-mute">
                          Балл {formatScore(item.score)}
                        </p>
                      )}
                    </div>
                  </li>
                ))}
              </ul>
            </div>
          ) : (
            <div className="flex h-full items-center justify-center px-6 py-16 text-sm text-mute">
              Выберите портфель слева или создайте новый.
            </div>
          )}
        </section>
      </div>
    </motion.div>
  );
}
