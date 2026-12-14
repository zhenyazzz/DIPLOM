import { useCallback, useEffect, useMemo, useState } from "react";
import { RefreshCw } from "lucide-react";
import { motion } from "motion/react";
import { useAuth } from "../auth/AuthContext";
import { Button } from "../components/ui/Button";
import { ModelAdmin } from "../components/scoring/ModelAdmin";
import { ScoreRanking, type RankedScore } from "../components/scoring/ScoreRanking";
import { graphql } from "../lib/api";
import { humanError } from "../lib/errors";
import { fadeUp, staggerContainer } from "../lib/motion";
import { formatScore } from "../data/portfolio";
import { money } from "../lib/status";
import {
  activeScoringModel,
  asNum,
  asScore,
  calculateScores,
  criterionLabel,
  listScores,
  listScoringModels,
  type ProjectScore,
  type ScoringModel,
} from "../lib/scoring";

type ProjectRow = {
  id: string;
  code: string;
  title: string;
  status: string;
  department: { name: string };
};

/** Рейтинг только по утверждённым в портфель инициативам. */
const RANKED_STATUSES = new Set(["APPROVED_FOR_PORTFOLIO"]);

const PROJECTS = `
  query ScoreProjects {
    projects {
      id code title status
      department { name }
    }
  }
`;

const CRITERION_ORDER = ["STRATEGIC_FIT", "NPV", "RISK", "READINESS"] as const;

type RankedDetail = RankedScore & {
  code: string;
  contributions: Record<string, { raw: number; contribution: number; weight: number }>;
  calculatedAt?: string;
};

function contributionOf(score: ProjectScore, code: string) {
  const item = score.criterionContributions?.[code];
  return {
    raw: asNum(item?.raw),
    contribution: asScore(item?.contribution),
    weight: asNum(item?.weight),
  };
}

