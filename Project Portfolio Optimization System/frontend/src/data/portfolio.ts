export type ProjectStatus = "DRAFT" | "SUBMITTED" | "SCORED" | "SELECTED" | "REJECTED";

export type SimStage =
  | "idle"
  | "normalize"
  | "knapsack"
  | "dependencies"
  | "final"
  | "done";

export type PortfolioProject = {
  id: string;
  name: string;
  department: string;
  owner: string;
  budget: number;
  npv: number;
  /** SAW totalScore (min-max + weights SAW_BASE) */
  score: number;
  dependsOn: string[];
  status: ProjectStatus;
  /** Raw criteria for SAW: strategy/readiness MAX, risk MIN; NPV is separate */
  criteria: { strategy: number; risk: number; readiness: number };
};

export type SimNode = PortfolioProject & {
  selected: boolean;
  rejectReason?: string;
  evaluated: boolean;
};

export type SimSnapshot = {
  stage: SimStage;
  stageLabel: string;
  stageDetail: string;
  progress: number;
  nodes: SimNode[];
  budgetCap: number;
  budgetUsed: number;
  scoreSum: number;
  selectedCount: number;
  evaluatedCount: number;
  status: "STANDBY" | "RUNNING" | "PAUSED" | "OPTIMAL" | "APPROVED";
  events: { t: number; text: string }[];
};

export const BUDGET_CAP = 28_000_000;

export const STAGE_META: Record<
  Exclude<SimStage, "idle" | "done">,
  { label: string; detail: string }
> = {
  normalize: {
    label: "Нормализация",
    detail: "Оценки приводятся к одной шкале",
  },
  knapsack: {
    label: "Отбор по бюджету",
    detail: "В набор попадают инициативы, которые укладываются в лимит",
  },
  dependencies: {
    label: "Зависимости",
    detail: "Проверка связей и устранение невалидных комбинаций",
  },
  final: {
    label: "Финальный портфель",
    detail: "Сходимость отобранных проектов в оптимальную композицию",
  },
};

function money(n: number) {
  return new Intl.NumberFormat("be-BY", {
    style: "currency",
    currency: "BYN",
    maximumFractionDigits: 0,
  }).format(n);
}

function seeded(i: number) {
  const x = Math.sin(i * 12.9898 + 78.233) * 43758.5453;
  return x - Math.floor(x);
}

/** Безымянные узлы только для фона экранов входа. Это не реестр. */
export function backdropNodes(count = 16): SimNode[] {
  return Array.from({ length: count }, (_, i) => {
    const spread = seeded(i + 1);
    const score = Math.round((0.28 + seeded(i + 9) * 0.68) * 1000) / 1000;
    const budget = Math.round((0.8 + spread * 4.2) * 1_000_000);
    const project: PortfolioProject = {
      id: `scene-${i}`,
      name: "",
      department: "",
      owner: "",
      budget,
      npv: Math.round(budget * (0.1 + seeded(i + 3) * 0.25)),
      score,
      dependsOn: [],
      status: "SCORED",
      criteria: { strategy: score, risk: 1 - score, readiness: score },
    };
    return { ...project, selected: score > 0.62, evaluated: true };
  });
}

export function formatMoney(n: number) {
  return money(n);
}

export function formatScore(n: number) {
  return n.toFixed(3);
}

export type CriterionFocus = "balanced" | "economy" | "risk" | "readiness";
export type OptimizationMethod = "density" | "value" | "coverage" | "exact";

export const CRITERION_OPTIONS: { id: CriterionFocus; label: string; detail: string }[] = [
  {
    id: "balanced",
    label: "Сводный балл",
    detail: "Стратегия, деньги, риск и готовность складываются в один балл. У каждого критерия одинаковый вес.",
  },
  {
    id: "economy",
    label: "Денежный эффект",
    detail: "Сравнивается чистая приведённая стоимость. Чем больше денег принесёт инициатива, тем выше её приоритет.",
  },
  {
    id: "risk",
    label: "Минимальный риск",
    detail: "Выше приоритет у инициатив с меньшим риском срыва сроков, бюджета или результата.",
  },
  {
    id: "readiness",
    label: "Готовность к запуску",
    detail: "Выше приоритет у инициатив, которые уже можно начинать, а не только планировать.",
  },
];

export const METHOD_OPTIONS: { id: OptimizationMethod; label: string; detail: string }[] = [
  {
    id: "density",
    label: "Отдача на рубль",
    detail: "Сначала берутся инициативы, у которых больше выбранного эффекта на каждый рубль бюджета.",
  },
  {
    id: "value",
    label: "Наибольший балл",
    detail: "Сначала берётся инициатива с самым высоким значением критерия, затем следующая, пока хватает лимита.",
  },
  {
    id: "coverage",
    label: "Максимум проектов",
    detail: "В лимит помещается как можно больше инициатив. Менее дорогие проходят раньше более дорогих.",
  },
  {
    id: "exact",
    label: "Лучшее сочетание",
    detail: "Сравниваются все наборы, которые укладываются в бюджет. Остаётся набор с наибольшей суммой по выбранному критерию.",
  },
];

export function projectValue(project: PortfolioProject, focus: CriterionFocus = "balanced") {
  switch (focus) {
    case "economy":
      return project.npv || project.score;
    case "risk":
      return project.criteria.risk > 0 ? 1 / project.criteria.risk : project.score;
    case "readiness":
      return project.criteria.readiness || project.score;
    default:
      return project.score;
  }
}

