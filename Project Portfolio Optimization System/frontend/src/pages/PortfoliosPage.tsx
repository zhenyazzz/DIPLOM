import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import { Check, Plus } from "lucide-react";
import { motion } from "motion/react";
import { useAuth } from "../auth/AuthContext";
import { Button } from "../components/ui/Button";
import { Field, Input } from "../components/ui/Input";
import { formatMoney, formatScore } from "../data/portfolio";
import { graphql } from "../lib/api";
import { humanError } from "../lib/errors";
import { fadeUp, staggerContainer } from "../lib/motion";
import { cn } from "../lib/cn";
import { activeScoringModel, asNum, listScores, listScoringModels } from "../lib/scoring";
import {
  OPEN_BUDGET_PERIOD_ID,
  addScenarioItem,
  createScenario,
  decideRun,
  getScenario,
  listRuns,
  listScenarios,
  removeScenarioItem,
  updateConstraints,
  updateScenarioItem,
  type Scenario,
  type SelectionFlag,
} from "../lib/portfolioApi";
import { PROJECT_STATUS_LABEL } from "../lib/status";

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
    projects(filter: { statuses: [APPROVED_FOR_PORTFOLIO, EVALUATED, SUBMITTED, UNDER_REVIEW] }) {
      id code title status requestedBudget
      department { code name }
    }
  }
