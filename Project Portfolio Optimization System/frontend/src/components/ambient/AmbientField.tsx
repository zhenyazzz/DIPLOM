import { useEffect, useRef } from "react";
import { cn } from "../../lib/cn";

type Floater = {
  id: string;
  top: string;
  left: string;
  rotate: number;
  phase: number;
  speed: number;
  ampX: number;
  ampY: number;
  kind: "metric" | "status" | "list" | "spark" | "chip" | "budget" | "risk" | "tag";
};

const PANELS: Floater[] = [
  { id: "metric", top: "8%", left: "6%", rotate: -6, phase: 0.3, speed: 0.4, ampX: 10, ampY: 16, kind: "metric" },
  { id: "status", top: "10%", left: "72%", rotate: 4, phase: 1.1, speed: 0.42, ampX: 9, ampY: 14, kind: "status" },
  { id: "tag", top: "22%", left: "38%", rotate: -3, phase: 2.0, speed: 0.48, ampX: 8, ampY: 12, kind: "tag" },
  { id: "list", top: "36%", left: "8%", rotate: 3, phase: 0.7, speed: 0.36, ampX: 9, ampY: 15, kind: "list" },
  { id: "spark", top: "40%", left: "78%", rotate: -4, phase: 1.6, speed: 0.4, ampX: 11, ampY: 17, kind: "spark" },
  { id: "budget", top: "58%", left: "4%", rotate: 5, phase: 2.4, speed: 0.34, ampX: 8, ampY: 13, kind: "budget" },
  { id: "risk", top: "62%", left: "70%", rotate: -3, phase: 0.2, speed: 0.44, ampX: 9, ampY: 14, kind: "risk" },
  { id: "chip", top: "78%", left: "42%", rotate: 4, phase: 1.4, speed: 0.46, ampX: 7, ampY: 12, kind: "chip" },
];

const LITE = ["metric", "status", "list", "spark", "budget", "chip"];

function PanelBody({ kind }: { kind: Floater["kind"] }) {
  if (kind === "metric") {
    return (
      <div className="w-[168px] rounded-xl border border-hairline bg-panel p-3.5 shadow-elev">
        <p className="meta text-accent">NPV</p>
        <p className="mt-1 font-display text-[26px] leading-none text-paper">+12.4%</p>
        <div className="mt-3 h-1.5 overflow-hidden rounded-md bg-panel-2">
          <div className="h-full w-[72%] rounded-md bg-accent" />
        </div>
      </div>
    );
  }

  if (kind === "status") {
    return (
      <div className="rounded-xl border border-accent/30 bg-accent-soft px-3.5 py-2.5 shadow-card">
        <p className="text-[13px] font-semibold text-accent">Набор найден</p>
        <p className="mt-0.5 font-mono text-[10px] text-mute">7 проектов · 68%</p>
      </div>
    );
  }

  if (kind === "list") {
    return (
      <div className="w-[200px] rounded-xl border border-hairline bg-panel p-3.5 shadow-elev">
        <p className="meta mb-2">В наборе</p>
        {["CRM Core", "Data Lake", "Risk Hub"].map((title, i) => (
          <div
            key={title}
            className="flex items-center justify-between border-t border-hairline py-1.5 text-[12px] first:border-t-0"
          >
            <span className="text-paper">{title}</span>
            <span className="num text-accent">{(0.91 - i * 0.07).toFixed(2)}</span>
          </div>
        ))}
      </div>
    );
  }

  if (kind === "spark") {
    return (
      <div className="w-[160px] rounded-xl border border-hairline bg-panel p-3.5 shadow-elev">
        <p className="meta mb-2">Эффект</p>
        <svg viewBox="0 0 120 36" className="h-9 w-full text-accent" aria-hidden>
          <path
            d="M0 28 C20 28 18 8 36 12 C54 16 52 4 72 8 C92 12 96 24 120 6"
            fill="none"
            stroke="currentColor"
            strokeWidth="2.2"
            strokeLinecap="round"
          />
        </svg>
      </div>
    );
  }

  if (kind === "budget") {
    return (
      <div className="w-[172px] rounded-xl border border-hairline bg-panel p-3.5 shadow-elev">
        <p className="meta">Бюджет</p>
        <p className="mt-1 font-display text-[22px] text-paper">42.8 / 60</p>
        <div className="mt-2.5 grid grid-cols-5 gap-1">
          {[1, 1, 1, 1, 0.4].map((v, i) => (
            <div
              key={i}
              className="h-7 origin-bottom rounded-md bg-accent/70"
              style={{ transform: `scaleY(${v})` }}
            />
          ))}
        </div>
      </div>
    );
  }

  if (kind === "risk") {
    return (
      <div className="w-[158px] rounded-xl border border-signal/30 bg-signal/10 p-3.5 shadow-card">
        <p className="meta text-signal">Риск</p>
        <p className="mt-1 text-[14px] font-semibold text-paper">низкий · 0.18</p>
      </div>
    );
  }

  if (kind === "tag") {
    return (
      <div className="rounded-lg border border-hairline bg-panel px-3 py-1.5 shadow-card">
        <p className="font-mono text-[10px] tracking-[0.1em] text-mute uppercase">комитет · live</p>
      </div>
    );
  }

  return (
    <div className="rounded-lg border border-accent/30 bg-accent-soft px-3 py-1.5 shadow-card">
      <p className="font-mono text-[10px] tracking-[0.1em] text-accent uppercase">аудит · ok</p>
    </div>
  );
}

export function AmbientField({ className, dense }: { className?: string; dense?: boolean }) {
  const items = dense ? PANELS : PANELS.filter((p) => LITE.includes(p.id));
  const nodeRefs = useRef<Record<string, HTMLDivElement | null>>({});

  useEffect(() => {
    let raf = 0;
    const started = performance.now();
    const active = dense ? PANELS : PANELS.filter((p) => LITE.includes(p.id));

    const tick = (now: number) => {
      const t = (now - started) / 1000;
      for (const item of active) {
        const el = nodeRefs.current[item.id];
        if (!el) continue;
        const x = Math.sin(t * item.speed + item.phase) * item.ampX;
        const y = Math.cos(t * item.speed * 0.9 + item.phase) * item.ampY;
        el.style.transform = `translate3d(${x}px, ${y}px, 0) rotate(${item.rotate}deg)`;
      }
      raf = requestAnimationFrame(tick);
    };

    raf = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(raf);
  }, [dense]);

  return (
    <div className={cn("pointer-events-none absolute inset-0 overflow-hidden", className)} aria-hidden>
      <div className="absolute inset-0 mesh-bg" />
      {items.map((item) => (
        <div
          key={item.id}
          className="absolute will-change-transform"
          style={{ top: item.top, left: item.left }}
          ref={(el) => {
            nodeRefs.current[item.id] = el;
          }}
        >
          <PanelBody kind={item.kind} />
        </div>
      ))}
    </div>
  );
}
