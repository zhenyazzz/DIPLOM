import { useMemo, useRef, useState } from "react";
import {
  Check,
  Focus,
  Pause,
  Play,
  RotateCcw,
  SkipForward,
} from "lucide-react";
import { AnimatePresence, LayoutGroup, motion } from "motion/react";
import { useAuth } from "../auth/AuthContext";
import { Button } from "../components/ui/Button";
import { PortfolioScene } from "../components/viz/PortfolioScene";
import { useOptimizationSim } from "../hooks/useOptimizationSim";
import {
  CRITERION_OPTIONS,
  METHOD_OPTIONS,
  STAGE_META,
  formatMoney,
  formatScore,
  type CriterionFocus,
  type OptimizationMethod,
  type SimStage,
} from "../data/portfolio";
import { upsertPortfolio } from "../data/portfoliosStore";
import { cn } from "../lib/cn";
import {
  easeOutExpo,
  fadeUp,
  listItem,
  metricPop,
  slideInRight,
  springSoft,
  staggerContainer,
  staggerFast,
} from "../lib/motion";

const STATUS_LABEL: Record<string, string> = {
  STANDBY: "Ожидание",
  RUNNING: "Расчёт",
  PAUSED: "Пауза",
  OPTIMAL: "Набор найден",
  APPROVED: "Утверждён",
};

const STAGE_ORDER: Exclude<SimStage, "idle" | "done">[] = [
  "normalize",
  "knapsack",
  "dependencies",
  "final",
];

