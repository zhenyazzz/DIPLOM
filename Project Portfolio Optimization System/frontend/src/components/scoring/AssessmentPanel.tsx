import { useCallback, useEffect, useMemo, useState } from "react";
import { Button } from "../ui/Button";
import { Field, Input } from "../ui/Input";
import { humanError } from "../../lib/errors";
import { money } from "../../lib/status";
import {
  activeScoringModel,
  asNum,
  criterionLabel,
  isAssessmentLocked,
  listAssessments,
  listCriteria,
  listFinanceSnapshots,
  listScoringModels,
  npvFromSnapshots,
  pickAssessment,
  submitAssessment,
  upsertAssessment,
  type Assessment,
  type Criterion,
  type ScoringModel,
  type ScoringModelWeight,
} from "../../lib/scoring";

type Props = {
  projectId: string;
  disabled?: boolean;
  onSaved?: () => void;
};

type FieldState = {
  criterionId: string;
  code: string;
  name: string;
  source: string;
  value: string;
  assessment?: Assessment;
  locked: boolean;
};

const RATING_HINT = "Шкала 1–5";

export function AssessmentPanel({ projectId, disabled, onSaved }: Props) {
  const [model, setModel] = useState<ScoringModel | null>(null);
  const [fields, setFields] = useState<FieldState[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [loading, setLoading] = useState(true);

  const load = useCallback(async () => {
    setLoading(true);
    setError(null);
    try {
      const [models, criteria, snapshots] = await Promise.all([
        listScoringModels(),
        listCriteria(),
        listFinanceSnapshots(),
      ]);
      const active = activeScoringModel(models);
      if (!active) {
        setModel(null);
        setFields([]);
        setError("Нет активной модели оценки");
        return;
      }
      setModel(active);
      const assessments = await listAssessments(projectId, active.id);
      const byId = new Map(criteria.map((criterion) => [criterion.id, criterion]));
      const npv = npvFromSnapshots(snapshots, projectId);
      const next = [...active.weights]
        .sort((a, b) => a.sortOrder - b.sortOrder)
        .map((weight) => toField(weight, byId.get(weight.criterionId), assessments, npv));
      setFields(next);
    } catch (err) {
      setError(humanError(err, "Не удалось загрузить критерии"));
    } finally {
      setLoading(false);
    }
  }, [projectId]);

  useEffect(() => {
    load().catch(() => undefined);
  }, [load]);

  const complete = useMemo(
    () => fields.length > 0 && fields.every((field) => field.locked || field.assessment?.status === "SUBMITTED"),
    [fields],
  );
  const editableCount = fields.filter((field) => !field.locked).length;

  function setValue(criterionId: string, value: string) {
    setFields((prev) =>
      prev.map((field) => (field.criterionId === criterionId && !field.locked ? { ...field, value } : field)),
    );
  }

  async function saveAndSubmit() {
    if (!model || busy || disabled) return;
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      for (const field of fields) {
        if (field.locked) continue;
        const rawValue = Number(field.value.replace(",", "."));
        if (!Number.isFinite(rawValue)) {
          throw { detail: `Укажите число для «${field.name}»` };
        }
        const draft = await upsertAssessment({
          projectId,
          modelId: model.id,
          criterionId: field.criterionId,
          rawValue,
        });
        await submitAssessment(draft.id);
      }
      await load();
      setMessage("Оценки сданы. Можно завершить экспертизу и пересчитать рейтинг.");
      onSaved?.();
    } catch (err) {
      setError(humanError(err, "Не удалось сохранить оценки"));
    } finally {
      setBusy(false);
    }
  }

  if (loading) {
    return <p className="text-[13px] text-mute">Загрузка критериев…</p>;
  }

  if (!model || fields.length === 0) {
    return error ? <p className="text-[13px] text-reject">{error}</p> : null;
  }

  return (
    <div className="space-y-3 rounded-lg border border-hairline bg-ink/40 p-3">
      <div>
        <p className="text-[12px] font-medium text-mute">Критерии оценки · {model.name}</p>
        <p className="mt-1 text-[12px] text-mute">
          {complete
            ? "Все критерии сданы — рейтинг строится по этим значениям."
            : "Заполните критерии и сдайте их перед завершением оценки."}
        </p>
      </div>

      <div className="grid gap-3">
        {fields.map((field) => (
          <Field
            key={field.criterionId}
            label={criterionLabel(field.code, field.name)}
            htmlFor={`crit-${field.criterionId}`}
          >
            <div className="flex items-center gap-2">
              <Input
                id={`crit-${field.criterionId}`}
                type="number"
                step={field.code === "NPV" ? "1000" : "1"}
                min={field.code === "NPV" ? undefined : 1}
                max={field.code === "NPV" ? undefined : 5}
                disabled={disabled || busy || field.locked}
                value={field.value}
                onChange={(event) => setValue(field.criterionId, event.target.value)}
              />
              <span className="shrink-0 text-[11px] text-mute">
                {field.locked
                  ? field.assessment?.status === "ACCEPTED"
                    ? "принята"
                    : "сдана"
                  : field.code === "NPV"
                    ? money(asNum(field.value) || 0)
                    : RATING_HINT}
              </span>
            </div>
          </Field>
        ))}
      </div>

      {error && <p className="text-[13px] text-reject">{error}</p>}
      {message && <p className="text-[13px] text-signal">{message}</p>}

      {editableCount > 0 && (
        <Button disabled={disabled || busy} onClick={() => void saveAndSubmit()}>
          {busy ? "Сохранение…" : "Сдать оценки"}
        </Button>
      )}
    </div>
  );
}

function toField(
  weight: ScoringModelWeight,
  criterion: Criterion | undefined,
  assessments: Assessment[],
  financeNpv: number | null,
): FieldState {
  const assessment = pickAssessment(assessments, weight.criterionId);
  const locked = isAssessmentLocked(assessment);
  let value = assessment ? String(asNum(assessment.rawValue)) : "";
  if (!value && weight.criterionCode === "NPV" && financeNpv != null) {
    value = String(financeNpv);
  }
  return {
    criterionId: weight.criterionId,
    code: weight.criterionCode,
    name: weight.criterionName,
    source: criterion?.source ?? (weight.criterionCode === "NPV" ? "COMPUTED" : "MANUAL"),
    value,
    assessment,
    locked,
  };
}
