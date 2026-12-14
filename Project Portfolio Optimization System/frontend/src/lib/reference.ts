import { api } from "./api";

export type Department = {
  id: string;
  code: string;
  name: string;
  parentId: string | null;
  active: boolean;
  createdAt?: string | null;
  updatedAt?: string | null;
  version?: number | null;
};

export type StrategicGoal = {
  id: string;
  code: string;
  name: string;
  description: string | null;
  priority: number;
  active: boolean;
  createdAt?: string | null;
  updatedAt?: string | null;
  version?: number | null;
};

export type BudgetPeriodStatus = "DRAFT" | "OPEN" | "CLOSED";

export type BudgetPeriod = {
  id: string;
  code: string;
  name: string;
  startsOn: string;
  endsOn: string;
  status: BudgetPeriodStatus;
  createdAt?: string | null;
  updatedAt?: string | null;
};

export const PERIOD_STATUSES: BudgetPeriodStatus[] = ["DRAFT", "OPEN", "CLOSED"];

export function periodStatusLabel(status: BudgetPeriodStatus): string {
  switch (status) {
    case "DRAFT":
      return "Черновик";
    case "OPEN":
      return "Открыт";
    case "CLOSED":
      return "Закрыт";
  }
}

export function listDepartments(activeOnly: boolean): Promise<Department[]> {
  const query = activeOnly ? "?active=true" : "";
  return api<Department[]>(`/api/v1/reference/departments${query}`);
}

export function createDepartment(body: {
  code: string;
  name: string;
  parentId: string | null;
  active: boolean;
}): Promise<Department> {
  return api<Department>("/api/v1/reference/departments", {
    method: "POST",
    body: JSON.stringify(body),
  });
}

export function updateDepartment(
  id: string,
  body: { code: string; name: string; parentId: string | null; active: boolean },
): Promise<Department> {
  return api<Department>(`/api/v1/reference/departments/${id}`, {
    method: "PUT",
    body: JSON.stringify(body),
  });
}

export function deactivateDepartment(id: string): Promise<Department> {
  return api<Department>(`/api/v1/reference/departments/${id}/deactivate`, { method: "POST" });
}

export function deleteDepartment(id: string): Promise<void> {
  return api<void>(`/api/v1/reference/departments/${id}`, { method: "DELETE" });
}

export function listStrategicGoals(activeOnly: boolean): Promise<StrategicGoal[]> {
  const query = activeOnly ? "?active=true" : "";
  return api<StrategicGoal[]>(`/api/v1/reference/strategic-goals${query}`);
}

export function createStrategicGoal(body: {
  code: string;
  name: string;
  description: string | null;
  priority: number;
  active: boolean;
}): Promise<StrategicGoal> {
  return api<StrategicGoal>("/api/v1/reference/strategic-goals", {
    method: "POST",
    body: JSON.stringify(body),
  });
}

export function updateStrategicGoal(
  id: string,
  body: {
    code: string;
    name: string;
    description: string | null;
    priority: number;
    active: boolean;
  },
): Promise<StrategicGoal> {
  return api<StrategicGoal>(`/api/v1/reference/strategic-goals/${id}`, {
    method: "PUT",
    body: JSON.stringify(body),
  });
}

export function deactivateStrategicGoal(id: string): Promise<StrategicGoal> {
  return api<StrategicGoal>(`/api/v1/reference/strategic-goals/${id}/deactivate`, {
    method: "POST",
  });
}

export function deleteStrategicGoal(id: string): Promise<void> {
  return api<void>(`/api/v1/reference/strategic-goals/${id}`, { method: "DELETE" });
}

export function listBudgetPeriods(status: BudgetPeriodStatus | ""): Promise<BudgetPeriod[]> {
  const query = status ? `?status=${status}` : "";
  return api<BudgetPeriod[]>(`/api/v1/reference/budget-periods${query}`);
}

export function createBudgetPeriod(body: {
  code: string;
  name: string;
  startsOn: string;
  endsOn: string;
  status: BudgetPeriodStatus;
}): Promise<BudgetPeriod> {
  return api<BudgetPeriod>("/api/v1/reference/budget-periods", {
    method: "POST",
    body: JSON.stringify(body),
  });
}

export function updateBudgetPeriod(
  id: string,
  body: {
    code: string;
    name: string;
    startsOn: string;
    endsOn: string;
    status: BudgetPeriodStatus;
  },
): Promise<BudgetPeriod> {
  return api<BudgetPeriod>(`/api/v1/reference/budget-periods/${id}`, {
    method: "PUT",
    body: JSON.stringify(body),
  });
}

export function deleteBudgetPeriod(id: string): Promise<void> {
  return api<void>(`/api/v1/reference/budget-periods/${id}`, { method: "DELETE" });
}
