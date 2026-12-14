import { useEffect, useMemo, useRef, useState } from "react";
import { Link, Navigate, useNavigate } from "react-router-dom";
import { useAuth } from "../auth/AuthContext";
import { ArrowUpRight, Sparkles, Zap } from "lucide-react";
import { AnimatePresence, motion, useScroll, useTransform } from "motion/react";
import { AmbientField } from "../components/ambient/AmbientField";
import { RevealOnScroll } from "../components/motion/RevealOnScroll";
import { Button } from "../components/ui/Button";
import { ThemeToggle } from "../components/ui/ThemeToggle";
import { PortfolioScene } from "../components/viz/PortfolioScene";
import {
  BUDGET_CAP,
  STAGE_META,
  backdropNodes,
  runLocalOptimization,
  type SimNode,
  type SimStage,
} from "../data/portfolio";
import { blurIn, easeOutExpo, fadeUp, numberTick, staggerContainer } from "../lib/motion";
import { cn } from "../lib/cn";

const BACKDROP = backdropNodes(18);

const DEMO_STAGES: Exclude<SimStage, "idle" | "done">[] = [
  "normalize",
  "knapsack",
  "dependencies",
  "final",
];

const MARQUEE = [
  "оценка",
  "бюджет",
  "зависимости",
  "NPV",
  "комитет",
  "аудит",
  "сценарий",
  "портфель",
];

const LOOP_MS = 18000;
const STAGE_WEIGHTS = [0.24, 0.4, 0.24, 0.12];

function stageAt(progress: number) {
  const clamped = Math.min(0.999, Math.max(0, progress));
  let acc = 0;
  for (let i = 0; i < STAGE_WEIGHTS.length; i += 1) {
    const next = acc + STAGE_WEIGHTS[i];
    if (clamped < next || i === STAGE_WEIGHTS.length - 1) {
      return {
        stage: DEMO_STAGES[i],
        stageIndex: i,
        local: Math.min(1, (clamped - acc) / STAGE_WEIGHTS[i]),
        progress: clamped,
      };
    }
    acc = next;
  }
  return {
    stage: DEMO_STAGES[0],
    stageIndex: 0,
    local: 0,
    progress: clamped,
  };
}

function buildFrame(progress: number, optimized: SimNode[]) {
  const { stage, stageIndex, local, progress: clamped } = stageAt(progress);
  const ranked = [...BACKDROP].sort((a, b) => b.score - a.score);
  const winners = optimized.filter((n) => n.selected).sort((a, b) => b.score - a.score);
  const losers = optimized.filter((n) => !n.selected);

  const nodes: SimNode[] = BACKDROP.map((p) => {
    const opt = optimized.find((n) => n.id === p.id);
    const selectedFinal = Boolean(opt?.selected);
    const rank = ranked.findIndex((n) => n.id === p.id);
    const winRank = winners.findIndex((n) => n.id === p.id);

    if (stage === "normalize") {
      const revealed = Math.floor(local * (ranked.length + 1));
      return { ...p, evaluated: rank < revealed, selected: false };
    }

    if (stage === "knapsack") {
      const take = Math.floor(local * (winners.length + 1));
      const inSet = selectedFinal && winRank >= 0 && winRank < take;
      const rejectReady = local > 0.55 && !selectedFinal;
      return {
        ...p,
        evaluated: true,
        selected: inSet,
        rejectReason: rejectReady ? "бюджет" : undefined,
      };
    }

    if (stage === "dependencies") {
      const cut = Math.floor(local * (losers.length + 1));
      const loserRank = losers.findIndex((n) => n.id === p.id);
      const markedOut = !selectedFinal && loserRank >= 0 && loserRank < cut;
      return {
        ...p,
        evaluated: true,
        selected: selectedFinal,
        rejectReason: markedOut
          ? opt?.rejectReason ?? "зависимость"
          : selectedFinal
            ? undefined
            : local > 0.85
              ? opt?.rejectReason ?? "зависимость"
              : undefined,
      };
    }

    return {
      ...p,
      evaluated: true,
      selected: selectedFinal,
      rejectReason: selectedFinal ? undefined : opt?.rejectReason ?? "вне портфеля",
    };
  });

  const picked = nodes.filter((n) => n.selected);
  return {
    stage,
    stageIndex,
    meta: STAGE_META[stage],
    nodes,
    selectedCount: picked.length,
    budgetUsed: picked.reduce((s, n) => s + n.budget, 0),
    scoreSum: picked.reduce((s, n) => s + n.score, 0),
    progress: clamped,
  };
}