/** Budget-constrained selection. Method changes the order or switches to a full search. */
export function runLocalOptimization(
  projects: PortfolioProject[],
  cap = BUDGET_CAP,
  options?: { focus?: CriterionFocus; method?: OptimizationMethod },
) {
  const focus = options?.focus ?? "balanced";
  const method = options?.method ?? "density";
  const byId = new Map(projects.map((p) => [p.id, p]));
  const value = (project: PortfolioProject) => projectValue(project, focus);
  const chosen = new Set<string>();
  let used = 0;

  if (method === "exact" && projects.length <= 16) {
    let bestValue = -1;
    let bestUsed = Number.POSITIVE_INFINITY;
    const total = 1 << projects.length;
    for (let mask = 0; mask < total; mask += 1) {
      let spend = 0;
      let gain = 0;
      const ids: string[] = [];
      let fits = true;
      for (let index = 0; index < projects.length; index += 1) {
        if ((mask & (1 << index)) === 0) continue;
        const project = projects[index];
        spend += project.budget;
        if (spend > cap) {
          fits = false;
          break;
        }
        gain += value(project);
        ids.push(project.id);
      }
      if (!fits) continue;
      const idSet = new Set(ids);
      const depsOk = ids.every((id) =>
        byId.get(id)!.dependsOn.every((dep) => idSet.has(dep) || !byId.has(dep)),
      );
      if (!depsOk) continue;
      if (gain > bestValue || (gain === bestValue && spend < bestUsed)) {
        bestValue = gain;
        bestUsed = spend;
        chosen.clear();
        ids.forEach((id) => chosen.add(id));
        used = spend;
      }
    }
  } else {
    const ranked = [...projects].sort((a, b) => {
      if (method === "coverage") return a.budget - b.budget;
      if (method === "value") return value(b) - value(a);
      const densityA = a.budget > 0 ? value(a) / a.budget : 0;
      const densityB = b.budget > 0 ? value(b) / b.budget : 0;
      return densityB - densityA;
    });
    for (const project of ranked) {
      if (used + project.budget > cap) continue;
      const depsOk = project.dependsOn.every((dep) => chosen.has(dep) || !byId.has(dep));
      if (!depsOk) continue;
      chosen.add(project.id);
      used += project.budget;
    }
  }

  // Force-include dependency parents if child selected but parent missing (repair pass)
  let changed = true;
  while (changed) {
    changed = false;
    for (const id of [...chosen]) {
      const p = byId.get(id)!;
      for (const dep of p.dependsOn) {
        if (!chosen.has(dep) && byId.has(dep)) {
          const parent = byId.get(dep)!;
          if (used + parent.budget <= cap) {
            chosen.add(dep);
            used += parent.budget;
            changed = true;
          } else {
            chosen.delete(id);
            used -= p.budget;
            changed = true;
          }
        }
      }
    }
  }

  const nodes: SimNode[] = projects.map((p) => {
    const selected = chosen.has(p.id);
    let rejectReason: string | undefined;
    if (!selected) {
      if (p.dependsOn.some((d) => !chosen.has(d) && byId.has(d))) {
        rejectReason = "Нарушение зависимости";
      } else if (p.budget > cap * 0.45) {
        rejectReason = "Превышение доли бюджета";
      } else {
        rejectReason = "Низкий вклад при лимите бюджета";
      }
    }
    return { ...p, selected, rejectReason, evaluated: true };
  });

  const selected = nodes.filter((n) => n.selected);
  return {
    nodes,
    budgetUsed: selected.reduce((s, n) => s + n.budget, 0),
    scoreSum: selected.reduce((s, n) => s + n.score, 0),
    selectedCount: selected.length,
  };
}

export type Vec3 = [number, number, number];

export function nodeSize(budget: number, maxBudget: number) {
  return 0.22 + (budget / maxBudget) * 0.55;
}

export function spatialBase(p: PortfolioProject, maxNpv: number): Vec3 {
  return [(p.score - 0.5) * 11, 0, ((p.npv / maxNpv) - 0.5) * 9];
}

export function positionForStage(
  node: SimNode,
  stage: SimStage,
  index: number,
  total: number,
  selectedIndex: number,
  selectedCount: number,
  maxNpv: number,
): Vec3 {
  const [bx, , bz] = spatialBase(node, maxNpv);
  const angle = (index / Math.max(total, 1)) * Math.PI * 2;

  switch (stage) {
    case "idle":
      return [(index - (total - 1) / 2) * 0.85, 0, 5.5];
    case "normalize":
      return [bx * 0.55, 0, bz * 0.55];
    case "knapsack": {
      // Split into candidate lanes while evaluating
      const lane = node.selected ? -2.2 : 2.8;
      return [bx * 0.7 + lane, 0, bz * 0.7 + (index % 5) * 0.15];
    }
    case "dependencies":
      if (node.selected) return [bx * 0.85, 0, bz * 0.85];
      return [bx * 1.4 + Math.cos(angle) * 1.5, 0, bz * 1.4 + Math.sin(angle) * 1.5];
    case "final":
    case "done":
      if (node.selected) {
        const a = (selectedIndex / Math.max(selectedCount, 1)) * Math.PI * 2 - Math.PI / 2;
        const radius = 2.1 + selectedCount * 0.05;
        return [Math.cos(a) * radius, 0, Math.sin(a) * radius];
      }
      return [bx * 2.8 + Math.cos(angle) * 3.2, 0, bz * 2.8 + Math.sin(angle) * 3.2];
    default:
      return [bx, 0, bz];
  }
}

export type Project = PortfolioProject;
export const statusLabel: Record<ProjectStatus, string> = {
  DRAFT: "Черновик",
  SUBMITTED: "На рассмотрении",
  SCORED: "Оценён",
  SELECTED: "В портфеле",
  REJECTED: "Отклонён",
};
