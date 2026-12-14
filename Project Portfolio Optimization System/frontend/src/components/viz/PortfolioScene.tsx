import { useMemo } from "react";
import { AnimatePresence, motion } from "motion/react";
import type { SimNode, SimStage } from "../../data/portfolio";
import { BUDGET_CAP } from "../../data/portfolio";
import { cn } from "../../lib/cn";
import { easeOutExpo } from "../../lib/motion";

type Props = {
  nodes: SimNode[];
  stage: SimStage;
  selectedId: string | null;
  onSelect: (id: string | null) => void;
  focusToken?: number;
  className?: string;
  lite?: boolean;
  budgetCap?: number;
  budgetUsed?: number;
};

function tone(node: SimNode, stage: SimStage) {
  if (!node.evaluated && stage === "normalize") {
    return "border-hairline bg-panel-2 text-mute";
  }
  if (stage === "knapsack" && node.evaluated && !node.selected) {
    return "border-amber/40 bg-amber/10 text-amber";
  }
  if (node.selected) {
    return "border-signal/60 bg-signal/20 text-signal shadow-[0_0_0_1px_rgb(79_122_44_/_0.3),0_12px_30px_-10px_rgb(79_122_44_/_0.4)]";
  }
  if ((stage === "dependencies" || stage === "final" || stage === "done") && !node.selected) {
    return "border-reject/30 bg-reject/10 text-reject opacity-60";
  }
  return "border-hairline bg-panel text-paper";
}

export function PortfolioScene({
  nodes,
  stage,
  selectedId,
  onSelect,
  className,
  lite = false,
  budgetCap = BUDGET_CAP,
  budgetUsed,
}: Props) {
  const selected = useMemo(() => nodes.filter((n) => n.selected), [nodes]);
  const used = budgetUsed ?? selected.reduce((s, n) => s + n.budget, 0);
  const ratio = Math.min(1, used / Math.max(budgetCap, 1));

  const ordered = useMemo(() => {
    const copy = [...nodes];
    if (lite) {
      copy.sort((a, b) => b.score - a.score);
      return copy.slice(0, 12);
    }
    if (stage === "knapsack" || stage === "final" || stage === "done") {
      copy.sort((a, b) => Number(b.selected) - Number(a.selected) || b.score - a.score);
    } else if (stage === "normalize") {
      copy.sort((a, b) => b.score - a.score);
    }
    return copy;
  }, [nodes, stage, lite]);

  const focus = nodes.find((n) => n.id === selectedId) ?? null;

  return (
    <div
      className={cn("relative h-full min-h-[420px] overflow-hidden bg-black", className)}
      onClick={() => onSelect(null)}
    >
      <div className="pointer-events-none absolute inset-0 mesh-bg opacity-70" />

      <div className="relative z-10 flex h-full flex-col gap-4 p-4 sm:p-5">
        <div className="flex items-center justify-between gap-3">
          <p className="meta text-accent">{stage === "idle" ? "Ожидание" : stage}</p>
          <div className="min-w-[140px]">
            <div className="mb-1 flex justify-between text-[10px] text-mute">
              <span>бюджет</span>
              <span className="num text-paper">{Math.round(ratio * 100)}%</span>
            </div>
            <div className="h-1.5 overflow-hidden rounded-md bg-panel-2">
              <div
                className="h-full rounded-md bg-accent transition-[width] duration-700 ease-out"
                style={{ width: `${ratio * 100}%` }}
              />
            </div>
          </div>
        </div>

        <div
          className={cn(
            "grid flex-1 content-start gap-2.5 overflow-auto pr-1",
            lite
              ? "grid-cols-2 sm:grid-cols-3 lg:grid-cols-4"
              : "grid-cols-2 sm:grid-cols-3 xl:grid-cols-4",
          )}
        >
          {ordered.map((node) => {
            const active = selectedId === node.id;
            return (
              <button
                key={node.id}
                type="button"
                onClick={(e) => {
                  e.stopPropagation();
                  onSelect(active ? null : node.id);
                }}
                className={cn(
                  "rounded-xl border px-3 py-3 text-left transition-[transform,border-color,background-color,opacity,box-shadow] duration-500 ease-out hover:-translate-y-0.5",
                  tone(node, stage),
                  active && "ring-2 ring-signal/45",
                )}
              >
                <div className="flex items-center justify-between gap-2">
                  <p className="font-mono text-[10px] tracking-wider uppercase opacity-80">
                    {node.id}
                  </p>
                  {node.selected ? (
                    <span className="rounded-md bg-signal/20 px-1.5 py-0.5 font-mono text-[9px] tracking-wide text-signal uppercase">
                      ok
                    </span>
                  ) : null}
                </div>
                <p className="mt-1 line-clamp-2 text-[13px] font-semibold text-paper">
                  {node.name || node.id}
                </p>
                <div className="mt-2 flex items-center justify-between gap-2 text-[11px] opacity-85">
                  <span className="num">{node.score.toFixed(2)}</span>
                  <span className="num">{(node.budget / 1_000_000).toFixed(1)} млн</span>
                </div>
              </button>
            );
          })}
        </div>

        <AnimatePresence>
          {focus && !lite && (
            <motion.div
              key={focus.id}
              initial={{ opacity: 0, y: 8 }}
              animate={{ opacity: 1, y: 0 }}
              exit={{ opacity: 0, y: 6 }}
              transition={{ duration: 0.22, ease: easeOutExpo }}
              className="glass rounded-xl px-4 py-3 shadow-elev"
              onClick={(e) => e.stopPropagation()}
            >
              <p className="font-display text-lg text-paper">{focus.name || focus.id}</p>
              <p className="mt-1 text-[12px] text-mute">
                {focus.department || "инициатива"} · балл {focus.score.toFixed(2)}
                {focus.selected
                  ? " · в наборе"
                  : focus.rejectReason
                    ? ` · ${focus.rejectReason}`
                    : ""}
              </p>
            </motion.div>
          )}
        </AnimatePresence>
      </div>
    </div>
  );
}
