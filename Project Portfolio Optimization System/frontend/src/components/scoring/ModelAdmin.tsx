import { useCallback, useEffect, useMemo, useState } from "react";
import { Button } from "../ui/Button";
import { Field, Input } from "../ui/Input";
import { humanError } from "../../lib/errors";
import {
  activateScoringModel,
  asNum,
  createCriterion,
  createScoringModel,
  criterionLabel,
  deactivateCriterion,
  listCriteria,
  listScoringModels,
  updateCriterion,
  type Criterion,
  type ScoringModel,
} from "../../lib/scoring";

const VALUE_TYPES = ["NUMBER", "PERCENT", "CURRENCY", "INTEGER", "RATING"] as const;
const SELECT_CLASS =
  "h-11 w-full rounded-md border border-hairline-strong bg-ink px-3 text-[15px] text-paper";

type CriterionDraft = {
  code: string;
  name: string;
  valueType: (typeof VALUE_TYPES)[number];
  direction: "MAX" | "MIN";
  mandatory: boolean;
};

type WeightDraft = {
  key: string;
  criterionId: string;
  weight: string;
  direction: "MAX" | "MIN";
  mandatory: boolean;
};

const EMPTY_CRITERION: CriterionDraft = {
  code: "",
  name: "",
  valueType: "RATING",
  direction: "MAX",
  mandatory: true,
};

let weightKey = 0;

function nextWeightKey() {
  weightKey += 1;
  return `weight-${weightKey}`;
}

function splitWeights(count: number): string[] {
  if (count <= 0) return [];
  const share = Math.round((1 / count) * 1e8) / 1e8;
  const rows = Array.from({ length: Math.max(count - 1, 0) }, () => String(share));
  const used = share * Math.max(count - 1, 0);
  rows.push(String(Math.round((1 - used) * 1e8) / 1e8));
  return rows;
}

function weightSum(rows: WeightDraft[]): number {
  return rows.reduce((sum, row) => sum + asNum(row.weight), 0);
}

function statusLabel(status: string): string {
  if (status === "ACTIVE") return "Активна";
  if (status === "DRAFT") return "Черновик";
  if (status === "RETIRED") return "Снята";
  return status;
}

