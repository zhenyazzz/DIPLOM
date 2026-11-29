import { useMemo, useState } from "react";
import { RefreshCw } from "lucide-react";
import { motion } from "motion/react";
import { Button } from "../components/ui/Button";
import { ScoreRanking, type RankedScore } from "../components/scoring/ScoreRanking";
import { portfolioProjects } from "../data/portfolio";
import { fadeUp, staggerContainer } from "../lib/motion";

const DEMO_COUNT = 6;

function demoScores(): RankedScore[] {
  return portfolioProjects.slice(0, DEMO_COUNT).map((project) => ({
    projectId: project.id,
    name: project.name,
    department: project.department,
    totalScore: project.score,
  }));
}

function nextScores(rows: RankedScore[], tick: number): RankedScore[] {
  return rows.map((row, index) => {
    const base = portfolioProjects.find((project) => project.id === row.projectId)?.score ?? row.totalScore;
    const wave = Math.sin(tick * 1.35 + index * 0.9) * 0.24;
    const totalScore = Math.round(Math.min(0.98, Math.max(0.18, base + wave)) * 1000) / 1000;
    return { ...row, totalScore };
  });
}

export function ScoringPage() {
  const initial = useMemo(() => demoScores(), []);
  const [scores, setScores] = useState(initial);
  const [loading, setLoading] = useState(false);
  const [tick, setTick] = useState(0);

  async function recalculate() {
    if (loading) return;
    const nextTick = tick + 1;
    setLoading(true);
    setTick(nextTick);
    await new Promise((resolve) => window.setTimeout(resolve, 850));
    setScores((current) => nextScores(current, nextTick));
    setLoading(false);
  }

  const leader = [...scores].sort((a, b) => b.totalScore - a.totalScore)[0];

  return (
    <motion.div variants={staggerContainer} initial="hidden" animate="show" className="mx-auto max-w-5xl">
      <motion.div
        variants={fadeUp}
        className="mb-7 flex flex-wrap items-end justify-between gap-4 border-b border-hairline pb-6"
      >
        <div>
          <p className="meta mb-3">SAW · текущий расчёт</p>
          <h1 className="font-display text-4xl text-paper sm:text-5xl">Рейтинг проектов</h1>
          <p className="mt-2 max-w-xl text-[15px] text-mute">
            Высота столбца – итоговый балл. После пересчёта столбцы меняют высоту и встают по новому totalScore.
          </p>
        </div>
        <Button onClick={recalculate} disabled={loading} data-cursor-label="Пересчитать">
          <RefreshCw size={14} className={loading ? "animate-spin" : undefined} />
          Пересчитать
        </Button>
      </motion.div>

      <motion.section
        variants={fadeUp}
        className="rounded-xl border border-hairline bg-panel px-4 py-5 sm:px-6"
      >
        <div className="mb-4 flex items-baseline justify-between gap-3">
          <p className="meta">Порядок по totalScore</p>
          {leader && (
            <p className="text-[13px] text-dim">
              Лидер – <span className="text-paper">{leader.name}</span>
            </p>
          )}
        </div>
        <ScoreRanking scores={scores} loading={loading} />
      </motion.section>
    </motion.div>
  );
}
