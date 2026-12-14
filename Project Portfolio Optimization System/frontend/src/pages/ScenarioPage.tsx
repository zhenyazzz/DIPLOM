import { useCallback, useEffect, useMemo, useState } from "react";
import { Check, Play, RotateCcw } from "lucide-react";
import { AnimatePresence, LayoutGroup, motion } from "motion/react";
import { Link } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";
import { Button } from "../components/ui/Button";
import { PortfolioScene } from "../components/viz/PortfolioScene";
import {
  STAGE_META,
  formatMoney,
  formatScore,
  type SimNode,
  type SimStage,
} from "../data/portfolio";
import { graphql } from "../lib/api";
import { humanError } from "../lib/errors";
import { cn } from "../lib/cn";
import { asNum, listScores } from "../lib/scoring";
import {
  decideRun,
  generateReport,
  getScenario,
  listReports,
  listRuns,
  listScenarios,
  startRun,
  updateConstraints,
  waitForRun,
  type OptimizationRun,
  type PortfolioReport,
  type Scenario,
} from "../lib/portfolioApi";
import {
  fadeUp,
  listItem,
  metricPop,
  slideInRight,
  springSoft,
  staggerContainer,
  staggerFast,
} from "../lib/motion";

const STAGE_ORDER: Exclude<SimStage, "idle" | "done">[] = [
  "normalize",
  "knapsack",
  "dependencies",
  "final",
];

const REASON: Record<string, string> = {
  FORBIDDEN: "Запрещён в сценарии",
  BUDGET: "Не укладывается в остаток бюджета",
  NOT_SELECTED: "Не выбран решателем",
  MUTEX: "Взаимоисключение с выбранным проектом",
  MANDATORY: "Обязательный проект",
  SELECTED: "Вошёл в набор",
  INFEASIBLE: "Допустимого набора нет",
};

const PROJECTS = `
  query ScenarioProjects {
    projects {
      id code title status requestedBudget
      department { name }
      initiator { displayName }
    }
  }
`;

type ProjectCard = {
  id: string;
  code: string;
  title: string;
  requestedBudget: string;
  department: { name: string };
  initiator?: { displayName: string } | null;
};

function stageFor(status: string | undefined, approved: boolean): SimStage {
  if (approved) return "done";
  if (status === "QUEUED") return "normalize";
  if (status === "RUNNING") return "knapsack";
  if (status === "OPTIMAL" || status === "FEASIBLE") return "final";
  if (status === "FAILED" || status === "INFEASIBLE" || status === "STALE") return "done";
  return "idle";
}

