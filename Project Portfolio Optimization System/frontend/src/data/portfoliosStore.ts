const STORAGE_KEY = "portfolio.designedPortfolios";

export type PortfolioItem = {
  projectId: string;
  code: string;
  title: string;
  department: string;
  budget: number;
  score?: number;
};

export type DesignedPortfolio = {
  id: string;
  name: string;
  description: string;
  budgetCap: number;
  status: "DRAFT" | "APPROVED";
  items: PortfolioItem[];
  source: "manual" | "optimization";
  createdAt: string;
  updatedAt: string;
};

export type PortfolioSummary = DesignedPortfolio & {
  budgetUsed: number;
  projectCount: number;
  scoreSum: number;
  utilization: number;
};

function readAll(): DesignedPortfolio[] {
  try {
    const raw = localStorage.getItem(STORAGE_KEY);
    if (!raw) return [];
    const parsed = JSON.parse(raw) as DesignedPortfolio[];
    return Array.isArray(parsed) ? parsed : [];
  } catch {
    return [];
  }
}

function writeAll(list: DesignedPortfolio[]) {
  localStorage.setItem(STORAGE_KEY, JSON.stringify(list));
}

export function summarize(p: DesignedPortfolio): PortfolioSummary {
  const budgetUsed = p.items.reduce((s, i) => s + i.budget, 0);
  const scoreSum = p.items.reduce((s, i) => s + (i.score ?? 0), 0);
  return {
    ...p,
    budgetUsed,
    projectCount: p.items.length,
    scoreSum,
    utilization: p.budgetCap > 0 ? budgetUsed / p.budgetCap : 0,
  };
}

export function listPortfolios(): PortfolioSummary[] {
  return readAll()
    .map(summarize)
    .sort((a, b) => b.updatedAt.localeCompare(a.updatedAt));
}

export function getPortfolio(id: string): PortfolioSummary | null {
  const found = readAll().find((p) => p.id === id);
  return found ? summarize(found) : null;
}

export type UpsertPortfolioInput = {
  id?: string;
  name: string;
  description?: string;
  budgetCap: number;
  status?: DesignedPortfolio["status"];
  items: PortfolioItem[];
  source?: DesignedPortfolio["source"];
};

export function upsertPortfolio(input: UpsertPortfolioInput): PortfolioSummary {
  const now = new Date().toISOString();
  const list = readAll();
  const existingIdx = input.id ? list.findIndex((p) => p.id === input.id) : -1;
  const id =
    existingIdx >= 0 ? list[existingIdx].id : crypto.randomUUID();
  const createdAt = existingIdx >= 0 ? list[existingIdx].createdAt : now;
  const next: DesignedPortfolio = {
    id,
    name: input.name.trim() || "Без названия",
    description: (input.description ?? "").trim(),
    budgetCap: Math.max(0, input.budgetCap),
    status: input.status ?? (existingIdx >= 0 ? list[existingIdx].status : "DRAFT"),
    items: input.items,
    source: input.source ?? (existingIdx >= 0 ? list[existingIdx].source : "manual"),
    createdAt,
    updatedAt: now,
  };
  if (existingIdx >= 0) list[existingIdx] = next;
  else list.unshift(next);
  writeAll(list);
  return summarize(next);
}

export function deletePortfolio(id: string) {
  writeAll(readAll().filter((p) => p.id !== id));
}

export function approvePortfolio(id: string): PortfolioSummary | null {
  const list = readAll();
  const idx = list.findIndex((p) => p.id === id);
  if (idx < 0) return null;
  list[idx] = {
    ...list[idx],
    status: "APPROVED",
    updatedAt: new Date().toISOString(),
  };
  writeAll(list);
  return summarize(list[idx]);
}