export function ScenarioPage() {
  const { user } = useAuth();
  const [focus, setFocus] = useState<CriterionFocus>("balanced");
  const [method, setMethod] = useState<OptimizationMethod>("density");
  const [budgetCap, setBudgetCap] = useState(10_000_000);
  const { snap, paused, approved, loaded, start, pause, resume, reset, approve } = useOptimizationSim(
    focus,
    method,
    budgetCap,
  );
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [focusToken, setFocusToken] = useState(0);
  const [message, setMessage] = useState<{ text: string; ok: boolean } | null>(null);

  const canApprove = user?.role === "DECISION_MAKER" || user?.role === "ADMIN";

  const selected = useMemo(
    () => snap.nodes.find((n) => n.id === selectedId) ?? null,
    [snap.nodes, selectedId],
  );

  const stageIndex = STAGE_ORDER.indexOf(
    snap.stage === "done" || snap.status === "APPROVED"
      ? "final"
      : (snap.stage as (typeof STAGE_ORDER)[number]),
  );

  function focusSelected() {
    if (!selectedId) return;
    setFocusToken((t) => t + 1);
  }

  function onApprove() {
    if (!canApprove) {
      setMessage({ text: "Недостаточно прав для утверждения портфеля", ok: false });
      return;
    }
    if (approved || snap.status !== "OPTIMAL") return;
    const ok = approve();
    if (ok) {
      const selectedNodes = snap.nodes.filter((n) => n.selected);
      upsertPortfolio({
        name: `Оптимизация · ${new Date().toLocaleDateString("ru-RU")}`,
        description: "Сохранён из сценария оптимизации",
        budgetCap: snap.budgetCap,
        status: "APPROVED",
        source: "optimization",
        items: selectedNodes.map((n) => ({
          projectId: n.id,
          code: n.id,
          title: n.name,
          department: n.department,
          budget: n.budget,
          score: n.score,
        })),
      });
      setMessage({
        text: `Портфель утверждён и сохранён в «Портфели»: ${snap.selectedCount} проектов · ${formatMoney(snap.budgetUsed)} · балл ${formatScore(snap.scoreSum)}`,
        ok: true,
      });
    }
  }

  function onReset() {
    setMessage(null);
    reset();
  }

  function chooseFocus(next: CriterionFocus) {
    if (next === focus) return;
    setFocus(next);
    setMessage(null);
    reset();
  }

  function chooseMethod(next: OptimizationMethod) {
    if (next === method) return;
    setMethod(next);
    setMessage(null);
    reset();
  }

  function onStart() {
    if (approved) return;
    if (loaded && snap.nodes.length === 0) {
      setMessage({ text: "Нет утверждённых инициатив для оптимизации", ok: false });
      return;
    }
    setMessage(null);
    start();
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
          <p className="meta mb-2">Сценарий · Инвест-цикл Q4</p>
          <h1 className="font-display text-3xl text-paper sm:text-4xl">
            Оптимизация портфеля
          </h1>
          <p className="mt-2 max-w-xl text-[15px] text-mute">
            Сначала выберите, что важнее, и каким способом собирать набор. Кандидаты — те же утверждённые инициативы, что и в ручном портфеле.
          </p>
        </div>
        <motion.div
          className="flex flex-wrap items-center gap-2"
          variants={staggerFast}
          initial="hidden"
          animate="show"
        >
          <motion.span
            layout
            variants={metricPop}
            className={cn(
              "rounded-full px-3 py-1.5 text-[12px] font-medium tracking-[0.02em]",
              snap.status === "APPROVED"
                ? "bg-signal/15 text-signal"
                : snap.status === "OPTIMAL"
                  ? "bg-accent-soft text-accent"
                  : snap.status === "RUNNING"
                    ? "bg-signal/15 text-signal"
                    : snap.status === "PAUSED"
                      ? "bg-amber/15 text-amber"
                      : "bg-panel-2 text-mute",
            )}
          >
            {STATUS_LABEL[snap.status] ?? snap.status}
          </motion.span>
          <motion.div variants={fadeUp}>
            <Button variant="ghost" onClick={onReset} data-cursor-label="Сброс">
              <RotateCcw size={14} />
              Сброс
            </Button>
          </motion.div>
          <motion.div variants={fadeUp}>
            {snap.status === "RUNNING" ? (
              <Button variant="line" onClick={pause} data-cursor-label="Пауза">
                <Pause size={14} />
                Пауза
              </Button>
            ) : snap.status === "PAUSED" ? (
              <Button variant="line" onClick={resume} data-cursor-label="Продолжить">
                <SkipForward size={14} />
                Продолжить
              </Button>
            ) : (
              <Button onClick={onStart} disabled={approved || !loaded} data-cursor-label="Оптимизировать">
                <Play size={14} />
                Оптимизировать
              </Button>
            )}
          </motion.div>
          <motion.div variants={fadeUp}>
            <Button
              variant="line"
              disabled={approved || snap.status !== "OPTIMAL"}
              onClick={onApprove}
              data-cursor-label="Утвердить"
            >
              <Check size={14} />
              {approved ? "Утверждено" : "Утвердить"}
            </Button>
          </motion.div>
        </motion.div>
        <div className="basis-full grid gap-3 pt-1">
          <OptionRow
            title="Критерий"
            options={CRITERION_OPTIONS}
            active={focus}
            onPick={chooseFocus}
          />
          <OptionRow
            title="Методика"
            options={METHOD_OPTIONS}
            active={method}
            onPick={chooseMethod}
          />
          <label className="flex flex-wrap items-center gap-3 text-[13px] text-mute">
            Бюджетный лимит
            <input
              type="number"
              min={1}
              step={100000}
              value={budgetCap}
              onChange={(event) => {
                const next = Number(event.target.value);
                if (!Number.isFinite(next) || next <= 0) return;
                setBudgetCap(next);
                setMessage(null);
                reset();
              }}
              className="h-8 w-40 rounded-md border border-hairline bg-panel px-2 text-paper"
            />
          </label>
        </div>
        {message && (
          <p className={cn("basis-full text-[13px]", message.ok ? "text-signal" : "text-reject")}>
            {message.text}
          </p>
        )}
      </motion.div>

      <motion.div
        variants={staggerFast}
        initial="hidden"
        animate="show"
        className="grid grid-cols-2 overflow-hidden rounded-lg border border-hairline bg-panel sm:grid-cols-4"
      >
        {[
          { label: "Общий бюджет", value: formatMoney(snap.budgetCap) },
          {
            label: "Использовано",
            value:
              snap.stage === "idle"
                ? "—"
                : `${formatMoney(snap.budgetUsed)} (${Math.round((snap.budgetUsed / snap.budgetCap) * 100)}%)`,
          },
          {
            label: "Сумма баллов",
            value: snap.stage === "idle" ? "—" : formatScore(snap.scoreSum),
          },
          {
            label: "Выбрано проектов",
            value:
              snap.stage === "idle"
                ? `0 / ${snap.nodes.length}`
                : `${snap.selectedCount} / ${snap.nodes.length}`,
          },
        ].map((m) => (
          <motion.div
            key={m.label}
            variants={metricPop}
            className="border-r border-hairline px-4 py-3.5 last:border-r-0"
          >
            <p className="meta">{m.label}</p>
            <AnimatePresence mode="wait" initial={false}>
              <motion.p
                key={m.value}
                initial={{ opacity: 0, y: 6 }}
                animate={{ opacity: 1, y: 0 }}
                exit={{ opacity: 0, y: -4 }}
                transition={{ duration: 0.22, ease: easeOutExpo }}
                className="num mt-2 text-lg text-paper"
              >
                {m.value}
              </motion.p>
            </AnimatePresence>
          </motion.div>
        ))}
      </motion.div>

      <motion.div
        variants={fadeUp}
        className="grid min-h-0 flex-1 gap-4 xl:grid-cols-[1fr_320px]"
      >
        <motion.div
          initial={{ opacity: 0, y: 14 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ delay: 0.08, duration: 0.5, ease: easeOutExpo }}
          className="flex min-h-[480px] flex-col overflow-hidden rounded-xl border border-hairline bg-ink"
        >
          <PortfolioScene
            nodes={snap.nodes}
            stage={snap.stage}
            selectedId={selectedId}
            onSelect={setSelectedId}
            focusToken={focusToken}
            className="min-h-[480px] flex-1 xl:min-h-[560px]"
          />

          <div className="border-t border-hairline bg-panel">
            <div className="flex items-center gap-3 border-b border-hairline px-4 py-2.5">
              <p className="meta shrink-0">Этап</p>
              <AnimatePresence mode="wait" initial={false}>
                <motion.p
                  key={snap.stageLabel}
                  initial={{ opacity: 0, x: 6 }}
                  animate={{ opacity: 1, x: 0 }}
                  exit={{ opacity: 0, x: -4 }}
                  transition={{ duration: 0.25, ease: easeOutExpo }}
                  className="text-[14px] text-paper"
                >
                  {snap.stageLabel}
                </motion.p>
              </AnimatePresence>
              <p className="hidden text-[13px] text-mute sm:block">· {snap.stageDetail}</p>
              <div className="ml-auto flex items-center gap-2">
                <div className="h-1.5 w-28 overflow-hidden rounded-full bg-panel-2 sm:w-40">
                  <motion.div
                    className="h-full rounded-full bg-accent"
                    animate={{ width: `${Math.round(snap.progress * 100)}%` }}
                    transition={{ ease: "linear", duration: 0.15 }}
                  />
                </div>
                <span className="num text-[11px] text-mute">{Math.round(snap.progress * 100)}%</span>
              </div>
            </div>
            <LayoutGroup id="scenario-stages">
              <div className="grid grid-cols-2 sm:grid-cols-4">
                {STAGE_ORDER.map((id, i) => {
                  const meta = STAGE_META[id];
                  const active =
                    snap.stage === id || (snap.stage === "done" && id === "final");
                  const passed = stageIndex > i || snap.stage === "done";
                  return (
                    <motion.div
                      key={id}
                      layout
                      className={cn(
                        "relative border-r border-hairline px-3 py-3 last:border-r-0",
                        active ? "bg-accent-soft" : passed ? "bg-panel-2/50" : "",
                      )}
                      animate={{ opacity: active || passed ? 1 : 0.72 }}
                      transition={{ duration: 0.28, ease: easeOutExpo }}
                    >
                      {active && (
                        <motion.span
                          layoutId="stage-active-bar"
                          className="pointer-events-none absolute inset-x-0 top-0 h-0.5 bg-accent"
                          transition={springSoft}
                        />
                      )}
                      <p className={cn("meta", active && "!text-accent")}>
                        0{i + 1} · {meta.label}
                      </p>
                      <p className="mt-1 text-[12px] leading-snug text-mute">{meta.detail}</p>
                    </motion.div>
                  );
                })}
              </div>
            </LayoutGroup>
          </div>
        </motion.div>

        <motion.aside
          className="flex flex-col gap-4"
          variants={slideInRight}
          initial="hidden"
          animate="show"
        >
          <section className="overflow-hidden rounded-xl border border-hairline bg-panel">
            <header className="flex items-center justify-between border-b border-hairline px-4 py-3">
              <h2 className="text-[14px] font-medium text-paper">Карточка проекта</h2>
              <Button
                variant="ghost"
                className="h-8 px-2"
                disabled={!selectedId}
                onClick={focusSelected}
                data-cursor-label="Фокус"
              >
                <Focus size={14} />
              </Button>
            </header>
            <AnimatePresence mode="wait">
              {selected ? (
                <motion.div
                  key={selected.id}
                  initial={{ opacity: 0, y: 8 }}
                  animate={{ opacity: 1, y: 0 }}
                  exit={{ opacity: 0, y: -4 }}
                  transition={{ duration: 0.28, ease: easeOutExpo }}
                  className="space-y-3 px-4 py-4"
                >
                  <div>
                    <p className="font-display text-xl text-paper">{selected.name}</p>
                    <p className="mt-1 text-xs text-mute">
                      {selected.department} · {selected.owner}
                    </p>
                  </div>
                  <div className="grid grid-cols-2 gap-2 border-t border-hairline pt-3">
                    <Metric label="Бюджет" value={formatMoney(selected.budget)} />
                    <Metric label="Эффект" value={formatMoney(selected.npv)} />
                    <Metric label="Балл" value={formatScore(selected.score)} />
                    <Metric
                      label="Статус"
                      value={
                        approved && selected.selected
                          ? "Утверждён"
                          : selected.selected
                            ? "В наборе"
                            : selected.evaluated
                              ? "Не вошёл"
                              : "—"
                      }
                      accent={selected.selected}
                    />
                  </div>
                  <div className="border-t border-hairline pt-3">
                    <p className="meta mb-2">Критерии</p>
                    <div className="space-y-1.5">
                      {(
                        [
                          ["Стратегия", selected.criteria.strategy],
                          ["Риск", selected.criteria.risk],
                          ["Готовность", selected.criteria.readiness],
                        ] as const
                      ).map(([label, v], i) => (
                        <div key={label} className="flex items-center gap-2">
                          <span className="w-24 text-[11px] text-mute">{label}</span>
                          <div className="h-1 flex-1 overflow-hidden bg-paper/10">
                            <motion.div
                              className="h-full bg-signal"
                              initial={{ width: 0 }}
                              animate={{ width: `${v * 100}%` }}
                              transition={{
                                delay: 0.08 + i * 0.05,
                                duration: 0.45,
                                ease: easeOutExpo,
                              }}
                            />
                          </div>
                          <span className="num w-8 text-right text-[11px] text-paper">
                            {v.toFixed(2)}
                          </span>
                        </div>
                      ))}
                    </div>
                  </div>
                  <div className="border-t border-hairline pt-3">
                    <p className="meta mb-2">Зависимости</p>
                    {selected.dependsOn.length ? (
                      <div className="flex flex-wrap gap-1.5">
                        {selected.dependsOn.map((d) => (
                          <motion.button
                            key={d}
                            type="button"
                            whileHover={{ y: -1 }}
                            whileTap={{ scale: 0.96 }}
                            onClick={() => setSelectedId(d)}
                            className="rounded-md border border-hairline px-2 py-1 font-mono text-[10px] text-signal hover:border-signal/40"
                          >
                            {d}
                          </motion.button>
                        ))}
                      </div>
                    ) : (
                      <p className="text-xs text-mute">Нет входящих зависимостей</p>
                    )}
                  </div>
                  {selected.rejectReason && (
                    <motion.p
                      initial={{ opacity: 0, y: 4 }}
                      animate={{ opacity: 1, y: 0 }}
                      className="rounded-md border border-reject/25 bg-reject/10 px-3 py-2 text-[13px] text-reject"
                    >
                      {selected.rejectReason}
                    </motion.p>
                  )}
                  {selected.selected && (snap.stage === "final" || snap.stage === "done") && (
                    <motion.p
                      initial={{ opacity: 0, y: 4 }}
                      animate={{ opacity: 1, y: 0 }}
                      className={cn(
                        "rounded-md border px-3 py-2 text-[13px]",
                        approved
                          ? "border-signal/25 bg-signal/10 text-signal"
                          : "border-accent/25 bg-accent-soft text-accent",
                      )}
                    >
                      {approved
                        ? "Утверждён в составе портфеля."
                        : `Включён: ${METHOD_OPTIONS.find((item) => item.id === method)?.detail ?? "укладывается в бюджет"}.`}
                    </motion.p>
                  )}
                </motion.div>
              ) : (
                <motion.p
                  key="empty"
                  initial={{ opacity: 0 }}
                  animate={{ opacity: 1 }}
                  className="px-4 py-8 text-sm text-mute"
                >
                  Наведите или выберите объект в сцене.
                </motion.p>
              )}
            </AnimatePresence>
          </section>

          <section className="min-h-0 flex-1 overflow-hidden rounded-xl border border-hairline bg-panel">
            <header className="border-b border-hairline px-4 py-3">
              <h2 className="text-[14px] font-medium text-paper">Журнал событий</h2>
              <p className="mt-1 font-mono text-[10px] text-mute">
                Оценено: {snap.evaluatedCount} · {paused ? "пауза" : (STATUS_LABEL[snap.status] ?? snap.status).toLowerCase()}
              </p>
            </header>
            <div className="max-h-[220px] overflow-auto xl:max-h-[280px]">
              {snap.events.length === 0 ? (
                <p className="px-4 py-6 text-sm text-mute">Нажмите «Оптимизировать».</p>
              ) : (
                <AnimatePresence initial={false}>
                  {snap.events.map((e) => (
                    <motion.div
                      key={e.t + e.text}
                      variants={listItem}
                      initial="hidden"
                      animate="show"
                      className="border-b border-hairline px-4 py-2.5 last:border-b-0"
                    >
                      <p className="font-mono text-[10px] text-mute">
                        {new Date(e.t).toLocaleTimeString("ru-RU")}
                      </p>
                      <p className="mt-0.5 text-xs text-paper">{e.text}</p>
                    </motion.div>
                  ))}
                </AnimatePresence>
              )}
            </div>
          </section>
        </motion.aside>
      </motion.div>
    </motion.div>
  );
}

