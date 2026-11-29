import { useMemo, useState } from "react";
import { RefreshCw } from "lucide-react";
import { motion } from "motion/react";
import { Button } from "../components/ui/Button";
import { ScoreRanking, type RankedScore } from "../components/scoring/ScoreRanking";
import { portfolioProjects } from "../data/portfolio";
import { scoreProjectsSaw } from "../lib/saw";
import { fadeUp, staggerContainer } from "../lib/motion";

const DEMO_COUNT = 6;

function rankProjects(): RankedScore[] {
  const slice = portfolioProjects.slice(0, DEMO_COUNT);
  const saw = scoreProjectsSaw(slice);
  return slice.map((project) => ({
    projectId: project.id,
    name: project.name,
    department: project.department,
    totalScore: Math.round((saw.get(project.id) ?? 0) * 1000) / 1000,
  }));
}

export function ScoringPage() {
  const ranked = useMemo(() => rankProjects(), []);
  const [scores, setScores] = useState(ranked);
  const [loading, setLoading] = useState(false);

  async function recalculate() {
    if (loading) return;
    setLoading(true);
    await new Promise((resolve) => window.setTimeout(resolve, 450));
    setScores(rankProjects());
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
            Min-max нормализация и веса SAW_BASE (стратегия, NPV, риск↓, готовность). При тех же
            оценках пересчёт даёт тот же totalScore.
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
