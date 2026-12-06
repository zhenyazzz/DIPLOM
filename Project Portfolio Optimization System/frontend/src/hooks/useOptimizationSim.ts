import { useCallback, useEffect, useMemo, useRef, useState } from "react";
import gsap from "gsap";
import { loadOptimizationProjects } from "../data/livePortfolio";
import {
  BUDGET_CAP,
  CRITERION_OPTIONS,
  METHOD_OPTIONS,
  STAGE_META,
  runLocalOptimization,
  type CriterionFocus,
  type OptimizationMethod,
  type PortfolioProject,
  type SimNode,
  type SimSnapshot,
  type SimStage,
} from "../data/portfolio";

const STAGES: Exclude<SimStage, "idle" | "done">[] = [
  "normalize",
  "knapsack",
  "dependencies",
  "final",
];

const STAGE_DURATION = 2.2;
const SNAP_MIN_MS = 80;

function toBlank(projects: PortfolioProject[]): SimNode[] {
  return projects.map((p) => ({
    ...p,
    selected: false,
    evaluated: false,
    rejectReason: undefined,
  }));
}

function snapshotFrom(
  stage: SimStage,
  nodes: SimNode[],
  progress: number,
  status: SimSnapshot["status"],
  events: SimSnapshot["events"],
  budgetCap = BUDGET_CAP,
): SimSnapshot {
  const showTotals =
    stage === "knapsack" ||
    stage === "dependencies" ||
    stage === "final" ||
    stage === "done" ||
    status === "APPROVED";
  const picked = showTotals ? nodes.filter((n) => n.selected) : [];
  const meta =
    stage === "idle" || stage === "done"
      ? {
          label: status === "APPROVED" ? "Утверждено" : stage === "done" ? "Завершено" : "Ожидание",
          detail:
            status === "APPROVED"
              ? "Состав портфеля зафиксирован"
              : stage === "done"
                ? "Набор собран"
                : "Готов к запуску",
        }
      : STAGE_META[stage];

  return {
    stage,
    stageLabel: meta.label,
    stageDetail: meta.detail,
    progress,
    nodes,
    budgetCap,
    budgetUsed: picked.reduce((s, n) => s + n.budget, 0),
    scoreSum: picked.reduce((s, n) => s + n.score, 0),
    selectedCount: picked.length,
    evaluatedCount: nodes.filter((n) => n.evaluated).length,
    status,
    events,
  };
}