export function ModelAdmin({ onChanged }: { onChanged?: () => void | Promise<void> }) {
  const [criteria, setCriteria] = useState<Criterion[]>([]);
  const [models, setModels] = useState<ScoringModel[]>([]);
  const [criterionForm, setCriterionForm] = useState<CriterionDraft>(EMPTY_CRITERION);
  const [editingId, setEditingId] = useState<string | null>(null);
  const [modelCode, setModelCode] = useState("SAW_BASE");
  const [modelName, setModelName] = useState("Базовая модель SAW");
  const [weights, setWeights] = useState<WeightDraft[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);

  const load = useCallback(async () => {
    const [nextCriteria, nextModels] = await Promise.all([listCriteria(), listScoringModels()]);
    setCriteria(nextCriteria);
    setModels(
      [...nextModels].sort((a, b) => a.code.localeCompare(b.code) || (b.versionNo ?? 0) - (a.versionNo ?? 0)),
    );
    setWeights((current) => {
      if (current.length > 0) return current;
      const shares = splitWeights(nextCriteria.length);
      return nextCriteria.map((criterion, index) => ({
        key: nextWeightKey(),
        criterionId: criterion.id,
        weight: shares[index] ?? "0",
        direction: criterion.direction === "MIN" ? "MIN" : "MAX",
        mandatory: criterion.mandatory !== false,
      }));
    });
  }, []);

  useEffect(() => {
    load().catch((err) => setError(humanError(err, "Не удалось загрузить модель")));
  }, [load]);

  const sum = useMemo(() => weightSum(weights), [weights]);
  const sumReady = Math.abs(sum - 1) <= 0.000001;

  function editCriterion(criterion: Criterion) {
    setEditingId(criterion.id);
    setCriterionForm({
      code: criterion.code,
      name: criterion.name,
      valueType: (VALUE_TYPES as readonly string[]).includes(criterion.valueType)
        ? (criterion.valueType as CriterionDraft["valueType"])
        : "NUMBER",
      direction: criterion.direction === "MIN" ? "MIN" : "MAX",
      mandatory: criterion.mandatory !== false,
    });
    setError(null);
    setMessage(null);
  }

  async function saveCriterion() {
    if (!criterionForm.code.trim() || !criterionForm.name.trim()) {
      setError("Укажите код и название критерия");
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    const body = {
      code: criterionForm.code.trim(),
      name: criterionForm.name.trim(),
      valueType: criterionForm.valueType,
      direction: criterionForm.direction,
      source: "MANUAL",
      normalizationMethod: "MIN_MAX",
      mandatory: criterionForm.mandatory,
    };
    try {
      if (editingId) await updateCriterion(editingId, body);
      else await createCriterion(body);
      setEditingId(null);
      setCriterionForm(EMPTY_CRITERION);
      await load();
      setMessage(editingId ? "Критерий обновлён" : "Критерий создан");
    } catch (err) {
      setError(humanError(err, "Не удалось сохранить критерий"));
    } finally {
      setBusy(false);
    }
  }

  async function hideCriterion(id: string) {
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      await deactivateCriterion(id);
      if (editingId === id) {
        setEditingId(null);
        setCriterionForm(EMPTY_CRITERION);
      }
      setWeights((rows) => rows.filter((row) => row.criterionId !== id));
      await load();
      setMessage("Критерий скрыт из справочника");
    } catch (err) {
      setError(humanError(err, "Не удалось деактивировать критерий"));
    } finally {
      setBusy(false);
    }
  }

  function updateWeight(key: string, patch: Partial<WeightDraft>) {
    setWeights((rows) => rows.map((row) => (row.key === key ? { ...row, ...patch } : row)));
  }

  async function saveModel() {
    if (!modelCode.trim() || !modelName.trim()) {
      setError("Укажите код и название версии модели");
      return;
    }
    if (weights.length === 0) {
      setError("Добавьте хотя бы один вес");
      return;
    }
    const seen = new Set<string>();
    for (const row of weights) {
      if (!row.criterionId) {
        setError("Выберите критерий для каждого веса");
        return;
      }
      if (seen.has(row.criterionId)) {
        setError("Критерий указан в модели больше одного раза");
        return;
      }
      seen.add(row.criterionId);
      if (!Number.isFinite(asNum(row.weight)) || asNum(row.weight) < 0) {
        setError("Вес должен быть неотрицательным числом");
        return;
      }
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const created = await createScoringModel({
        code: modelCode.trim(),
        name: modelName.trim(),
        weights: weights.map((row, index) => ({
          criterionId: row.criterionId,
          weight: asNum(row.weight),
          direction: row.direction,
          mandatory: row.mandatory,
          sortOrder: index + 1,
        })),
      });
      await load();
      await onChanged?.();
      setMessage(`Черновик ${created.code} v${created.versionNo ?? ""} сохранён`);
    } catch (err) {
      setError(humanError(err, "Не удалось сохранить версию модели"));
    } finally {
      setBusy(false);
    }
  }

  async function activate(id: string) {
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const active = await activateScoringModel(id);
      await load();
      await onChanged?.();
      setMessage(`Версия ${active.code} v${active.versionNo ?? ""} активирована`);
    } catch (err) {
      setError(humanError(err, "Не удалось активировать модель"));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="grid gap-5">
      <div>
        <p className="meta mb-2">Модель</p>
        <h2 className="font-display text-3xl text-paper">Критерии и версии</h2>
        <p className="mt-2 max-w-2xl text-[14px] text-mute">
          Новая версия сохраняется как черновик. Активация проходит только если сумма весов равна 1.
        </p>
      </div>

      {(error || message) && (
        <p className={error ? "text-[13px] text-reject" : "text-[13px] text-signal"}>{error ?? message}</p>
      )}

      <div className="grid gap-5 lg:grid-cols-2">
        <section className="rounded-xl border border-hairline bg-panel p-4 sm:p-5">
          <p className="meta mb-3">{editingId ? "Изменить критерий" : "Новый критерий"}</p>
          <div className="grid gap-3">
            <Field label="Код" htmlFor="criterion-code">
              <Input
                id="criterion-code"
                value={criterionForm.code}
                onChange={(event) => setCriterionForm((form) => ({ ...form, code: event.target.value }))}
              />
            </Field>
            <Field label="Название" htmlFor="criterion-name">
              <Input
                id="criterion-name"
                value={criterionForm.name}
                onChange={(event) => setCriterionForm((form) => ({ ...form, name: event.target.value }))}
              />
            </Field>
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Тип" htmlFor="criterion-type">
                <select
                  id="criterion-type"
                  className={SELECT_CLASS}
                  value={criterionForm.valueType}
                  onChange={(event) =>
                    setCriterionForm((form) => ({
                      ...form,
                      valueType: event.target.value as CriterionDraft["valueType"],
                    }))
                  }
                >
                  {VALUE_TYPES.map((type) => (
                    <option key={type} value={type}>
                      {type}
                    </option>
                  ))}
                </select>
              </Field>
              <Field label="Направление" htmlFor="criterion-direction">
                <select
                  id="criterion-direction"
                  className={SELECT_CLASS}
                  value={criterionForm.direction}
                  onChange={(event) =>
                    setCriterionForm((form) => ({
                      ...form,
                      direction: event.target.value === "MIN" ? "MIN" : "MAX",
                    }))
                  }
                >
                  <option value="MAX">MAX — чем больше, тем лучше</option>
                  <option value="MIN">MIN — чем меньше, тем лучше</option>
                </select>
              </Field>
            </div>
            <label className="flex items-center gap-2 text-[14px] text-dim" htmlFor="criterion-mandatory">
              <input
                id="criterion-mandatory"
                type="checkbox"
                checked={criterionForm.mandatory}
                onChange={(event) => setCriterionForm((form) => ({ ...form, mandatory: event.target.checked }))}
              />
              Обязательный критерий
            </label>
            <div className="flex gap-2">
              {editingId && (
                <Button
                  variant="ghost"
                  disabled={busy}
                  onClick={() => {
                    setEditingId(null);
                    setCriterionForm(EMPTY_CRITERION);
                  }}
                >
                  Отмена
                </Button>
              )}
              <Button disabled={busy} onClick={saveCriterion}>
                {editingId ? "Сохранить" : "Добавить"}
              </Button>
            </div>
          </div>
          <ul className="mt-4 divide-y divide-hairline border-t border-hairline">
            {criteria.map((criterion) => (
              <li key={criterion.id} className="flex items-center justify-between gap-3 py-2 text-[13px]">
                <div>
                  <p className="text-paper">{criterionLabel(criterion.code, criterion.name)}</p>
                  <p className="text-[11px] text-mute">
                    {criterion.code} · {criterion.direction} · {criterion.mandatory === false ? "необязательный" : "обязательный"}
                  </p>
                </div>
                <div className="flex gap-2">
                  <Button variant="ghost" className="h-9 px-3" disabled={busy} onClick={() => editCriterion(criterion)}>
                    Изменить
                  </Button>
                  <Button variant="danger" className="h-9 px-3" disabled={busy} onClick={() => hideCriterion(criterion.id)}>
                    Скрыть
                  </Button>
                </div>
              </li>
            ))}
          </ul>
        </section>

        <section className="rounded-xl border border-hairline bg-panel p-4 sm:p-5">
          <p className="meta mb-3">Новая версия</p>
          <div className="grid gap-3">
            <div className="grid gap-3 sm:grid-cols-2">
              <Field label="Код модели" htmlFor="model-code">
                <Input id="model-code" value={modelCode} onChange={(event) => setModelCode(event.target.value)} />
              </Field>
              <Field label="Название" htmlFor="model-name">
                <Input id="model-name" value={modelName} onChange={(event) => setModelName(event.target.value)} />
              </Field>
            </div>
            <div className="grid gap-2">
              {weights.map((row, index) => (
                <div key={row.key} className="grid gap-2 rounded-md border border-hairline p-3 sm:grid-cols-[minmax(0,1fr)_6rem_7rem_auto]">
                  <select
                    aria-label={`Критерий ${index + 1}`}
                    className={SELECT_CLASS}
                    value={row.criterionId}
                    onChange={(event) => {
                      const criterion = criteria.find((item) => item.id === event.target.value);
                      updateWeight(row.key, {
                        criterionId: event.target.value,
                        direction: criterion?.direction === "MIN" ? "MIN" : "MAX",
                        mandatory: criterion?.mandatory !== false,
                      });
                    }}
                  >
                    <option value="">Критерий</option>
                    {criteria.map((criterion) => (
                      <option key={criterion.id} value={criterion.id}>
                        {criterionLabel(criterion.code, criterion.name)}
                      </option>
                    ))}
                  </select>
                  <Input
                    aria-label={`Вес ${index + 1}`}
                    inputMode="decimal"
                    value={row.weight}
                    onChange={(event) => updateWeight(row.key, { weight: event.target.value })}
                  />
                  <select
                    aria-label={`Направление ${index + 1}`}
                    className={SELECT_CLASS}
                    value={row.direction}
                    onChange={(event) =>
                      updateWeight(row.key, { direction: event.target.value === "MIN" ? "MIN" : "MAX" })
                    }
                  >
                    <option value="MAX">MAX</option>
                    <option value="MIN">MIN</option>
                  </select>
                  <div className="flex items-center gap-2">
                    <label className="flex items-center gap-2 text-[13px] text-dim">
                      <input
                        type="checkbox"
                        checked={row.mandatory}
                        onChange={(event) => updateWeight(row.key, { mandatory: event.target.checked })}
                      />
                      Обяз.
                    </label>
                    <Button
                      variant="ghost"
                      className="h-9 px-2"
                      disabled={busy}
                      onClick={() => setWeights((rows) => rows.filter((item) => item.key !== row.key))}
                    >
                      Убрать
                    </Button>
                  </div>
                </div>
              ))}
            </div>
            <div className="flex flex-wrap items-center justify-between gap-2">
              <p className={sumReady ? "text-[13px] text-signal" : "text-[13px] text-reject"}>
                Сумма весов: {sum.toFixed(6)}
              </p>
              <Button
                variant="line"
                disabled={busy || criteria.length === 0}
                onClick={() =>
                  setWeights((rows) => [
                    ...rows,
                    {
                      key: nextWeightKey(),
                      criterionId: "",
                      weight: "0",
                      direction: "MAX",
                      mandatory: true,
                    },
                  ])
                }
              >
                Добавить вес
              </Button>
            </div>
            <Button disabled={busy} onClick={saveModel}>
              Сохранить черновик
            </Button>
          </div>

          <ul className="mt-4 divide-y divide-hairline border-t border-hairline">
            {models.map((model) => (
              <li key={model.id} className="flex items-center justify-between gap-3 py-2 text-[13px]">
                <div>
                  <p className="text-paper">
                    {model.name} · v{model.versionNo ?? "—"}
                  </p>
                  <p className="text-[11px] text-mute">
                    {model.code} · {statusLabel(model.status)} · весов {model.weights?.length ?? 0}
                  </p>
                </div>
                {model.status === "DRAFT" && (
                  <Button variant="line" className="h-9 px-3" disabled={busy} onClick={() => activate(model.id)}>
                    Активировать
                  </Button>
                )}
              </li>
            ))}
          </ul>
        </section>
      </div>
    </div>
  );
}