function useLoopDemo() {
  const result = useMemo(() => runLocalOptimization(BACKDROP, BUDGET_CAP), []);
  const [progress, setProgress] = useState(0);

  useEffect(() => {
    let timer = 0;
    const started = performance.now();

    const tick = () => {
      const t = ((performance.now() - started) % LOOP_MS) / LOOP_MS;
      setProgress(Math.round(t * 100) / 100);
      timer = window.setTimeout(tick, 90);
    };

    timer = window.setTimeout(tick, 90);
    return () => window.clearTimeout(timer);
  }, []);

  return buildFrame(progress, result.nodes);
}

function formatBudget(v: number) {
  return `${(v / 1_000_000).toFixed(1)} млн`;
}

export function LandingPage() {
  const { user, loading } = useAuth();
  const navigate = useNavigate();
  const heroRef = useRef<HTMLElement>(null);
  const demoRef = useRef<HTMLElement>(null);
  const frame = useLoopDemo();

  const { scrollYProgress: heroProgress } = useScroll({
    target: heroRef,
    offset: ["start start", "end start"],
  });
  const copyY = useTransform(heroProgress, [0, 1], [0, 36]);
  const copyOpacity = useTransform(heroProgress, [0, 0.8], [1, 0.2]);

  if (loading) {
    return (
      <div className="mesh-bg flex min-h-svh items-center justify-center">
        <p className="text-[14px] font-medium text-mute">Загрузка…</p>
      </div>
    );
  }

  if (user) return <Navigate to="/projects" replace />;

  return (
    <div className="bg-black text-paper">
      <section ref={heroRef} className="relative min-h-svh overflow-hidden bg-black">
        <div className="pointer-events-none absolute inset-0 overflow-hidden">
          <AmbientField dense />
        </div>
        <div className="pointer-events-none absolute inset-y-0 left-0 w-[44%] bg-gradient-to-r from-black via-black/80 to-transparent lg:w-[40%]" />
        <div className="pointer-events-none absolute inset-x-0 bottom-0 h-24 bg-gradient-to-t from-black to-transparent" />

        <motion.header
          className="relative z-20 mx-auto flex h-16 max-w-[1280px] items-center justify-between gap-4 px-5 lg:px-8"
          initial={{ opacity: 0, y: -10 }}
          animate={{ opacity: 1, y: 0 }}
          transition={{ duration: 0.45, ease: easeOutExpo }}
        >
          <Link to="/" className="flex items-center gap-3">
            <span className="grid size-8 place-items-center rounded-md bg-accent text-[13px] font-semibold text-accent-ink">
              P
            </span>
            <span className="font-display text-[20px] text-paper">PORTFEL</span>
          </Link>
          <div className="flex items-center gap-2 sm:gap-3">
            <ThemeToggle />
            <Button
              variant="ghost"
              className="h-11 px-3"
              data-cursor-label="Войти"
              onClick={() => navigate("/login")}
            >
              Войти
            </Button>
            <Button
              className="h-11 px-5"
              data-cursor-label="Регистрация"
              onClick={() => navigate("/register")}
            >
              Регистрация
            </Button>
          </div>
        </motion.header>

        <motion.div
          className="relative z-10 mx-auto flex min-h-[calc(100svh-4rem)] max-w-[1280px] items-end px-5 pb-16 lg:items-center lg:px-8 lg:pb-24"
          style={{ y: copyY, opacity: copyOpacity }}
        >
          <motion.div
            className="relative z-10 max-w-[34rem]"
            variants={staggerContainer}
            initial="hidden"
            animate="show"
          >
            <motion.div
              variants={fadeUp}
              className="mb-6 inline-flex items-center gap-2 rounded-xl border border-accent/30 bg-accent/10 px-3 py-1.5"
            >
              <Sparkles size={14} className="text-accent" />
              <span className="text-[12px] font-semibold text-accent">живой сценарий отбора</span>
            </motion.div>
            <motion.h1
              variants={blurIn}
              className="font-display text-[clamp(4rem,11vw,7.6rem)] leading-[0.86] text-paper"
            >
              PORTFEL
            </motion.h1>
            <motion.p
              variants={fadeUp}
              className="mt-7 max-w-md text-[18px] leading-relaxed text-dim"
            >
              Портфель собирается на глазах: балл, бюджет, связи. Интерфейс дышит — панели
              двигаются, статусы обновляются, решение видно сразу.
            </motion.p>
            <motion.div variants={fadeUp} className="mt-10 flex flex-wrap gap-3">
              <Button data-cursor-label="Начать" onClick={() => navigate("/register")}>
                Начать работу
                <ArrowUpRight size={16} />
              </Button>
              <Button
                variant="line"
                data-cursor-label="Демо"
                onClick={() =>
                  demoRef.current?.scrollIntoView({ behavior: "smooth", block: "start" })
                }
              >
                Смотреть сценарий
              </Button>
            </motion.div>
            <motion.div variants={fadeUp} className="mt-10 flex flex-wrap gap-4 text-[13px] text-mute">
              <span className="inline-flex items-center gap-1.5">
                <Zap size={14} className="text-accent" /> 4 этапа отбора
              </span>
              <span>прозрачные причины отказа</span>
              <span>утверждение в один клик</span>
            </motion.div>
          </motion.div>
        </motion.div>

        <div className="relative z-10 border-t border-hairline bg-black/60 py-3 backdrop-blur-sm">
          <div className="marquee-track flex gap-8 whitespace-nowrap">
            {[...MARQUEE, ...MARQUEE].map((item, i) => (
              <span
                key={`${item}-${i}`}
                className="font-mono text-[12px] tracking-[0.18em] text-mute uppercase"
              >
                {item}
                <span className="ml-8 text-accent">◆</span>
              </span>
            ))}
          </div>
        </div>
      </section>

      <section className="border-t border-hairline">
        <div className="mx-auto grid max-w-[1280px] gap-10 px-5 py-24 lg:grid-cols-2 lg:items-end lg:gap-20 lg:px-8 lg:py-32">
          <RevealOnScroll>
            <p className="meta mb-4 text-accent">Смысл</p>
            <h2 className="font-display text-[clamp(2.4rem,4.5vw,4rem)] leading-[0.98] text-paper">
              Решение комитета, которое ощущается живым
            </h2>
          </RevealOnScroll>
          <RevealOnScroll delay={0.08}>
            <p className="max-w-xl text-[17px] leading-relaxed text-dim">
              Не таблица ради таблицы. PORTFEL показывает ход отбора: кто проходит, кто отваливается
              по бюджету или зависимостям – и почему.
            </p>
          </RevealOnScroll>
        </div>
      </section>

      <section ref={demoRef} className="relative border-t border-hairline bg-black">
        <div className="mx-auto flex min-h-[min(92svh,900px)] max-w-[1280px] flex-col px-5 py-10 lg:px-8 lg:py-14">
          <div className="flex items-end justify-between gap-6">
            <div>
              <p className="meta mb-2 text-accent">Сценарий</p>
              <AnimatePresence mode="wait">
                <motion.h2
                  key={frame.stage}
                  initial={{ opacity: 0, y: 12 }}
                  animate={{ opacity: 1, y: 0 }}
                  exit={{ opacity: 0, y: -8 }}
                  transition={{ duration: 0.28, ease: easeOutExpo }}
                  className="font-display text-[clamp(2rem,4vw,3.2rem)] leading-[1] text-paper"
                >
                  {frame.meta.label}
                </motion.h2>
              </AnimatePresence>
              <p className="mt-2 max-w-lg text-[15px] text-mute">{frame.meta.detail}</p>
            </div>
            <div className="hidden gap-2 sm:flex">
              <MetricChip label="Набор" value={String(frame.selectedCount)} />
              <MetricChip label="Бюджет" value={formatBudget(frame.budgetUsed)} />
              <MetricChip label="Балл" value={frame.scoreSum.toFixed(2)} />
            </div>
          </div>

          <div className="relative mt-6 min-h-0 flex-1 overflow-hidden rounded-2xl border border-hairline shadow-elev">
            <PortfolioScene
              nodes={frame.nodes}
              stage={frame.stage}
              selectedId={null}
              onSelect={() => undefined}
              lite
              budgetUsed={frame.budgetUsed}
              className="h-full min-h-[520px]"
            />
          </div>

          <div className="mt-5">
            <div className="mb-3 flex items-center justify-between">
              <div className="flex gap-3">
                {DEMO_STAGES.map((s, i) => (
                  <span
                    key={s}
                    className={cn(
                      "font-mono text-[11px] tracking-wider transition-colors duration-300",
                      i === frame.stageIndex ? "text-accent" : "text-mute/40",
                    )}
                  >
                    {String(i + 1).padStart(2, "0")}
                  </span>
                ))}
              </div>
              <p className="text-[12px] text-mute">цикл · авто</p>
            </div>
            <div className="h-px overflow-hidden bg-hairline">
              <div
                className="h-full bg-accent transition-[width] duration-100 ease-linear"
                style={{ width: `${frame.progress * 100}%` }}
              />
            </div>
          </div>
        </div>
      </section>

      <section className="border-t border-hairline">
        <div className="mx-auto max-w-[1280px] px-5 py-24 lg:px-8 lg:py-32">
          <RevealOnScroll className="mb-14 max-w-xl">
            <p className="meta mb-4 text-accent">Метод</p>
            <h2 className="font-display text-[clamp(2.4rem,4.5vw,3.6rem)] leading-[0.98] text-paper">
              Три шага до утверждения
            </h2>
          </RevealOnScroll>
          <ol className="grid gap-8 md:grid-cols-3">
            {[
              { n: "01", t: "Оценить", d: "Критерии и веса фиксируются один раз." },
              { n: "02", t: "Ограничить", d: "Бюджет и зависимости задают область выбора." },
              { n: "03", t: "Оптимизировать", d: "Остаётся набор с максимальной ценностью." },
            ].map((item, i) => (
              <RevealOnScroll key={item.n} delay={i * 0.06}>
                <p className="font-mono text-[12px] tracking-[0.16em] text-accent">{item.n}</p>
                <h3 className="mt-4 font-display text-3xl text-paper">{item.t}</h3>
                <p className="mt-3 text-[15px] leading-relaxed text-mute">{item.d}</p>
              </RevealOnScroll>
            ))}
          </ol>
        </div>
      </section>

      <section className="border-t border-hairline stage-rail">
        <div className="mx-auto flex max-w-[1280px] flex-col items-start justify-between gap-8 px-5 py-24 sm:flex-row sm:items-end lg:px-8 lg:py-32">
          <RevealOnScroll>
            <p className="meta mb-4 text-accent">Доступ</p>
            <h2 className="font-display max-w-[14ch] text-[clamp(2.2rem,4vw,3.2rem)] leading-[1] text-paper">
              Откройте пространство команды
            </h2>
          </RevealOnScroll>
          <RevealOnScroll delay={0.08}>
            <div className="flex flex-wrap gap-3">
              <Button data-cursor-label="Регистрация" onClick={() => navigate("/register")}>
                Регистрация
                <ArrowUpRight size={16} />
              </Button>
              <Button variant="line" data-cursor-label="Войти" onClick={() => navigate("/login")}>
                Уже есть аккаунт
              </Button>
            </div>
          </RevealOnScroll>
        </div>
      </section>

      <footer className="border-t border-hairline">
        <div className="mx-auto flex max-w-[1280px] items-center justify-between gap-4 px-5 py-6 lg:px-8">
          <p className="text-[13px] text-mute">PORTFEL</p>
          <p className="font-mono text-[11px] tracking-wider text-mute uppercase">
            portfolio optimization
          </p>
        </div>
      </footer>
    </div>
  );
}

function MetricChip({ label, value }: { label: string; value: string }) {
  return (
    <div className="glass min-w-[96px] rounded-xl px-3 py-2 text-right">
      <p className="meta !text-[10px]">{label}</p>
      <AnimatePresence mode="wait" initial={false}>
        <motion.p key={value} {...numberTick} className="num mt-1 text-[15px] text-paper">
          {value}
        </motion.p>
      </AnimatePresence>
    </div>
  );
}
