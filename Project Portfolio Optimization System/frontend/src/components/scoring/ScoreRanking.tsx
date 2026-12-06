import { LayoutGroup, motion } from "motion/react";
import { cn } from "../../lib/cn";
import { formatScore } from "../../data/portfolio";
import { springSoft } from "../../lib/motion";

export type RankedScore = {
  projectId: string;
  code?: string;
  name: string;
  department: string;
  totalScore: number;
};

type Props = {
  scores: RankedScore[];
  loading: boolean;
};

export function ScoreRanking({ scores, loading }: Props) {
  const ordered = [...scores].sort(
    (a, b) => b.totalScore - a.totalScore || a.name.localeCompare(b.name, "ru"),
  );

  return (
    <LayoutGroup id="score-ranking">
      <div className="flex h-[360px] items-end gap-2 sm:gap-3">
        {ordered.map((row, index) => {
          const height = 48 + row.totalScore * 230;
          return (
            <motion.div
              key={row.projectId}
              layout="position"
              transition={springSoft}
              className="flex h-full min-w-0 flex-1 flex-col items-center justify-end"
            >
              <motion.p
                layout="position"
                className="num mb-2 text-[12px] text-paper"
              >
                {formatScore(row.totalScore)}
              </motion.p>
              <motion.div
                className={cn(
                  "w-full max-w-16 rounded-t-md bg-accent",
                  index === 0 && "bg-signal",
                )}
                initial={false}
                animate={{
                  height,
                  opacity: loading ? [0.35, 1, 0.35] : 1,
                }}
                transition={{
                  height: springSoft,
                  opacity: loading
                    ? { duration: 0.7, repeat: Infinity, ease: "easeInOut" }
                    : { duration: 0.2 },
                }}
              />
              <p className="mt-2 line-clamp-2 h-8 w-full text-center text-[11px] leading-tight text-mute">
                {row.name}
              </p>
              <p className="mt-0.5 hidden truncate text-[10px] text-mute sm:block">
                {row.department}
              </p>
            </motion.div>
          );
        })}
      </div>
    </LayoutGroup>
  );
}
