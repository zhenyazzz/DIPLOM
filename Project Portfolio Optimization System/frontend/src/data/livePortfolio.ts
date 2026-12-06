import type { PortfolioProject } from "./portfolio";
import { api, graphql } from "../lib/api";

type ProjectRow = {
  id: string;
  code: string;
  title: string;
  status: string;
  requestedBudget: string;
  department: { name: string };
  initiator?: { displayName: string } | null;
};

type Contribution = { raw?: number | string | null };
type ScoreRow = {
  projectId: string;
  totalScore: number | string;
  criterionContributions?: Record<string, Contribution> | null;
};

const CANDIDATES = `
  query OptimizationCandidates {
    projects(filter: { statuses: [APPROVED_FOR_PORTFOLIO] }) {
      id code title status requestedBudget
      department { name }
      initiator { displayName }
    }
  }
`;

function num(value: number | string | null | undefined) {
  const n = typeof value === "number" ? value : Number(value);
  return Number.isFinite(n) ? n : 0;
}

function raw(score: ScoreRow | undefined, code: string) {
  return num(score?.criterionContributions?.[code]?.raw);
}

/** Утверждённые инициативы реестра вместе с текущим баллом SAW. */
export async function loadOptimizationProjects(): Promise<PortfolioProject[]> {
  const [cards, scores] = await Promise.all([
    graphql<{ projects: ProjectRow[] }>(CANDIDATES),
    api<ScoreRow[]>("/api/v1/scores?currentOnly=true"),
  ]);
  const byProject = new Map(scores.map((row) => [row.projectId, row]));
  return cards.projects
    .map((project) => {
      const score = byProject.get(project.id);
      const budget = num(project.requestedBudget);
      return {
        id: project.id,
        name: project.title,
        department: project.department.name,
        owner: project.initiator?.displayName ?? "",
        budget,
        npv: raw(score, "NPV"),
        score: num(score?.totalScore),
        dependsOn: [],
        status: "SCORED" as const,
        criteria: {
          strategy: raw(score, "STRATEGIC_FIT"),
          risk: raw(score, "RISK"),
          readiness: raw(score, "READINESS"),
        },
      };
    })
    .filter((project) => project.budget > 0)
    .sort((a, b) => a.name.localeCompare(b.name, "ru"));
}
