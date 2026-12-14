import { api } from "./api";

export type CriterionContribution = {
  raw?: number | string | null;
  normalized?: number | string | null;
  weight?: number | string | null;
  contribution?: number | string | null;
};

export type ProjectScore = {
  id: string;
  projectId: string;
  modelId: string;
  totalScore: number | string;
  criterionContributions?: Record<string, CriterionContribution> | null;
  calculatedAt?: string;
  current?: boolean;
};

export type ScoringModelWeight = {
  criterionId: string;
  criterionCode: string;
  criterionName: string;
  direction: string;
  mandatory?: boolean;
  weight: number | string;
  sortOrder: number;
};

export type ScoringModel = {
  id: string;
  code: string;
  name: string;
  description?: string | null;
  versionNo?: number;
  status: string;
  method?: string;
  missingPolicy?: string;
  weights: ScoringModelWeight[];
};

export type Criterion = {
  id: string;
  code: string;
  name: string;
  description?: string | null;
  valueType: string;
  unit?: string | null;
  direction: string;
  source: string;
  normalizationMethod?: string;
  mandatory?: boolean;
  active: boolean;
  minAllowed?: number | string | null;
  maxAllowed?: number | string | null;
};

export type CriterionWrite = {
  code: string;
  name: string;
  description?: string | null;
  valueType: string;
  unit?: string | null;
  direction: string;
  source?: string;
  normalizationMethod?: string;
  mandatory?: boolean;
  minAllowed?: number | null;
  maxAllowed?: number | null;
};

export type ModelWeightWrite = {
  criterionId: string;
  weight: number;
  direction?: string;
  mandatory?: boolean;
  sortOrder?: number;
};

export type Assessment = {
  id: string;
  projectId: string;
  modelId: string;
  criterionId: string;
  expertId: string;
  rawValue: number | string;
  comment?: string | null;
  status: "DRAFT" | "SUBMITTED" | "ACCEPTED" | "REJECTED";
  submittedAt?: string | null;
};

export type FinanceSnapshot = {
  id: string;
  npv: number;
  projects: { projectId: string; npv: number }[];
};

export const CRITERION_LABEL: Record<string, string> = {
  STRATEGIC_FIT: "Стратегия",
  NPV: "Финансовый эффект",
  RISK: "Риск",
  READINESS: "Готовность",
};

export function criterionLabel(code: string, fallback?: string | null): string {
  return CRITERION_LABEL[code] ?? fallback ?? code;
}

export function asNum(value: number | string | null | undefined): number {
  const n = typeof value === "number" ? value : Number(value);
  return Number.isFinite(n) ? n : 0;
}

export function asScore(value: number | string | null | undefined): number {
  return Math.round(asNum(value) * 1000) / 1000;
}

export function listScores(currentOnly = true): Promise<ProjectScore[]> {
  return api<ProjectScore[]>(`/api/v1/scores?currentOnly=${currentOnly}`);
}

export function listScoringModels(): Promise<ScoringModel[]> {
  return api<ScoringModel[]>("/api/v1/scoring-models");
}

export function listCriteria(): Promise<Criterion[]> {
  return api<Criterion[]>("/api/v1/criteria");
}

export function createCriterion(body: CriterionWrite): Promise<Criterion> {
  return api<Criterion>("/api/v1/criteria", { method: "POST", body: JSON.stringify(body) });
}

export function updateCriterion(id: string, body: CriterionWrite): Promise<Criterion> {
  return api<Criterion>(`/api/v1/criteria/${id}`, { method: "PUT", body: JSON.stringify(body) });
}

export function deactivateCriterion(id: string): Promise<Criterion> {
  return api<Criterion>(`/api/v1/criteria/${id}/deactivate`, { method: "POST" });
}

export function createScoringModel(body: {
  code: string;
  name: string;
  description?: string | null;
  weights: ModelWeightWrite[];
}): Promise<ScoringModel> {
  return api<ScoringModel>("/api/v1/scoring-models", { method: "POST", body: JSON.stringify(body) });
}

export function activateScoringModel(id: string): Promise<ScoringModel> {
  return api<ScoringModel>(`/api/v1/scoring-models/${id}/activate`, { method: "POST" });
}

export function listAssessments(projectId: string, modelId: string): Promise<Assessment[]> {
  return api<Assessment[]>(
    `/api/v1/assessments?projectId=${encodeURIComponent(projectId)}&modelId=${encodeURIComponent(modelId)}`,
  );
}

export function upsertAssessment(body: {
  projectId: string;
  modelId: string;
  criterionId: string;
  rawValue: number;
  comment?: string | null;
}): Promise<Assessment> {
  return api<Assessment>("/api/v1/assessments", {
    method: "POST",
    body: JSON.stringify(body),
  });
}

export function submitAssessment(id: string): Promise<Assessment> {
  return api<Assessment>(`/api/v1/assessments/${id}/submit`, { method: "POST" });
}

export function calculateScores(modelId: string, projectIds?: string[]): Promise<ProjectScore[]> {
  return api<ProjectScore[]>("/api/v1/scores/calculate", {
    method: "POST",
    body: JSON.stringify(projectIds?.length ? { modelId, projectIds } : { modelId }),
  });
}

export function listFinanceSnapshots(): Promise<FinanceSnapshot[]> {
  return api<FinanceSnapshot[]>("/api/v1/finance/snapshots");
}

export function activeScoringModel(models: ScoringModel[]): ScoringModel | null {
  return models.find((model) => model.status === "ACTIVE") ?? models[0] ?? null;
}

/** Prefer SUBMITTED/ACCEPTED over DRAFT; newest first among equals. */
export function pickAssessment(
  rows: Assessment[],
  criterionId: string,
): Assessment | undefined {
  const matched = rows.filter((row) => row.criterionId === criterionId);
  const rank = (status: Assessment["status"]) => {
    if (status === "ACCEPTED") return 0;
    if (status === "SUBMITTED") return 1;
    if (status === "DRAFT") return 2;
    return 3;
  };
  return [...matched].sort((a, b) => rank(a.status) - rank(b.status))[0];
}

export function isAssessmentLocked(row: Assessment | undefined): boolean {
  return row?.status === "SUBMITTED" || row?.status === "ACCEPTED";
}

export function npvFromSnapshots(
  snapshots: FinanceSnapshot[],
  projectId: string,
): number | null {
  for (const snap of snapshots) {
    const hit = snap.projects?.find((project) => project.projectId === projectId);
    if (hit && Number.isFinite(hit.npv)) return hit.npv;
  }
  return null;
}