`;

const STATUS_LABEL: Record<string, string> = {
  DRAFT: "Черновик",
  READY_FOR_OPTIMIZATION: "Готов к расчёту",
  OPTIMIZING: "Считается",
  OPTIMIZED: "Рассчитан",
  IN_REVIEW: "На согласовании",
  APPROVED: "Утверждён",
  REJECTED: "Отклонён",
  ARCHIVED: "Архив",
};

function moneyOf(value: number | string | null | undefined) {
  return asNum(value);
}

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

export function PortfoliosPage() {
  const { user } = useAuth();
  const canEdit = user?.role === "EXPERT_ANALYST" || user?.role === "ADMIN";
  const canApprove = user?.role === "DECISION_MAKER" || user?.role === "ADMIN";

  const PAGE_SIZE = 8;
  const [portfolios, setPortfolios] = useState<Scenario[]>([]);
  const [totalCount, setTotalCount] = useState(0);
  const [candidates, setCandidates] = useState<Candidate[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [selected, setSelected] = useState<Scenario | null>(null);
  const [editing, setEditing] = useState(false);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [comment, setComment] = useState("Утверждаю состав портфеля");
  const [query, setQuery] = useState("");
  const [q, setQ] = useState("");
  const [page, setPage] = useState(0);
  const creating = useRef(false);

  const [name, setName] = useState("");
  const [budgetCap, setBudgetCap] = useState("28000000");
  const [maxProjects, setMaxProjects] = useState("");
  const [picked, setPicked] = useState<Record<string, SelectionFlag | undefined>>({});

  const pageCount = Math.max(1, Math.ceil(totalCount / PAGE_SIZE));

  const refreshList = useCallback(async () => {
    const list = await listScenarios({ q: q || undefined, page, size: PAGE_SIZE });
    setPortfolios(list.items);
    setTotalCount(list.totalCount);
    return list.items;
  }, [page, q]);

  const loadSelected = useCallback(async (id: string) => {
    const scenario = await getScenario(id);
    setSelected(scenario);
    return scenario;
  }, []);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      const next = query.trim();
      setQ((current) => {
        if (current !== next) setPage(0);
        return next;
      });
    }, 300);
    return () => window.clearTimeout(timer);
  }, [query]);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const list = await refreshList();
        if (cancelled || creating.current) return;
        setSelectedId((current) => {
          if (current && list.some((item) => item.id === current)) return current;
          return list[0]?.id ?? null;
        });
      } catch (err) {
        if (!cancelled) setError(humanError(err, "Не удалось загрузить сценарии"));
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [refreshList]);

  useEffect(() => {
    if (!selectedId || editing) return;
    let cancelled = false;
    loadSelected(selectedId).catch((err) => {
      if (!cancelled) setError(humanError(err, "Не удалось открыть сценарий"));
    });
    return () => {
      cancelled = true;
    };
  }, [editing, loadSelected, selectedId]);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const [data, scores] = await Promise.all([
          graphql<{
            projects: {
              id: string;
              code: string;
              title: string;
              status: string;
              requestedBudget: string;
              department: { code: string; name: string };
            }[];
          }>(CANDIDATES_QUERY),
          listScores(true),
        ]);
        if (cancelled) return;
        const scoreByProject = new Map(scores.map((row) => [row.projectId, asNum(row.totalScore)]));
        setCandidates(
          mergeCandidates(
            data.projects.map((project) => ({
              projectId: project.id,
              code: project.code,
              title: project.title,
              status: project.status,
              department: project.department.name,
              budget: Number(project.requestedBudget) || 0,
              score: scoreByProject.get(project.id),
            })),
          ),
        );
      } catch {
        if (!cancelled) setError("Не удалось загрузить кандидатов");
      }
    })();
    return () => {
      cancelled = true;
    };
  }, []);

  const visibleCandidates = useMemo(() => {
    if (!editing || !selected) return candidates;
    const already = selected.items.map((item) => ({
      projectId: item.projectId,
      code: item.projectCode ?? item.projectId,
      title: item.projectTitle ?? item.projectId,
      department: "",
      status: "APPROVED_FOR_PORTFOLIO",
      budget: moneyOf(item.requestedBudget),
    }));
    return mergeCandidates(candidates, already);
  }, [candidates, editing, selected]);

  const draftItems = useMemo(
    () => visibleCandidates.filter((candidate) => picked[candidate.projectId]),
    [picked, visibleCandidates],
  );
  const draftBudget = draftItems
    .filter((item) => picked[item.projectId] !== "FORBIDDEN")
    .reduce((sum, item) => sum + item.budget, 0);
  const draftCap = Number(budgetCap) || 0;
  const overBudget = draftCap > 0 && draftBudget > draftCap;

  const included = (selected?.items ?? []).filter((item) => item.selectionFlag !== "FORBIDDEN");
  const budgetUsed = included.reduce((sum, item) => sum + moneyOf(item.requestedBudget), 0);
  const cap = moneyOf(selected?.totalBudget);
  const scoreSum = included.reduce((sum, item) => {
    const candidate = candidates.find((row) => row.projectId === item.projectId);
    return sum + (candidate?.score ?? 0);
  }, 0);

  function startCreate() {
    creating.current = true;
    setEditing(true);
    setSelectedId(null);
    setSelected(null);
    setName(`Портфель ${new Date().toLocaleDateString("ru-RU")}`);
    setBudgetCap("28000000");
    setMaxProjects("");
    setPicked({});
    setError(null);
    setMessage(null);
  }

  function startEdit(scenario: Scenario) {
    setEditing(true);
    setSelectedId(scenario.id);
    setName(scenario.name);
    setBudgetCap(String(moneyOf(scenario.totalBudget)));
    setMaxProjects(scenario.maxProjects ? String(scenario.maxProjects) : "");
    const map: Record<string, SelectionFlag> = {};
    for (const item of scenario.items) map[item.projectId] = item.selectionFlag;
    setPicked(map);
    setError(null);
    setMessage(null);
  }

  function cancelEdit() {
    creating.current = false;
    setEditing(false);
    setError(null);
    if (!selectedId && portfolios[0]) setSelectedId(portfolios[0].id);
  }

  function toggle(id: string) {
    setPicked((prev) => {
      const next = { ...prev };
      if (next[id]) delete next[id];
      else next[id] = "CANDIDATE";
      return next;
    });
  }

  async function save() {
    if (!canEdit) {
      setError("Сценарий меняет эксперт или администратор");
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
    const parsedMax = maxProjects.trim() ? Number(maxProjects) : null;
    if (parsedMax != null && (!Number.isInteger(parsedMax) || parsedMax < 1)) {
      setError("Максимум проектов должен быть целым числом от 1");
      return;
    }
    setBusy(true);
    setError(null);
    try {
      let scenarioId = selectedId;
      if (!scenarioId) {
        const models = await listScoringModels();
        const model = activeScoringModel(models);
        if (!model) throw new Error("Нет модели оценки");
        const created = await createScenario({
          code: `PF-${crypto.randomUUID().slice(0, 8).toUpperCase()}`,
          name: name.trim(),
          budgetPeriodId: OPEN_BUDGET_PERIOD_ID,
          scoringModelId: model.id,
          totalBudget: draftCap,
          maxProjects: parsedMax,
        });
        scenarioId = created.id;
        for (const item of draftItems) {
          await addScenarioItem(scenarioId, item.projectId, picked[item.projectId] ?? "CANDIDATE");
        }
      } else {
        await updateConstraints(scenarioId, { totalBudget: draftCap, maxProjects: parsedMax });
        const current = await getScenario(scenarioId);
        const existing = new Map(current.items.map((item) => [item.projectId, item.selectionFlag]));
        for (const item of draftItems) {
          const flag = picked[item.projectId] ?? "CANDIDATE";
          if (!existing.has(item.projectId)) await addScenarioItem(scenarioId, item.projectId, flag);
          else if (existing.get(item.projectId) !== flag) await updateScenarioItem(scenarioId, item.projectId, flag);
        }
        for (const item of current.items) {
          if (!picked[item.projectId]) await removeScenarioItem(scenarioId, item.projectId);
        }
      }
      creating.current = false;
      setEditing(false);
      setSelectedId(scenarioId);
      const list = await refreshList();
      const fresh = await loadSelected(scenarioId);
      setPortfolios(list);
      setMessage(`Сохранено: ${fresh.items.length} проектов · лимит ${formatMoney(moneyOf(fresh.totalBudget))}`);
    } catch (err) {
      setError(humanError(err, "Не удалось сохранить сценарий"));
    } finally {
      setBusy(false);
    }
  }

  async function onApprove() {
    if (!canApprove || !selected) {
      setError("Утверждает лицо, принимающее решение");
      return;
    }
    if (!comment.trim()) {
      setError("Нужен комментарий к решению");
      return;
    }
    setBusy(true);
    setError(null);
    try {
      const runs = await listRuns(selected.id);
      const run = runs.find((item) => item.status === "OPTIMAL" || item.status === "FEASIBLE");
      if (!run) {
        setError("Нет завершённого расчёта. Запустите оптимизацию в сценарии.");
        return;
      }
      await decideRun(selected.id, { runId: run.id, decision: "APPROVED", comment: comment.trim() });
      await refreshList();
      await loadSelected(selected.id);
      setMessage(`Сценарий «${selected.name}» утверждён`);
    } catch (err) {
      setError(humanError(err, "Не удалось утвердить сценарий"));
    } finally {
      setBusy(false);
    }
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
          <p className="meta mb-2">Портфели · сценарии</p>
          <h1 className="font-display text-3xl text-paper sm:text-4xl">Портфели</h1>
          <p className="mt-2 max-w-xl text-[15px] text-mute">
            Состав, бюджет и обязательные проекты хранятся в сценарии. Утверждение ссылается на расчёт.
          </p>
        </div>
        <Button disabled={!canEdit || busy} onClick={startCreate} data-cursor-label="Новый">
          <Plus size={14} />
          Новый портфель
        </Button>
      </motion.div>

      {(error || message) && (
        <p className={cn("text-[13px]", error ? "text-reject" : "text-signal")}>{error ?? message}</p>
      )}

      <div className="grid min-h-0 flex-1 gap-4 lg:grid-cols-[minmax(0,22rem)_1fr]">
        <section className="overflow-hidden rounded-xl border border-hairline bg-panel">
          <header className="border-b border-hairline px-4 py-3">
            <h2 className="text-[14px] font-medium text-paper">Список</h2>
            <p className="mt-1 font-mono text-[10px] text-mute">{totalCount} шт.</p>
            <div className="mt-3">
              <Field label="Поиск" htmlFor="portfolio-q">
                <Input
                  id="portfolio-q"
                  value={query}
                  placeholder="Код или название"
                  onChange={(e) => setQuery(e.target.value)}
                />
              </Field>
            </div>
          </header>
          <ul className="max-h-[70svh] overflow-y-auto">
            {portfolios.length === 0 && (
              <li className="px-4 py-8 text-sm text-mute">
                {q ? "Ничего не найдено" : "Пока нет сценариев — создайте первый."}
              </li>
            )}
            {portfolios.map((portfolio) => (
              <li key={portfolio.id}>
                <button
                  type="button"
                  onClick={() => {
                    creating.current = false;
                    setEditing(false);
                    setSelectedId(portfolio.id);
                    setError(null);
                  }}
                  className={cn(
                    "flex w-full flex-col gap-1 border-b border-hairline px-4 py-3 text-left transition-colors hover:bg-panel-2",
                    selectedId === portfolio.id && !editing && "bg-panel-2",
                  )}
                >
                  <div className="flex items-center justify-between gap-2">
                    <span className="truncate text-[14px] text-paper">{portfolio.name}</span>
                    <span
                      className={cn(
                        "shrink-0 rounded-full px-2 py-0.5 text-[10px]",
                        portfolio.status === "APPROVED" ? "bg-signal/15 text-signal" : "bg-panel-2 text-mute",
                      )}
                    >
                      {STATUS_LABEL[portfolio.status] ?? portfolio.status}
                    </span>
                  </div>
                  <p className="font-mono text-[11px] text-mute">
                    {portfolio.code} · лимит {formatMoney(moneyOf(portfolio.totalBudget))}
                  </p>
                </button>
              </li>
            ))}
          </ul>
          {(pageCount > 1 || page > 0) && (
            <div className="flex items-center justify-between gap-2 border-t border-hairline px-3 py-2">
              <Button variant="line" disabled={busy || page <= 0} onClick={() => setPage((current) => current - 1)}>
                Назад
              </Button>
              <p className="text-[12px] text-mute">
                {page + 1}/{pageCount}
              </p>
              <Button
                variant="line"
                disabled={busy || page + 1 >= pageCount}
                onClick={() => setPage((current) => current + 1)}
              >
                Дальше
              </Button>
            </div>
          )}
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
                  <Button disabled={!canEdit || overBudget || busy} onClick={save}>
                    Сохранить
                  </Button>
                </div>
              </header>
              <div className="grid gap-4 overflow-y-auto p-4 lg:grid-cols-2">
                <div className="space-y-3">
                  <Field label="Название" htmlFor="pf-name">
                    <Input id="pf-name" value={name} onChange={(e) => setName(e.target.value)} />
                  </Field>
                  <Field label="Бюджетный лимит" htmlFor="pf-budget">
                    <Input
                      id="pf-budget"
                      type="number"
                      value={budgetCap}
                      onChange={(e) => setBudgetCap(e.target.value)}
                    />
                  </Field>
                  <Field label="Максимум проектов" htmlFor="pf-max">
                    <Input
                      id="pf-max"
                      type="number"
                      min={1}
                      value={maxProjects}
                      placeholder="Без ограничения"
                      onChange={(e) => setMaxProjects(e.target.value)}
                    />
                  </Field>
                  <div className="rounded-md border border-hairline bg-panel-2 px-3 py-2 text-[13px]">
                    <p className="text-mute">Состав</p>
                    <p className={cn("mt-1 num text-paper", overBudget && "text-reject")}>
                      {draftItems.length} проектов · {formatMoney(draftBudget)}
                      {draftCap > 0 ? ` / ${formatMoney(draftCap)}` : ""}
                    </p>
                    {overBudget && <p className="mt-1 text-[12px] text-reject">Превышен бюджетный лимит</p>}
                  </div>
                </div>
                <div>
                  <p className="meta mb-2">Кандидаты</p>
                  <ul className="max-h-[52svh] space-y-1 overflow-y-auto">
                    {visibleCandidates.map((candidate) => {
                      const flag = picked[candidate.projectId];
                      return (
                        <li key={candidate.projectId}>
                          <div
                            className={cn(
                              "flex w-full items-start justify-between gap-3 rounded-md border px-3 py-2",
                              flag ? "border-accent/40 bg-accent-soft" : "border-hairline",
                            )}
                          >
                            <button type="button" onClick={() => toggle(candidate.projectId)} className="min-w-0 flex-1 text-left">
                              <p className="truncate text-[13px] text-paper">{candidate.title}</p>
                              <p className="mt-0.5 font-mono text-[10px] text-mute">
                                {candidate.code}
                                {candidate.department ? ` · ${candidate.department}` : ""}
                                {candidate.status ? ` · ${PROJECT_STATUS_LABEL[candidate.status] ?? candidate.status}` : ""}
                              </p>
                            </button>
                            <div className="shrink-0 text-right">
                              <p className="num text-[12px] text-paper">{formatMoney(candidate.budget)}</p>
                              {flag && (
                                <select
                                  value={flag}
                                  onChange={(event) =>
                                    setPicked((prev) => ({
                                      ...prev,
                                      [candidate.projectId]: event.target.value as SelectionFlag,
                                    }))
                                  }
                                  className="mt-1 rounded border border-hairline bg-panel px-1 py-0.5 text-[10px] text-paper"
                                >
                                  <option value="CANDIDATE">Кандидат</option>
                                  <option value="MANDATORY">Обязательный</option>
                                  <option value="FORBIDDEN">Запрещён</option>
                                </select>
                              )}
                            </div>
                          </div>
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
                        selected.status === "APPROVED" ? "bg-signal/15 text-signal" : "bg-panel-2 text-mute",
                      )}
                    >
                      {STATUS_LABEL[selected.status] ?? selected.status}
                    </span>
                  </div>
                  <p className="mt-2 font-mono text-[11px] text-mute">
                    {selected.code} · обновлён {new Date(selected.updatedAt).toLocaleString("ru-RU")}
                    {selected.readiness ? ` · ${selected.readiness.ready ? "готов к расчёту" : "не готов"}` : ""}
                  </p>
                </div>
                <div className="flex flex-wrap items-center gap-2">
                  <Button variant="ghost" disabled={!canEdit || busy || selected.status === "APPROVED"} onClick={() => startEdit(selected)}>
                    Изменить
                  </Button>
                  {selected.status !== "APPROVED" && (
                    <>
                      <Input
                        value={comment}
                        onChange={(event) => setComment(event.target.value)}
                        className="h-9 w-56"
                        aria-label="Комментарий к решению"
                      />
                      <Button variant="line" disabled={!canApprove || busy} onClick={onApprove}>
                        <Check size={14} />
                        Утвердить
                      </Button>
                    </>
                  )}
                </div>
              </header>
              <div className="grid grid-cols-2 gap-px border-b border-hairline bg-hairline sm:grid-cols-4">
                {[
                  { label: "Лимит", value: formatMoney(cap) },
                  {
                    label: "Запрошено",
                    value: `${formatMoney(budgetUsed)} (${cap > 0 ? Math.round((budgetUsed / cap) * 100) : 0}%)`,
                  },
                  { label: "Проектов", value: String(included.length) },
                  { label: "Сумма баллов", value: scoreSum > 0 ? formatScore(scoreSum) : "—" },
                ].map((metric) => (
                  <div key={metric.label} className="bg-panel px-4 py-3">
                    <p className="meta">{metric.label}</p>
                    <p className="num mt-1 text-sm text-paper">{metric.value}</p>
                  </div>
                ))}
              </div>
              {selected.readiness && !selected.readiness.ready && (
                <p className="border-b border-hairline px-4 py-2 text-[12px] text-reject">
                  {selected.readiness.issues.map((issue) => issue.message).join(" · ")}
                </p>
              )}
              <ul className="flex-1 overflow-y-auto">
                {(selected.items ?? []).map((item) => (
                  <li
                    key={item.projectId}
                    className="flex items-center justify-between gap-3 border-b border-hairline px-4 py-3"
                  >
                    <div className="min-w-0">
                      <p className="truncate text-[14px] text-paper">{item.projectTitle ?? item.projectId}</p>
                      <p className="mt-0.5 font-mono text-[11px] text-mute">
                        {item.projectCode} · {item.selectionFlag}
                      </p>
                    </div>
                    <p className="num shrink-0 text-[13px] text-paper">{formatMoney(moneyOf(item.requestedBudget))}</p>
                  </li>
                ))}
              </ul>
            </div>
          ) : (
            <div className="flex h-full items-center justify-center px-6 py-16 text-sm text-mute">
              Выберите сценарий слева или создайте новый.
            </div>
          )}
        </section>
      </div>
    </motion.div>
  );
}
