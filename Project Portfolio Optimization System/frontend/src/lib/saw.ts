/** Min-max SAW, same rules as calc SawScorer (scale 8, HALF_UP). */

export type SawCriterion = {
  code: string;
  direction: "MAX" | "MIN";
  weight: number;
};

export type SawAlternative = {
  id: string;
  values: number[];
};

export type SawScore = {
  id: string;
  total: number;
  contributions: number[];
};

const SCALE = 8;
const WEIGHT_TOLERANCE = 1e-6;

function roundHalfUp(value: number, scale: number): number {
  const factor = 10 ** scale;
  return Math.round((value + Number.EPSILON) * factor) / factor;
}

function normalize(value: number, min: number, max: number, maximize: boolean): number {
  if (max === min) return 1;
  const raw = maximize ? value - min : max - value;
  return roundHalfUp(raw / (max - min), SCALE);
}

export function scoreSaw(
  criteria: SawCriterion[],
  alternatives: SawAlternative[],
): SawScore[] {
  if (criteria.length === 0) throw new Error("At least one criterion is required");
  if (alternatives.length === 0) throw new Error("At least one alternative is required");

  const weightSum = criteria.reduce((sum, c) => sum + c.weight, 0);
  if (Math.abs(weightSum - 1) > WEIGHT_TOLERANCE) {
    throw new Error("Weights must sum to 1");
  }

  const cols = criteria.length;
  const min = Array(cols).fill(Number.POSITIVE_INFINITY);
  const max = Array(cols).fill(Number.NEGATIVE_INFINITY);

  for (const alt of alternatives) {
    if (alt.values.length !== cols) {
      throw new Error("Each alternative must provide a value for every criterion");
    }
    for (let c = 0; c < cols; c++) {
      const v = alt.values[c];
      if (v < min[c]) min[c] = v;
      if (v > max[c]) max[c] = v;
    }
  }

  return alternatives.map((alt) => {
    const contributions: number[] = [];
    let total = 0;
    for (let c = 0; c < cols; c++) {
      const criterion = criteria[c];
      const normalized = normalize(alt.values[c], min[c], max[c], criterion.direction === "MAX");
      const contribution = roundHalfUp(normalized * criterion.weight, SCALE);
      contributions.push(contribution);
      total += contribution;
    }
    return {
      id: alt.id,
      total: roundHalfUp(total, SCALE),
      contributions,
    };
  });
}

/** Weights from domain seed SAW_BASE. */
export const SAW_BASE_CRITERIA: SawCriterion[] = [
  { code: "STRATEGIC_FIT", direction: "MAX", weight: 0.25 },
  { code: "NPV", direction: "MAX", weight: 0.25 },
  { code: "RISK", direction: "MIN", weight: 0.25 },
  { code: "READINESS", direction: "MAX", weight: 0.25 },
];

export type SawProjectInput = {
  id: string;
  npv: number;
  criteria: { strategy: number; risk: number; readiness: number };
};

export function scoreProjectsSaw(projects: SawProjectInput[]): Map<string, number> {
  const scores = scoreSaw(
    SAW_BASE_CRITERIA,
    projects.map((p) => ({
      id: p.id,
      values: [p.criteria.strategy, p.npv, p.criteria.risk, p.criteria.readiness],
    })),
  );
  return new Map(scores.map((s) => [s.id, s.total]));
}