export function ScenarioPage() {
  const { user } = useAuth();
  const canRun = user?.role === "EXPERT_ANALYST" || user?.role === "DECISION_MAKER" || user?.role === "ADMIN";
  const canApprove = user?.role === "DECISION_MAKER" || user?.role === "ADMIN";

  const [scenarios, setScenarios] = useState<Scenario[]>([]);
  const [scenarioId, setScenarioId] = useState<string | null>(null);
  const [scenario, setScenario] = useState<Scenario | null>(null);
  const [projects, setProjects] = useState<ProjectCard[]>([]);
  const [scores, setScores] = useState<Record<string, number>>({});
  const [run, setRun] = useState<OptimizationRun | null>(null);
  const [runHistory, setRunHistory] = useState<OptimizationRun[]>([]);
  const [reports, setReports] = useState<PortfolioReport[]>([]);
  const [budgetCap, setBudgetCap] = useState(10_000_000);
  const [comment, setComment] = useState("Утверждаю состав портфеля");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState<{ text: string; ok: boolean } | null>(null);
  const [events, setEvents] = useState<{ t: number; text: string }[]>([]);

  const pushEvent = useCallback((text: string) => {
    setEvents((prev) => [{ t: Date.now(), text }, ...prev].slice(0, 12));
  }, []);

  const loadScenario = useCallback(async (id: string) => {
    const [card, runs, reportRows] = await Promise.all([
      getScenario(id),
      listRuns(id),
      listReports({ scenarioId: id }),
    ]);
    setScenario(card);
    setBudgetCap(asNum(card.totalBudget) || 10_000_000);
    setReports(reportRows);
    setRunHistory(runs);
    const latest = runs.find((item) => item.status !== "STALE") ?? runs[0] ?? null;
    setRun(latest);
    return card;
  }, []);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        const [list, cards, scoreRows] = await Promise.all([
          listScenarios({ size: 100 }),
          graphql<{ projects: ProjectCard[] }>(PROJECTS),
          listScores(true),
        ]);
        if (cancelled) return;
        setScenarios(list.items);
        setProjects(cards.projects);
        setScores(Object.fromEntries(scoreRows.map((row) => [row.projectId, asNum(row.totalScore)])));
        if (list.items[0]) {
          setScenarioId(list.items[0].id);
          await loadScenario(list.items[0].id);
        }
      } catch (err) {
        if (!cancelled) setMessage({ text: humanError(err, "Не удалось загрузить сценарии"), ok: false });
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [loadScenario]);

  const approved = scenario?.status === "APPROVED";
  const stage = stageFor(run?.status, approved);
  const nodes: SimNode[] = useMemo(() => {
    if (!scenario) return [];
    const byProject = new Map(projects.map((project) => [project.id, project]));
    const byRun = new Map((run?.items ?? []).map((item) => [item.projectId, item]));
    return scenario.items.map((item) => {
      const project = byProject.get(item.projectId);
      const result = byRun.get(item.projectId);
      const selected = result ? result.selected : false;
      return {
        id: item.projectId,
        name: item.projectTitle ?? project?.title ?? item.projectId,
        department: project?.department.name ?? "",
        owner: project?.initiator?.displayName ?? "",
        budget: asNum(result?.cost ?? item.requestedBudget ?? project?.requestedBudget),
        npv: 0,
        score: asNum(result?.score ?? scores[item.projectId]),
        dependsOn: [],
        status: selected ? "SELECTED" : "SCORED",
        criteria: { strategy: 0, risk: 0, readiness: 0 },
        selected,
        evaluated: !!result,
        rejectReason: result && !result.selected ? REASON[result.selectionReason ?? ""] ?? result.selectionReason ?? undefined : undefined,
      };
    });
  }, [projects, run, scenario, scores]);

  const selected = nodes.find((node) => node.id === selectedId) ?? null;
  const picked = nodes.filter((node) => node.selected);
  const budgetUsed = run ? asNum(run.budgetUsed) : 0;
  const scoreSum = run ? asNum(run.objectiveValue) : picked.reduce((sum, node) => sum + node.score, 0);
  const stageIndex = STAGE_ORDER.indexOf(stage === "done" ? "final" : stage === "idle" ? "normalize" : stage);
  const progress = stage === "idle" ? 0 : stage === "normalize" ? 0.25 : stage === "knapsack" ? 0.55 : stage === "final" || stage === "done" ? 1 : 0.8;

  async function chooseScenario(id: string) {
    setScenarioId(id);
    setSelectedId(null);
    setMessage(null);
    setEvents([]);
    try {
      await loadScenario(id);
    } catch (err) {
      setMessage({ text: humanError(err, "Не удалось открыть сценарий"), ok: false });
    }
  }

  async function onStart() {
    if (!canRun || !scenarioId || !scenario || approved) return;
    if (scenario.items.length === 0) {
      setMessage({ text: "В сценарии нет кандидатов", ok: false });
      return;
    }
    setBusy(true);
    setMessage(null);
    try {
      if (Math.abs(budgetCap - asNum(scenario.totalBudget)) > 0.0001 && scenario.status !== "APPROVED") {
        await updateConstraints(scenarioId, { totalBudget: budgetCap, maxProjects: scenario.maxProjects ?? null });
      }
      const accepted = await startRun(scenarioId);
      pushEvent(`Расчёт поставлен в очередь ${accepted.id.slice(0, 8)}`);
      const finished = await waitForRun(accepted.id);
      setRun(finished);
      await loadScenario(scenarioId);
      pushEvent(
        finished.status === "OPTIMAL"
          ? `Набор найден · ${formatMoney(asNum(finished.budgetUsed))}`
          : `Расчёт завершился: ${finished.status}${finished.errorCode ? ` · ${finished.errorCode}` : ""}`,
      );
      setMessage({
        text: finished.status === "OPTIMAL" ? "Расчёт завершён" : finished.errorMessage || finished.status,
        ok: finished.status === "OPTIMAL" || finished.status === "FEASIBLE",
      });
    } catch (err) {
      setMessage({ text: humanError(err, "Не удалось запустить расчёт"), ok: false });
    } finally {
      setBusy(false);
    }
  }

  async function onApprove() {
    if (!canApprove || !scenarioId || !run) {
      setMessage({ text: "Утверждает лицо, принимающее решение", ok: false });
      return;
    }
    if (run.status !== "OPTIMAL" && run.status !== "FEASIBLE") return;
    setBusy(true);
    try {
      await decideRun(scenarioId, { runId: run.id, decision: "APPROVED", comment: comment.trim() || "Утверждаю" });
      await loadScenario(scenarioId);
      pushEvent("Сценарий утверждён");
      setMessage({ text: "Решение записано", ok: true });
    } catch (err) {
      setMessage({ text: humanError(err, "Не удалось утвердить расчёт"), ok: false });
    } finally {
      setBusy(false);
    }
  }

  async function onReport() {
    if (!run) return;
    setBusy(true);
    try {
      const report = await generateReport(run.id);
      setReports((prev) => [report, ...prev]);
      pushEvent(`Отчёт ${report.id.slice(0, 8)} сохранён`);
      setMessage({ text: "Отчёт сформирован", ok: true });
    } catch (err) {
      setMessage({ text: humanError(err, "Не удалось сформировать отчёт"), ok: false });
    } finally {
      setBusy(false);
    }
  }

  const statusLabel = approved
    ? "Утверждён"
    : run?.status === "OPTIMAL"
      ? "Набор найден"
      : run?.status === "RUNNING" || run?.status === "QUEUED"
        ? "Расчёт"
        : run?.status === "STALE"
          ? "Устарел"
          : "Ожидание";

  return (
    <motion.div className="flex min-h-[calc(100svh-5.5rem)] flex-col gap-4" variants={staggerContainer} initial="hidden" animate="show">
      <motion.div variants={fadeUp} className="flex flex-wrap items-end justify-between gap-4 border-b border-hairline pb-4">
        <div>
          <p className="meta mb-2">Сценарий · расчёт портфеля</p>
          <h1 className="font-display text-3xl text-paper sm:text-4xl">Оптимизация портфеля</h1>
          <p className="mt-2 max-w-xl text-[15px] text-mute">
            Запуск считает сценарий на сервере и показывает выбранные и отклонённые проекты.
          </p>
        </div>
        <div className="flex flex-wrap items-center gap-2">
          <span className={cn("rounded-full px-3 py-1.5 text-[12px] font-medium", run?.status === "OPTIMAL" || approved ? "bg-accent-soft text-accent" : "bg-panel-2 text-mute")}>
            {statusLabel}
          </span>
          <Button variant="ghost" onClick={() => scenarioId && chooseScenario(scenarioId)} data-cursor-label="Сброс">
            <RotateCcw size={14} />
            Обновить
          </Button>
          <Button onClick={onStart} disabled={!canRun || busy || approved || !scenario} data-cursor-label="Оптимизировать">
            <Play size={14} />
            Оптимизировать
          </Button>
          <Button variant="line" disabled={!canApprove || busy || approved || (run?.status !== "OPTIMAL" && run?.status !== "FEASIBLE")} onClick={onApprove}>
            <Check size={14} />
            {approved ? "Утверждено" : "Утвердить"}
          </Button>
          <Button variant="line" disabled={busy || (run?.status !== "OPTIMAL" && run?.status !== "FEASIBLE")} onClick={onReport}>
            Отчёт
          </Button>
        </div>
        <div className="basis-full flex flex-wrap items-center gap-3 pt-1">
          <label className="text-[13px] text-mute">
            Сценарий
            <select
              value={scenarioId ?? ""}
              onChange={(event) => chooseScenario(event.target.value)}
              className="ml-2 h-8 rounded-md border border-hairline bg-panel px-2 text-paper"
            >
              {scenarios.length === 0 && <option value="">Нет сценариев</option>}
              {scenarios.map((item) => (
                <option key={item.id} value={item.id}>
                  {item.name}
                </option>
              ))}
            </select>
          </label>
          <label className="text-[13px] text-mute">
            Вариант расчёта
            <select
              value={run?.id ?? ""}
              onChange={(event) => {
                const chosen = runHistory.find((item) => item.id === event.target.value) ?? null;
                setRun(chosen);
              }}
              className="ml-2 h-8 min-w-52 rounded-md border border-hairline bg-panel px-2 text-paper"
            >
              {runHistory.length === 0 && <option value="">Нет расчётов</option>}
              {runHistory.map((item) => (
                <option key={item.id} value={item.id}>
                  {item.status} · {item.id.slice(0, 8)} · {formatScore(asNum(item.objectiveValue))}
                </option>
              ))}
            </select>
          </label>
          <label className="flex items-center gap-2 text-[13px] text-mute">
            Бюджетный лимит
            <input
              type="number"
              min={1}
              step={100000}
              value={budgetCap}
              onChange={(event) => setBudgetCap(Number(event.target.value) || 0)}
              className="h-8 w-40 rounded-md border border-hairline bg-panel px-2 text-paper"
            />
          </label>
          <input
            value={comment}
            onChange={(event) => setComment(event.target.value)}
            aria-label="Комментарий к решению"
            className="h-8 min-w-64 flex-1 rounded-md border border-hairline bg-panel px-2 text-[13px] text-paper"
          />
          {scenarios.length === 0 && (
            <Link to="/portfolios" className="text-[13px] text-accent">
              Создать сценарий
            </Link>
          )}
        </div>
        {message && (
          <p className={cn("basis-full text-[13px]", message.ok ? "text-signal" : "text-reject")}>{message.text}</p>
        )}
      </motion.div>

      <motion.div variants={staggerFast} className="grid grid-cols-2 overflow-hidden rounded-lg border border-hairline bg-panel sm:grid-cols-4">
        {[
          { label: "Общий бюджет", value: formatMoney(budgetCap) },
          { label: "Использовано", value: run ? formatMoney(budgetUsed) : "—" },
          { label: "Сумма баллов", value: run ? formatScore(scoreSum) : "—" },
          { label: "Выбрано проектов", value: `${picked.length} / ${nodes.length}` },
        ].map((metric) => (
          <motion.div key={metric.label} variants={metricPop} className="border-r border-hairline px-4 py-3.5 last:border-r-0">
            <p className="meta">{metric.label}</p>
            <p className="num mt-2 text-lg text-paper">{metric.value}</p>
          </motion.div>
        ))}
      </motion.div>

      <div className="grid min-h-0 flex-1 gap-4 xl:grid-cols-[1fr_320px]">
        <div className="flex min-h-[480px] flex-col overflow-hidden rounded-xl border border-hairline bg-ink">
          <PortfolioScene
            nodes={nodes}
            stage={stage}
            selectedId={selectedId}
            onSelect={setSelectedId}
            focusToken={0}
            className="min-h-[480px] flex-1 xl:min-h-[560px]"
          />
          <div className="border-t border-hairline bg-panel">
            <div className="flex items-center gap-3 border-b border-hairline px-4 py-2.5">
              <p className="meta shrink-0">Этап</p>
              <p className="text-[14px] text-paper">{stage === "idle" ? "Ожидание" : STAGE_META[stage === "done" ? "final" : stage].label}</p>
              <div className="ml-auto h-1.5 w-40 overflow-hidden rounded-full bg-panel-2">
                <motion.div className="h-full rounded-full bg-accent" animate={{ width: `${Math.round(progress * 100)}%` }} />
              </div>
            </div>
            <LayoutGroup id="scenario-stages">
              <div className="grid grid-cols-2 sm:grid-cols-4">
                {STAGE_ORDER.map((id, index) => {
                  const meta = STAGE_META[id];
                  const active = stage === id || (stage === "done" && id === "final");
                  const passed = stageIndex > index || stage === "done";
                  return (
                    <div key={id} className={cn("relative border-r border-hairline px-3 py-3 last:border-r-0", active && "bg-accent-soft")}>
                      {active && <motion.span layoutId="stage-active-bar" className="absolute inset-x-0 top-0 h-0.5 bg-accent" transition={springSoft} />}
                      <p className={cn("meta", active && "!text-accent")}>0{index + 1} · {meta.label}</p>
                      <p className="mt-1 text-[12px] leading-snug text-mute">{passed || active ? meta.detail : "Ожидает расчёт"}</p>
                    </div>
                  );
                })}
              </div>
            </LayoutGroup>
          </div>
        </div>

        <motion.aside className="flex flex-col gap-4" variants={slideInRight} initial="hidden" animate="show">
          <section className="overflow-hidden rounded-xl border border-hairline bg-panel">
            <header className="border-b border-hairline px-4 py-3">
              <h2 className="text-[14px] font-medium text-paper">Карточка проекта</h2>
            </header>
            {selected ? (
              <div className="space-y-3 px-4 py-4">
                <p className="font-display text-xl text-paper">{selected.name}</p>
                <p className="text-xs text-mute">{selected.department} · {selected.owner || "—"}</p>
                <div className="grid grid-cols-2 gap-2 border-t border-hairline pt-3">
                  <Metric label="Бюджет" value={formatMoney(selected.budget)} />
                  <Metric label="Балл" value={formatScore(selected.score)} />
                  <Metric label="Статус" value={selected.selected ? "В наборе" : selected.evaluated ? "Не вошёл" : "—"} accent={selected.selected} />
                </div>
                {selected.rejectReason && (
                  <p className="rounded-md border border-reject/25 bg-reject/10 px-3 py-2 text-[13px] text-reject">{selected.rejectReason}</p>
                )}
              </div>
            ) : (
              <p className="px-4 py-8 text-sm text-mute">Выберите проект в сцене.</p>
            )}
          </section>
          <section className="overflow-hidden rounded-xl border border-hairline bg-panel">
            <header className="border-b border-hairline px-4 py-3">
              <h2 className="text-[14px] font-medium text-paper">Журнал и отчёты</h2>
            </header>
            <div className="max-h-[220px] overflow-auto">
              {events.length === 0 && reports.length === 0 ? (
                <p className="px-4 py-6 text-sm text-mute">Нажмите «Оптимизировать».</p>
              ) : (
                <AnimatePresence initial={false}>
                  {events.map((event) => (
                    <motion.div key={event.t + event.text} variants={listItem} initial="hidden" animate="show" className="border-b border-hairline px-4 py-2.5">
                      <p className="font-mono text-[10px] text-mute">{new Date(event.t).toLocaleTimeString("ru-RU")}</p>
                      <p className="mt-0.5 text-xs text-paper">{event.text}</p>
                    </motion.div>
                  ))}
                </AnimatePresence>
              )}
              {reports.slice(0, 4).map((report) => (
                <Link key={report.id} to="/reports" className="block border-b border-hairline px-4 py-2.5 text-xs text-paper hover:bg-panel-2">
                  Отчёт {new Date(report.generatedAt).toLocaleString("ru-RU")} · {formatMoney(asNum(report.budgetUsed))}
                </Link>
              ))}
            </div>
          </section>
        </motion.aside>
      </div>
    </motion.div>
  );
}

function Metric({ label, value, accent }: { label: string; value: string; accent?: boolean }) {
  return (
    <div className="rounded-md border border-hairline bg-panel-2/40 px-2.5 py-2">
      <p className="meta">{label}</p>
      <p className={cn("num mt-1 text-sm", accent ? "text-accent" : "text-paper")}>{value}</p>
    </div>
  );
}
