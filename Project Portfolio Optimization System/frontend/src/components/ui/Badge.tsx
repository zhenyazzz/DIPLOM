import { cn } from "../../lib/cn";
import type { ProjectStatus } from "../../data/portfolio";

const tone: Record<ProjectStatus, string> = {
  DRAFT: "bg-panel-2 text-mute border-hairline",
  SUBMITTED: "bg-amber/15 text-amber border-amber/25",
  SCORED: "bg-signal/15 text-signal border-signal/25",
  SELECTED: "bg-accent-soft text-accent border-accent/30",
  REJECTED: "bg-reject/10 text-reject border-reject/25",
};

export function StatusBadge({ status, label }: { status: ProjectStatus; label: string }) {
  return (
    <span
      className={cn(
        "inline-flex h-6 items-center rounded-full border-[length:var(--theme-border-width)] px-2.5 text-[11px] font-medium tracking-[0.02em]",
        tone[status],
      )}
    >
      {label}
    </span>
  );
}