export function ScoringPage() {
  const { user } = useAuth();
  const canManage =
    user?.role === "EXPERT_ANALYST" || user?.role === "DECISION_MAKER" || user?.role === "ADMIN";
  const [scores, setScores] = useState<RankedDetail[]>([]);
  const [loading, setLoading] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [model, setModel] = useState<ScoringModel | null>(null);

  const load = useCallback(async () => {
    const [rows, cards, models] = await Promise.all([
      listScores(true),
      graphql<{ projects: ProjectRow[] }>(PROJECTS),
      listScoringModels(),
    ]);
    const active = activeScoringModel(models);
    setModel(active);
    const byId = new Map(cards.projects.map((project) => [project.id, project]));
    setScores(
      rows
        .flatMap((row) => {
          const project = byId.get(row.projectId);
          // Только живые карточки реестра в статусах после экспертизы — без сирот и черновиков.
          if (!project || !RANKED_STATUSES.has(project.status)) return [];
          const contributions = Object.fromEntries(
            CRITERION_ORDER.map((code) => [code, contributionOf(row, code)]),
          );
          return [
            {
              projectId: row.projectId,
              code: project.code,
              name: project.title,
              department: project.department.name,
              totalScore: asScore(row.totalScore),
              contributions,
              calculatedAt: row.calculatedAt,
            },
          ];
        })
        .sort((a, b) => b.totalScore - a.totalScore || a.name.localeCompare(b.name, "ru")),
    );
  }, []);

  useEffect(() => {
    load().catch((err) => setError(humanError(err, "Не удалось загрузить оценки")));
  }, [load]);

  async function recalculate() {
    if (loading || !model) return;
    setLoading(true);
    setError(null);
    try {
      await calculateScores(model.id);
      await load();
    } catch (err) {
      setError(humanError(err, "Не удалось пересчитать оценки"));
    } finally {
      setLoading(false);
    }
  }

  const leader = scores[0];
  const weightHint = useMemo(() => {
    if (!model?.weights?.length) return null;
    return [...model.weights]
      .sort((a, b) => a.sortOrder - b.sortOrder)
      .map((weight) => {
        const label = criterionLabel(weight.criterionCode, weight.criterionName);
        return `${label} ${(asNum(weight.weight) * 100).toFixed(0)}%`;
      })
      .join(" · ");
  }, [model]);

  return (
    <motion.div variants={staggerContainer} initial="hidden" animate="show" className="mx-auto max-w-5xl">
      <motion.div
        variants={fadeUp}
        className="mb-7 flex flex-wrap items-end justify-between gap-4 border-b border-hairline pb-6"
      >
        <div>
          <p className="meta mb-3">Оценки · текущий расчёт</p>
          <h1 className="font-display text-4xl text-paper sm:text-5xl">Рейтинг проектов</h1>
          <p className="mt-2 max-w-xl text-[15px] text-mute">
            В рейтинге только утверждённые в портфель инициативы. Балл считается по оценкам эксперта и
            финансовому эффекту.
          </p>
          {weightHint && <p className="mt-2 text-[12px] text-mute">{model?.name}: {weightHint}</p>}
        </div>
        <Button onClick={recalculate} disabled={loading || !model} data-cursor-label="Пересчитать">
          <RefreshCw size={14} className={loading ? "animate-spin" : undefined} />
          Пересчитать
        </Button>
      </motion.div>

      <motion.section
        variants={fadeUp}
        className="rounded-xl border border-hairline bg-panel px-4 py-5 sm:px-6"
      >
        <div className="mb-4 flex items-baseline justify-between gap-3">
          <p className="meta">Порядок по баллу</p>
          {leader && (
            <p className="text-[13px] text-dim">
              Лидер – <span className="text-paper">{leader.name}</span>
            </p>
          )}
        </div>
        {error && <p className="mb-3 text-[13px] text-reject">{error}</p>}
        {scores.length === 0 && !error ? (
          <p className="text-[14px] text-mute">
            Пока нет утверждённых в портфель инициатив с баллом. Утвердите кандидатов в реестре и
            нажмите «Пересчитать».
          </p>
        ) : (
          <ScoreRanking scores={scores} loading={loading} />
        )}
      </motion.section>

      {canManage && (
        <motion.section variants={fadeUp} className="mt-5 rounded-xl border border-hairline bg-panel px-4 py-5 sm:px-6">
          <ModelAdmin onChanged={load} />
        </motion.section>
      )}

      {scores.length > 0 && (
        <motion.section variants={fadeUp} className="mt-5 overflow-hidden rounded-xl border border-hairline bg-panel">
          <div className="border-b border-hairline px-4 py-3 sm:px-5">
            <p className="meta">По критериям</p>
            <p className="mt-1 text-[13px] text-mute">
              Как каждый критерий повлиял на итоговый балл проекта
            </p>
          </div>
          <div className="overflow-x-auto">
            <table className="w-full min-w-[720px] text-left text-[13px]">
              <thead className="border-b border-hairline text-mute">
                <tr>
                  <th className="px-4 py-3 font-medium">Проект</th>
                  {CRITERION_ORDER.map((code) => (
                    <th key={code} className="px-3 py-3 font-medium">
                      {criterionLabel(code)}
                    </th>
                  ))}
                  <th className="px-4 py-3 font-medium">Балл</th>
                </tr>
              </thead>
              <tbody>
                {scores.map((row) => (
                  <tr key={row.projectId} className="border-b border-hairline last:border-0">
                    <td className="px-4 py-3">
                      <p className="text-paper">{row.name}</p>
                      <p className="text-[11px] text-mute">{row.department}</p>
                    </td>
                    {CRITERION_ORDER.map((code) => {
                      const item = row.contributions[code];
                      const rawLabel =
                        code === "NPV" ? money(item.raw) : String(Math.round(item.raw * 1000) / 1000);
                      return (
                        <td key={code} className="px-3 py-3 align-top text-dim">
                          <p className="text-paper">{rawLabel}</p>
                          <p className="text-[11px] text-mute">
                            в балле {formatScore(item.contribution)}
                          </p>
                        </td>
                      );
                    })}
                    <td className="px-4 py-3 font-medium text-paper">{formatScore(row.totalScore)}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        </motion.section>
      )}
    </motion.div>
  );
}