function OptionRow<T extends string>({
  title,
  options,
  active,
  onPick,
}: {
  title: string;
  options: { id: T; label: string; detail: string }[];
  active: T;
  onPick: (id: T) => void;
}) {
  return (
    <div>
      <p className="meta mb-1.5">{title}</p>
      <div className="flex flex-wrap gap-1.5">
        {options.map((item) => (
          <HintChip
            key={item.id}
            hintId={`${title}-${item.id}-hint`}
            label={item.label}
            detail={item.detail}
            active={item.id === active}
            onPick={() => onPick(item.id)}
          />
        ))}
      </div>
    </div>
  );
}

const HINT_WIDTH = 256;

function HintChip({
  hintId,
  label,
  detail,
  active,
  onPick,
}: {
  hintId: string;
  label: string;
  detail: string;
  active: boolean;
  onPick: () => void;
}) {
  const buttonRef = useRef<HTMLButtonElement>(null);
  const [shift, setShift] = useState<number | null>(null);

  function place() {
    const button = buttonRef.current;
    if (!button) return;
    const rect = button.getBoundingClientRect();
    const margin = 12;
    const centered = rect.left + rect.width / 2 - HINT_WIDTH / 2;
    const left = Math.max(margin, Math.min(centered, window.innerWidth - HINT_WIDTH - margin));
    setShift(left - rect.left);
  }

  return (
    <span className="group relative" onMouseEnter={place}>
      <button
        ref={buttonRef}
        type="button"
        onClick={onPick}
        onFocus={place}
        aria-describedby={hintId}
        className={cn(
          "rounded-full border px-3 py-1 text-[12px] transition-colors",
          active
            ? "border-accent/40 bg-accent-soft text-paper"
            : "border-hairline text-mute hover:border-hairline-strong hover:text-paper",
        )}
      >
        {label}
      </button>
      <span
        id={hintId}
        role="tooltip"
        style={shift == null ? undefined : { left: shift }}
        className={cn(
          "pointer-events-none absolute bottom-[calc(100%+8px)] z-30 w-64 rounded-lg border border-accent bg-panel px-3 py-2.5 text-left opacity-0 shadow-elev transition-opacity group-hover:opacity-100 group-focus-within:opacity-100",
          shift == null && "left-1/2 -translate-x-1/2",
        )}
      >
        <span className="block text-[12px] font-medium text-accent">{label}</span>
        <span className="mt-1 block text-[12px] leading-snug text-paper">{detail}</span>
      </span>
    </span>
  );
}

function Metric({
  label,
  value,
  accent,
}: {
  label: string;
  value: string;
  accent?: boolean;
}) {
  return (
    <motion.div
      layout
      className="rounded-md border border-hairline bg-panel-2/40 px-2.5 py-2"
      initial={{ opacity: 0, scale: 0.97 }}
      animate={{ opacity: 1, scale: 1 }}
      transition={{ duration: 0.28, ease: easeOutExpo }}
    >
      <p className="meta">{label}</p>
      <p className={cn("num mt-1 text-sm", accent ? "text-accent" : "text-paper")}>{value}</p>
    </motion.div>
  );
}
