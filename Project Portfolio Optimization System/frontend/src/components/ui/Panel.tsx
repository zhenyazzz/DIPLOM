import type { ReactNode } from "react";
import { motion, type HTMLMotionProps } from "motion/react";
import { cn } from "../../lib/cn";
import { panelReveal } from "../../lib/motion";

type Props = HTMLMotionProps<"section"> & {
  children: ReactNode;
  elev?: boolean;
  glass?: boolean;
};

export function Panel({ children, className, elev, glass, ...props }: Props) {
  return (
    <motion.section
      variants={panelReveal}
      className={cn(
        "overflow-hidden rounded-xl border border-hairline",
        glass ? "glass" : elev ? "panel-depth-elev bg-panel" : "panel-depth bg-panel",
        className,
      )}
      {...props}
    >
      {children}
    </motion.section>
  );
}

export function PageHeader({
  eyebrow,
  title,
  description,
  actions,
}: {
  eyebrow?: string;
  title: string;
  description?: string;
  actions?: ReactNode;
}) {
  return (
    <div className="flex flex-wrap items-end justify-between gap-4 border-b border-hairline pb-5">
      <div className="min-w-0 max-w-2xl">
        {eyebrow ? <p className="meta mb-2 text-accent">{eyebrow}</p> : null}
        <h1 className="font-display text-3xl text-paper sm:text-4xl">{title}</h1>
        {description ? (
          <p className="mt-2 max-w-xl text-[15px] leading-relaxed text-mute">{description}</p>
        ) : null}
      </div>
      {actions ? <div className="flex flex-wrap items-center gap-2">{actions}</div> : null}
    </div>
  );
}

export function MetricStrip({
  items,
}: {
  items: { label: string; value: string; hint?: string }[];
}) {
  return (
    <div className="grid grid-cols-2 overflow-hidden rounded-xl border border-hairline bg-panel shadow-card sm:grid-cols-4">
      {items.map((item, index) => (
        <div
          key={item.label}
          className={cn(
            "relative px-4 py-3.5",
            index < items.length - 1 && "border-r border-hairline",
          )}
        >
          <p className="meta">{item.label}</p>
          <p className="num mt-2 text-lg text-paper">{item.value}</p>
          {item.hint ? <p className="mt-1 text-[11px] text-mute">{item.hint}</p> : null}
        </div>
      ))}
    </div>
  );
}