export function useOptimizationSim(
  focus: CriterionFocus,
  method: OptimizationMethod,
  budgetCap = BUDGET_CAP,
) {
  const cap = Number.isFinite(budgetCap) && budgetCap > 0 ? budgetCap : BUDGET_CAP;
  const capRef = useRef(cap);
  capRef.current = cap;
  const projectsRef = useRef<PortfolioProject[]>([]);
  const [projects, setProjects] = useState<PortfolioProject[]>([]);
  const [loaded, setLoaded] = useState(false);
  const result = useMemo(
    () => runLocalOptimization(projects, cap, { focus, method }),
    [projects, cap, focus, method],
  );
  const [snap, setSnap] = useState<SimSnapshot>(() =>
    snapshotFrom("idle", [], 0, "STANDBY", []),
  );
  const [paused, setPaused] = useState(false);
  const [approved, setApproved] = useState(false);
  const tlRef = useRef<gsap.core.Timeline | null>(null);
  const eventsRef = useRef<{ t: number; text: string }[]>([]);
  const nodesRef = useRef<SimNode[]>([]);
  const lastSnapAt = useRef(0);
  const approvedRef = useRef(false);

  useEffect(() => {
    let cancelled = false;
    loadOptimizationProjects()
      .then((list) => {
        if (cancelled || approvedRef.current) return;
        projectsRef.current = list;
        setProjects(list);
        nodesRef.current = toBlank(list);
        setSnap(snapshotFrom("idle", nodesRef.current, 0, "STANDBY", eventsRef.current, capRef.current));
      })
      .catch(() => {
        if (!cancelled) setProjects([]);
      })
      .finally(() => {
        if (!cancelled) setLoaded(true);
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const publish = useCallback(
    (
      stage: SimStage,
      progress: number,
      status: SimSnapshot["status"],
      force = false,
    ) => {
      const now = performance.now();
      if (!force && now - lastSnapAt.current < SNAP_MIN_MS) return;
      lastSnapAt.current = now;
      const nextStatus = approvedRef.current ? "APPROVED" : status;
      setSnap(snapshotFrom(stage, nodesRef.current, progress, nextStatus, eventsRef.current, capRef.current));
    },
    [],
  );

  const kill = useCallback(() => {
    tlRef.current?.kill();
    tlRef.current = null;
  }, []);

  useEffect(() => () => kill(), [kill]);

  const pushEvent = (text: string) => {
    eventsRef.current = [{ t: Date.now(), text }, ...eventsRef.current].slice(0, 14);
  };

  const start = useCallback(() => {
    if (approvedRef.current || projectsRef.current.length === 0) return;
    kill();
    setPaused(false);
    setApproved(false);
    approvedRef.current = false;
    eventsRef.current = [];
    nodesRef.current = toBlank(projectsRef.current);
    const criterion = CRITERION_OPTIONS.find((item) => item.id === focus)?.label ?? "Общая оценка";
    const approach = METHOD_OPTIONS.find((item) => item.id === method)?.label ?? "Эффект на рубль";
    pushEvent(`Запуск отбора «${approach}». Критерий — ${criterion}.`);
    publish("normalize", 0.01, "RUNNING", true);

    const tl = gsap.timeline({
      onComplete: () => {
        nodesRef.current = result.nodes;
        pushEvent(
          `Набор найден · ${result.selectedCount} проектов · бюджет ${result.budgetUsed.toLocaleString("ru-RU")}`,
        );
        publish("done", 1, "OPTIMAL", true);
      },
    });

    STAGES.forEach((stage, i) => {
      const local = { t: 0 };

      tl.call(() => {
        if (stage === "normalize") {
          pushEvent("Оценки приведены к одной шкале");
          nodesRef.current = toBlank(projectsRef.current);
        }
        if (stage === "knapsack") {
          pushEvent("Отбор инициатив в пределах бюджета");
          nodesRef.current = result.nodes.map((n) => ({
            ...n,
            selected: false,
            evaluated: false,
            rejectReason: undefined,
          }));
        }
        if (stage === "dependencies") {
          pushEvent("Проверка связей между инициативами");
          nodesRef.current = result.nodes;
        }
        if (stage === "final") {
          pushEvent("Собран итоговый набор");
          nodesRef.current = result.nodes;
        }
        publish(stage, i / STAGES.length, "RUNNING", true);
      });

      tl.to(local, {
        t: 1,
        duration: STAGE_DURATION,
        ease: "none",
        onUpdate: () => {
          const overall = (i + local.t) / STAGES.length;

          if (stage === "normalize") {
            const count = Math.max(1, Math.floor(local.t * projectsRef.current.length));
            nodesRef.current = toBlank(projectsRef.current).map((n, idx) => ({
              ...n,
              evaluated: idx < count,
            }));
          }

          if (stage === "knapsack") {
            const ranked = [...result.nodes].sort(
              (a, b) => b.score / b.budget - a.score / a.budget,
            );
            const count = Math.max(1, Math.floor(local.t * ranked.length));
            const seen = new Set(ranked.slice(0, count).map((n) => n.id));
            nodesRef.current = result.nodes.map((n) => ({
              ...n,
              evaluated: seen.has(n.id),
              selected: n.selected && seen.has(n.id),
              rejectReason: !n.selected && seen.has(n.id) ? n.rejectReason : undefined,
            }));
          }

          if (stage === "dependencies" || stage === "final") {
            nodesRef.current = result.nodes;
          }

          publish(stage, overall, "RUNNING");
        },
      });
    });

    tlRef.current = tl;
  }, [focus, kill, method, publish, result]);

  const pause = useCallback(() => {
    if (approvedRef.current) return;
    tlRef.current?.pause();
    setPaused(true);
    setSnap((s) => ({ ...s, status: "PAUSED" }));
  }, []);

  const resume = useCallback(() => {
    if (approvedRef.current) return;
    tlRef.current?.resume();
    setPaused(false);
    setSnap((s) => ({ ...s, status: "RUNNING" }));
  }, []);

  const approve = useCallback(() => {
    if (approvedRef.current) return false;
    if (snap.status !== "OPTIMAL") return false;
    kill();
    setPaused(false);
    approvedRef.current = true;
    setApproved(true);
    nodesRef.current = result.nodes;
    pushEvent(
      `Портфель утверждён · ${result.selectedCount} проектов · ${formatBudget(result.budgetUsed)}`,
    );
    publish("done", 1, "APPROVED", true);
    return true;
  }, [kill, publish, result, snap.status]);

  const reset = useCallback(() => {
    kill();
    setPaused(false);
    setApproved(false);
    approvedRef.current = false;
    eventsRef.current = [];
    nodesRef.current = toBlank(projectsRef.current);
    setSnap(snapshotFrom("idle", nodesRef.current, 0, "STANDBY", [], capRef.current));
  }, [kill]);

  return { snap, paused, approved, loaded, start, pause, resume, reset, approve, result };
}

function formatBudget(n: number) {
  return n.toLocaleString("ru-RU");
}
