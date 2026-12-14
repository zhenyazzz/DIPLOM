import { api } from "./api";

export const OPEN_BUDGET_PERIOD_ID = "00000000-0000-4000-8000-000000000301";

export type SelectionFlag = "CANDIDATE" | "MANDATORY" | "FORBIDDEN";

export type ScenarioStatus =
  | "DRAFT"
  | "READY_FOR_OPTIMIZATION"
  | "OPTIMIZING"
  | "OPTIMIZED"
  | "IN_REVIEW"
  | "APPROVED"
  | "REJECTED"
  | "ARCHIVED";

export type ScenarioItem = {
  projectId: string;
  projectCode: string | null;
  projectTitle: string | null;
  selectionFlag: SelectionFlag;
  requestedBudget: number | string | null;
};

export type ReadinessIssue = { code: string; message: string };

export type Scenario = {
  id: string;
  code: string;
  name: string;
  budgetPeriodId: string;
  scoringModelId: string;
  financialSnapshotId?: string | null;
  totalBudget: number | string;
  maxProjects?: number | null;
  status: ScenarioStatus;
  version: number;
  createdBy: string;
  createdAt: string;
  updatedAt: string;
  items: ScenarioItem[];
  readiness?: { ready: boolean; issues: ReadinessIssue[] } | null;
};

export type RunItem = {
  projectId: string;
  selected: boolean;
  score: number | string;
  cost: number | string;
  selectionReason?: string | null;
};

export type OptimizationRun = {
  id: string;
  scenarioId: string;
  scenarioVersion: number;
  status: string;
  algorithmCode: string;
  algorithmVersion: string;
  objectiveValue?: number | string | null;
  budgetUsed?: number | string | null;
  inputSha256: string;
  errorCode?: string | null;
  errorMessage?: string | null;
  queuedAt: string;
  startedAt?: string | null;
  finishedAt?: string | null;
  items: RunItem[];
};

export type Approval = {
  id: string;
  scenarioId: string;
  runId: string;
  decision: string;
  comment?: string | null;
  decidedBy?: string | null;
  assignedAt: string;
  decidedAt?: string | null;
};

export type ReportLine = {
  projectId: string;
  projectCode?: string | null;
  title?: string | null;
  departmentCode?: string | null;
  selectionFlag?: string | null;
  selected: boolean;
  score: number | string;
  cost: number | string;
  selectionReason?: string | null;
};

export type DepartmentSlice = {
  departmentCode: string;
  departmentName?: string | null;
  projectCount: number;
  budgetUsed: number | string;
};

export type PortfolioReport = {
  id: string;
  runId: string;
  scenarioId: string;
  reportType: string;
  fileId: string;
  sha256: string;
  generatedBy: string;
  generatedAt: string;
  totalBudget?: number | string | null;
  budgetUsed?: number | string | null;
  objectiveValue?: number | string | null;
  composition: ReportLine[];
  excluded: ReportLine[];
  byDepartment: DepartmentSlice[];
};

export type ScenarioListPage = {
  items: Scenario[];
  totalCount: number;
};

export function listScenarios(params?: {
  status?: string;
  q?: string;
  page?: number;
  size?: number;
}): Promise<ScenarioListPage> {
  const search = new URLSearchParams();
  if (params?.status) search.set("status", params.status);
  if (params?.q) search.set("q", params.q);
  if (params?.page != null) search.set("page", String(params.page));
  if (params?.size != null) search.set("size", String(params.size));
  const query = search.toString();
  return api<ScenarioListPage>(`/api/v1/scenarios${query ? `?${query}` : ""}`);
}

export function getScenario(id: string): Promise<Scenario> {
  return api<Scenario>(`/api/v1/scenarios/${id}`);
}

export function createScenario(body: {
  code: string;
  name: string;
  budgetPeriodId: string;
  scoringModelId: string;
  totalBudget: number;
  maxProjects?: number | null;
}): Promise<Scenario> {
  return api<Scenario>("/api/v1/scenarios", { method: "POST", body: JSON.stringify(body) });
}

export function updateConstraints(
  id: string,
  body: { totalBudget: number; maxProjects?: number | null },
): Promise<Scenario> {
  return api<Scenario>(`/api/v1/scenarios/${id}/constraints`, {
    method: "PUT",
    body: JSON.stringify(body),
  });
}

export function addScenarioItem(
  id: string,
  projectId: string,
  selectionFlag: SelectionFlag,
): Promise<Scenario> {
  return api<Scenario>(`/api/v1/scenarios/${id}/items`, {
    method: "POST",
    body: JSON.stringify({ projectId, selectionFlag }),
  });
}

export function updateScenarioItem(
  id: string,
  projectId: string,
  selectionFlag: SelectionFlag,
): Promise<Scenario> {
  return api<Scenario>(`/api/v1/scenarios/${id}/items/${projectId}`, {
    method: "PUT",
    body: JSON.stringify({ selectionFlag }),
  });
}

export function removeScenarioItem(id: string, projectId: string): Promise<void> {
  return api<void>(`/api/v1/scenarios/${id}/items/${projectId}`, { method: "DELETE" });
}

export function startRun(scenarioId: string): Promise<{ id: string; scenarioId: string; status: string }> {
  return api(`/api/v1/scenarios/${scenarioId}/runs`, { method: "POST" });
}

export function getRun(id: string): Promise<OptimizationRun> {
  return api<OptimizationRun>(`/api/v1/runs/${id}`);
}

export function listRuns(scenarioId: string): Promise<OptimizationRun[]> {
  return api<OptimizationRun[]>(`/api/v1/scenarios/${scenarioId}/runs`);
}

export function decideRun(
  scenarioId: string,
  body: { runId: string; decision: "APPROVED" | "REJECTED" | "RETURNED"; comment: string },
): Promise<Approval> {
  return api<Approval>(`/api/v1/scenarios/${scenarioId}/approvals`, {
    method: "POST",
    body: JSON.stringify(body),
  });
}

export function listReports(filter?: { scenarioId?: string; runId?: string }): Promise<PortfolioReport[]> {
  const params = new URLSearchParams();
  if (filter?.scenarioId) params.set("scenarioId", filter.scenarioId);
  if (filter?.runId) params.set("runId", filter.runId);
  const query = params.toString();
  return api<PortfolioReport[]>(`/api/v1/reports${query ? `?${query}` : ""}`);
}

export function getReport(id: string): Promise<PortfolioReport> {
  return api<PortfolioReport>(`/api/v1/reports/${id}`);
}

export function generateReport(runId: string): Promise<PortfolioReport> {
  return api<PortfolioReport>(`/api/v1/runs/${runId}/reports`, { method: "POST" });
}

export async function waitForRun(id: string, timeoutMs = 20000): Promise<OptimizationRun> {
  const deadline = Date.now() + timeoutMs;
  let latest = await getRun(id);
  while (Date.now() < deadline && (latest.status === "QUEUED" || latest.status === "RUNNING")) {
    await new Promise((resolve) => setTimeout(resolve, 400));
    latest = await getRun(id);
  }
  return latest;
}
