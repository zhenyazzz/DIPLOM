import { useCallback, useEffect, useMemo, useState, type ReactNode } from "react";
import { Pencil, Plus, Trash2, X } from "lucide-react";
import { motion } from "motion/react";
import { Button } from "../../components/ui/Button";
import { Field, Input } from "../../components/ui/Input";
import { cn } from "../../lib/cn";
import { humanError } from "../../lib/errors";
import { fadeUp, staggerContainer } from "../../lib/motion";
import {
  createBudgetPeriod,
  createDepartment,
  createStrategicGoal,
  deactivateDepartment,
  deactivateStrategicGoal,
  deleteBudgetPeriod,
  deleteDepartment,
  deleteStrategicGoal,
  listBudgetPeriods,
  listDepartments,
  listStrategicGoals,
  periodStatusLabel,
  PERIOD_STATUSES,
  updateBudgetPeriod,
  updateDepartment,
  updateStrategicGoal,
  type BudgetPeriod,
  type BudgetPeriodStatus,
  type Department,
  type StrategicGoal,
} from "../../lib/reference";

const selectClass =
  "h-11 w-full rounded-md border border-hairline-strong bg-ink px-3 text-[15px] text-paper";

type Mode = "create" | "edit" | null;

function ActivePill({ active }: { active: boolean }) {
  return (
    <span
      className={cn(
        "rounded-full px-2 py-0.5 text-[11px]",
        active ? "bg-signal/15 text-signal" : "bg-reject/15 text-reject",
      )}
    >
      {active ? "Активно" : "Неактивно"}
    </span>
  );
}

function PanelFrame({
  hint,
  createLabel,
  onCreate,
  filter,
  error,
  message,
  table,
  side,
}: {
  hint: string;
  createLabel: string;
  onCreate: () => void;
  filter?: ReactNode;
  error: string | null;
  message: string | null;
  table: ReactNode;
  side: ReactNode;
}) {
  return (
    <motion.div className="flex min-h-0 flex-1 flex-col gap-4" variants={staggerContainer} initial="hidden" animate="show">
      <motion.div variants={fadeUp} className="flex flex-wrap items-center justify-between gap-3">
        <p className="text-[15px] text-mute">{hint}</p>
        <div className="flex flex-wrap items-center gap-3">
          {filter}
          <Button onClick={onCreate}>
            <Plus size={14} />
            {createLabel}
          </Button>
        </div>
      </motion.div>
      {(error || message) && (
        <p className={cn("text-[14px]", error ? "text-reject" : "text-signal")}>{error ?? message}</p>
      )}
      <div className="grid min-h-0 flex-1 gap-4 lg:grid-cols-[minmax(0,1fr)_minmax(18rem,24rem)]">
        <motion.div variants={fadeUp} className="overflow-hidden rounded-lg border border-hairline bg-panel">
          {table}
        </motion.div>
        <motion.section variants={fadeUp} className="overflow-hidden rounded-xl border border-hairline bg-panel">
          {side}
        </motion.section>
      </div>
    </motion.div>
  );
}

function FormHeader({ title, onClose }: { title: string; onClose: () => void }) {
  return (
    <header className="flex items-center justify-between border-b border-hairline px-4 py-3">
      <h2 className="text-[14px] font-medium text-paper">{title}</h2>
      <button type="button" className="text-mute hover:text-paper" onClick={onClose} aria-label="Закрыть">
        <X size={16} />
      </button>
    </header>
  );
}

function EmptySide({ text }: { text: string }) {
  return <div className="flex h-full items-center justify-center px-6 py-16 text-sm text-mute">{text}</div>;
}

function ActiveToggle({
  id,
  checked,
  onChange,
}: {
  id: string;
  checked: boolean;
  onChange: (checked: boolean) => void;
}) {
  return (
    <label htmlFor={id} className="flex items-center gap-2 text-[14px] text-paper">
      <input
        id={id}
        type="checkbox"
        className="size-4 accent-[var(--color-accent)]"
        checked={checked}
        onChange={(event) => onChange(event.target.checked)}
      />
      Активно
    </label>
  );
}

export function DepartmentsPanel() {
  const [rows, setRows] = useState<Department[]>([]);
  const [parents, setParents] = useState<Department[]>([]);
  const [activeOnly, setActiveOnly] = useState(false);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [mode, setMode] = useState<Mode>(null);
  const [form, setForm] = useState({ code: "", name: "", parentId: "", active: true });
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [armDelete, setArmDelete] = useState(false);

  const load = useCallback(async () => {
    const [listed, all] = await Promise.all([listDepartments(activeOnly), listDepartments(false)]);
    setRows(listed);
    setParents(all);
  }, [activeOnly]);

  useEffect(() => {
    load().catch((err) => setError(humanError(err, "Не удалось загрузить подразделения")));
  }, [load]);

  const selected = useMemo(
    () => rows.find((row) => row.id === selectedId) ?? parents.find((row) => row.id === selectedId) ?? null,
    [rows, parents, selectedId],
  );

  function parentLabel(parentId: string | null) {
    if (!parentId) return "—";
    const parent = parents.find((row) => row.id === parentId);
    return parent ? `${parent.code}` : "—";
  }

  function openCreate() {
    setMode("create");
    setForm({ code: "", name: "", parentId: "", active: true });
    setArmDelete(false);
    setError(null);
    setMessage(null);
  }

  function openEdit(row: Department) {
    setSelectedId(row.id);
    setMode("edit");
    setArmDelete(false);
    setForm({
      code: row.code,
      name: row.name,
      parentId: row.parentId ?? "",
      active: row.active,
    });
    setError(null);
    setMessage(null);
  }

  async function save() {
    if (!form.code.trim() || !form.name.trim()) {
      setError("Укажите код и название");
      return;
    }
    const body = {
      code: form.code.trim(),
      name: form.name.trim(),
      parentId: form.parentId || null,
      active: form.active,
    };
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const saved =
        mode === "create"
          ? await createDepartment(body)
          : await updateDepartment(selectedId ?? "", body);
      await load();
      setSelectedId(saved.id);
      setMode(null);
      setMessage(mode === "create" ? `Подразделение «${saved.code}» создано` : `Подразделение «${saved.code}» сохранено`);
    } catch (err) {
      setError(humanError(err, "Не удалось сохранить подразделение"));
    } finally {
      setBusy(false);
    }
  }

  async function deactivate(id: string) {
    setBusy(true);
    setError(null);
    try {
      await deactivateDepartment(id);
      await load();
      setMessage("Подразделение деактивировано");
    } catch (err) {
      setError(humanError(err, "Не удалось деактивировать подразделение"));
    } finally {
      setBusy(false);
    }
  }

  async function remove(id: string) {
    setBusy(true);
    setError(null);
    try {
      await deleteDepartment(id);
      setSelectedId(null);
      setMode(null);
      setArmDelete(false);
      await load();
      setMessage("Подразделение удалено");
    } catch (err) {
      setError(humanError(err, "Не удалось удалить подразделение"));
    } finally {
      setBusy(false);
    }
  }

  const parentOptions = parents.filter((row) => row.id !== selectedId || mode === "create");

  return (
    <PanelFrame
      hint="Иерархия подразделений. Удаление запрещено, если есть проекты или дочерние подразделения."
      createLabel="Создать подразделение"
      onCreate={openCreate}
      error={error}
      message={message}
      filter={
        <label className="flex items-center gap-2 text-[13px] text-mute">
          <input
            type="checkbox"
            checked={activeOnly}
            onChange={(event) => setActiveOnly(event.target.checked)}
          />
          Только активные
        </label>
      }
      table={
        <table className="w-full text-left text-[13px]">
          <thead className="border-b border-hairline text-mute">
            <tr>
              <th className="px-4 py-3 font-medium">Код</th>
              <th className="px-4 py-3 font-medium">Название</th>
              <th className="px-4 py-3 font-medium">Родитель</th>
              <th className="px-4 py-3 font-medium">Статус</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr
                key={row.id}
                className={cn(
                  "cursor-pointer border-b border-hairline last:border-0 hover:bg-panel-2",
                  selectedId === row.id && "bg-panel-2",
                )}
                onClick={() => {
                  setSelectedId(row.id);
                  setArmDelete(false);
                  if (mode === "edit") openEdit(row);
                  else setMode(null);
                }}
              >
                <td className="px-4 py-3 font-mono text-paper">{row.code}</td>
                <td className="px-4 py-3 text-dim">{row.name}</td>
                <td className="px-4 py-3 text-mute">{parentLabel(row.parentId)}</td>
                <td className="px-4 py-3">
                  <ActivePill active={row.active} />
                </td>
              </tr>
            ))}
            {rows.length === 0 && (
              <tr>
                <td colSpan={4} className="px-4 py-8 text-mute">
                  Подразделения не найдены
                </td>
              </tr>
            )}
          </tbody>
        </table>
      }
      side={
        mode ? (
          <div className="flex h-full flex-col">
            <FormHeader title={mode === "create" ? "Новое подразделение" : "Редактирование"} onClose={() => setMode(null)} />
            <div className="space-y-3 p-4">
              <Field label="Код" htmlFor="dept-code">
                <Input id="dept-code" value={form.code} maxLength={40} onChange={(event) => setForm((current) => ({ ...current, code: event.target.value }))} />
              </Field>
              <Field label="Название" htmlFor="dept-name">
                <Input id="dept-name" value={form.name} maxLength={200} onChange={(event) => setForm((current) => ({ ...current, name: event.target.value }))} />
              </Field>
              <Field label="Родитель" htmlFor="dept-parent">
                <select
                  id="dept-parent"
                  className={selectClass}
                  value={form.parentId}
                  onChange={(event) => setForm((current) => ({ ...current, parentId: event.target.value }))}
                >
                  <option value="">Нет</option>
                  {parentOptions.map((row) => (
                    <option key={row.id} value={row.id}>
                      {row.code} — {row.name}
                    </option>
                  ))}
                </select>
              </Field>
              <ActiveToggle
                id="dept-active"
                checked={form.active}
                onChange={(active) => setForm((current) => ({ ...current, active }))}
              />
              <div className="flex gap-2 pt-2">
                <Button variant="ghost" disabled={busy} onClick={() => setMode(null)}>
                  Отмена
                </Button>
                <Button disabled={busy} onClick={save}>
                  {mode === "create" ? "Создать" : "Сохранить"}
                </Button>
              </div>
            </div>
          </div>
        ) : selected ? (
          <div className="flex h-full flex-col">
            <header className="border-b border-hairline px-4 py-3">
              <p className="meta mb-1">Подразделение</p>
              <h2 className="font-display text-2xl text-paper">{selected.name}</h2>
              <p className="mt-1 font-mono text-[12px] text-mute">{selected.code}</p>
            </header>
            <div className="space-y-3 p-4 text-[13px]">
              <div className="flex justify-between gap-2 border-b border-hairline pb-2">
                <span className="text-mute">Родитель</span>
                <span className="text-paper">{parentLabel(selected.parentId)}</span>
              </div>
              <div className="flex justify-between gap-2 border-b border-hairline pb-2">
                <span className="text-mute">Статус</span>
                <ActivePill active={selected.active} />
              </div>
              <div className="flex flex-wrap gap-2 pt-2">
                <Button variant="line" disabled={busy} onClick={() => openEdit(selected)}>
                  <Pencil size={14} />
                  Изменить
                </Button>
                {selected.active && (
                  <Button variant="line" disabled={busy} onClick={() => deactivate(selected.id)}>
                    Деактивировать
                  </Button>
                )}
                {armDelete ? (
                  <Button variant="danger" disabled={busy} onClick={() => remove(selected.id)}>
                    Подтвердить удаление
                  </Button>
                ) : (
                  <Button variant="danger" disabled={busy} onClick={() => setArmDelete(true)}>
                    <Trash2 size={14} />
                    Удалить
                  </Button>
                )}
              </div>
            </div>
          </div>
        ) : (
          <EmptySide text="Выберите подразделение или создайте новое." />
        )
      }
    />
  );
}

export function GoalsPanel() {
  const [rows, setRows] = useState<StrategicGoal[]>([]);
  const [activeOnly, setActiveOnly] = useState(false);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [mode, setMode] = useState<Mode>(null);
  const [form, setForm] = useState({ code: "", name: "", description: "", priority: "1", active: true });
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [armDelete, setArmDelete] = useState(false);

  const load = useCallback(async () => {
    setRows(await listStrategicGoals(activeOnly));
  }, [activeOnly]);

  useEffect(() => {
    load().catch((err) => setError(humanError(err, "Не удалось загрузить стратегические цели")));
  }, [load]);

  const selected = useMemo(() => rows.find((row) => row.id === selectedId) ?? null, [rows, selectedId]);

  function openCreate() {
    setMode("create");
    setForm({ code: "", name: "", description: "", priority: "1", active: true });
    setArmDelete(false);
    setError(null);
    setMessage(null);
  }

  function openEdit(row: StrategicGoal) {
    setSelectedId(row.id);
    setMode("edit");
    setArmDelete(false);
    setForm({
      code: row.code,
      name: row.name,
      description: row.description ?? "",
      priority: String(row.priority),
      active: row.active,
    });
    setError(null);
    setMessage(null);
  }

  async function save() {
    const priority = Number(form.priority);
    if (!form.code.trim() || !form.name.trim()) {
      setError("Укажите код и название");
      return;
    }
    if (!Number.isInteger(priority) || priority < 1) {
      setError("Приоритет должен быть целым числом больше нуля");
      return;
    }
    const body = {
      code: form.code.trim(),
      name: form.name.trim(),
      description: form.description.trim() ? form.description.trim() : null,
      priority,
      active: form.active,
    };
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const saved =
        mode === "create"
          ? await createStrategicGoal(body)
          : await updateStrategicGoal(selectedId ?? "", body);
      await load();
      setSelectedId(saved.id);
      setMode(null);
      setMessage(mode === "create" ? `Цель «${saved.code}» создана` : `Цель «${saved.code}» сохранена`);
    } catch (err) {
      setError(humanError(err, "Не удалось сохранить цель"));
    } finally {
      setBusy(false);
    }
  }

  async function deactivate(id: string) {
    setBusy(true);
    setError(null);
    try {
      await deactivateStrategicGoal(id);
      await load();
      setMessage("Цель деактивирована");
    } catch (err) {
      setError(humanError(err, "Не удалось деактивировать цель"));
    } finally {
      setBusy(false);
    }
  }

  async function remove(id: string) {
    setBusy(true);
    setError(null);
    try {
      await deleteStrategicGoal(id);
      setSelectedId(null);
      setMode(null);
      setArmDelete(false);
      await load();
      setMessage("Цель удалена");
    } catch (err) {
      setError(humanError(err, "Не удалось удалить цель"));
    } finally {
      setBusy(false);
    }
  }

  return (
    <PanelFrame
      hint="Стратегические цели. Удаление запрещено, если цель указана у проекта."
      createLabel="Создать цель"
      onCreate={openCreate}
      error={error}
      message={message}
      filter={
        <label className="flex items-center gap-2 text-[13px] text-mute">
          <input type="checkbox" checked={activeOnly} onChange={(event) => setActiveOnly(event.target.checked)} />
          Только активные
        </label>
      }
      table={
        <table className="w-full text-left text-[13px]">
          <thead className="border-b border-hairline text-mute">
            <tr>
              <th className="px-4 py-3 font-medium">Код</th>
              <th className="px-4 py-3 font-medium">Название</th>
              <th className="px-4 py-3 font-medium">Приоритет</th>
              <th className="px-4 py-3 font-medium">Статус</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr
                key={row.id}
                className={cn(
                  "cursor-pointer border-b border-hairline last:border-0 hover:bg-panel-2",
                  selectedId === row.id && "bg-panel-2",
                )}
                onClick={() => {
                  setSelectedId(row.id);
                  setArmDelete(false);
                  if (mode === "edit") openEdit(row);
                  else setMode(null);
                }}
              >
                <td className="px-4 py-3 font-mono text-paper">{row.code}</td>
                <td className="px-4 py-3 text-dim">{row.name}</td>
                <td className="px-4 py-3 text-mute">{row.priority}</td>
                <td className="px-4 py-3">
                  <ActivePill active={row.active} />
                </td>
              </tr>
            ))}
            {rows.length === 0 && (
              <tr>
                <td colSpan={4} className="px-4 py-8 text-mute">
                  Цели не найдены
                </td>
              </tr>
            )}
          </tbody>
        </table>
      }
      side={
        mode ? (
          <div className="flex h-full flex-col">
            <FormHeader title={mode === "create" ? "Новая цель" : "Редактирование"} onClose={() => setMode(null)} />
            <div className="space-y-3 p-4">
              <Field label="Код" htmlFor="goal-code">
                <Input id="goal-code" value={form.code} maxLength={50} onChange={(event) => setForm((current) => ({ ...current, code: event.target.value }))} />
              </Field>
              <Field label="Название" htmlFor="goal-name">
                <Input id="goal-name" value={form.name} maxLength={200} onChange={(event) => setForm((current) => ({ ...current, name: event.target.value }))} />
              </Field>
              <Field label="Описание" htmlFor="goal-description">
                <textarea
                  id="goal-description"
                  value={form.description}
                  maxLength={4000}
                  rows={4}
                  className="w-full rounded-md border border-hairline-strong bg-panel px-3.5 py-2 text-[15px] text-paper outline-none focus:border-paper"
                  onChange={(event) => setForm((current) => ({ ...current, description: event.target.value }))}
                />
              </Field>
              <Field label="Приоритет" htmlFor="goal-priority">
                <Input
                  id="goal-priority"
                  type="number"
                  min={1}
                  step={1}
                  value={form.priority}
                  onChange={(event) => setForm((current) => ({ ...current, priority: event.target.value }))}
                />
              </Field>
              <ActiveToggle
                id="goal-active"
                checked={form.active}
                onChange={(active) => setForm((current) => ({ ...current, active }))}
              />
              <div className="flex gap-2 pt-2">
                <Button variant="ghost" disabled={busy} onClick={() => setMode(null)}>
                  Отмена
                </Button>
                <Button disabled={busy} onClick={save}>
                  {mode === "create" ? "Создать" : "Сохранить"}
                </Button>
              </div>
            </div>
          </div>
        ) : selected ? (
          <div className="flex h-full flex-col">
            <header className="border-b border-hairline px-4 py-3">
              <p className="meta mb-1">Цель</p>
              <h2 className="font-display text-2xl text-paper">{selected.name}</h2>
              <p className="mt-1 font-mono text-[12px] text-mute">{selected.code}</p>
            </header>
            <div className="space-y-3 p-4 text-[13px]">
              <p className="text-dim">{selected.description || "Без описания"}</p>
              <div className="flex justify-between gap-2 border-b border-hairline pb-2">
                <span className="text-mute">Приоритет</span>
                <span className="text-paper">{selected.priority}</span>
              </div>
              <div className="flex justify-between gap-2 border-b border-hairline pb-2">
                <span className="text-mute">Статус</span>
                <ActivePill active={selected.active} />
              </div>
              <div className="flex flex-wrap gap-2 pt-2">
                <Button variant="line" disabled={busy} onClick={() => openEdit(selected)}>
                  <Pencil size={14} />
                  Изменить
                </Button>
                {selected.active && (
                  <Button variant="line" disabled={busy} onClick={() => deactivate(selected.id)}>
                    Деактивировать
                  </Button>
                )}
                {armDelete ? (
                  <Button variant="danger" disabled={busy} onClick={() => remove(selected.id)}>
                    Подтвердить удаление
                  </Button>
                ) : (
                  <Button variant="danger" disabled={busy} onClick={() => setArmDelete(true)}>
                    <Trash2 size={14} />
                    Удалить
                  </Button>
                )}
              </div>
            </div>
          </div>
        ) : (
          <EmptySide text="Выберите цель или создайте новую." />
        )
      }
    />
  );
}

export function PeriodsPanel() {
  const [rows, setRows] = useState<BudgetPeriod[]>([]);
  const [statusFilter, setStatusFilter] = useState<BudgetPeriodStatus | "">("");
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [mode, setMode] = useState<Mode>(null);
  const [form, setForm] = useState({
    code: "",
    name: "",
    startsOn: "",
    endsOn: "",
    status: "OPEN" as BudgetPeriodStatus,
  });
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [armDelete, setArmDelete] = useState(false);

  const load = useCallback(async () => {
    setRows(await listBudgetPeriods(statusFilter));
  }, [statusFilter]);

  useEffect(() => {
    load().catch((err) => setError(humanError(err, "Не удалось загрузить бюджетные периоды")));
  }, [load]);

  const selected = useMemo(() => rows.find((row) => row.id === selectedId) ?? null, [rows, selectedId]);

  function openCreate() {
    setMode("create");
    setForm({ code: "", name: "", startsOn: "", endsOn: "", status: "OPEN" });
    setArmDelete(false);
    setError(null);
    setMessage(null);
  }

  function openEdit(row: BudgetPeriod) {
    setSelectedId(row.id);
    setMode("edit");
    setArmDelete(false);
    setForm({
      code: row.code,
      name: row.name,
      startsOn: row.startsOn,
      endsOn: row.endsOn,
      status: row.status,
    });
    setError(null);
    setMessage(null);
  }

  async function save() {
    if (!form.code.trim() || !form.name.trim() || !form.startsOn || !form.endsOn) {
      setError("Укажите код, название и обе даты");
      return;
    }
    if (form.endsOn < form.startsOn) {
      setError("Дата окончания раньше даты начала");
      return;
    }
    const body = {
      code: form.code.trim(),
      name: form.name.trim(),
      startsOn: form.startsOn,
      endsOn: form.endsOn,
      status: form.status,
    };
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const saved =
        mode === "create" ? await createBudgetPeriod(body) : await updateBudgetPeriod(selectedId ?? "", body);
      await load();
      setSelectedId(saved.id);
      setMode(null);
      setMessage(mode === "create" ? `Период «${saved.code}» создан` : `Период «${saved.code}» сохранён`);
    } catch (err) {
      setError(humanError(err, "Не удалось сохранить период"));
    } finally {
      setBusy(false);
    }
  }

  async function remove(id: string) {
    setBusy(true);
    setError(null);
    try {
      await deleteBudgetPeriod(id);
      setSelectedId(null);
      setMode(null);
      setArmDelete(false);
      await load();
      setMessage("Период удалён");
    } catch (err) {
      setError(humanError(err, "Не удалось удалить период"));
    } finally {
      setBusy(false);
    }
  }

  return (
    <PanelFrame
      hint="Бюджетные периоды. Удаление запрещено, если период указан у сценария. Валюта в v1 одна и не ведётся отдельным справочником."
      createLabel="Создать период"
      onCreate={openCreate}
      error={error}
      message={message}
      filter={
        <select
          aria-label="Статус периода"
          className="h-11 rounded-md border border-hairline-strong bg-ink px-3 text-[13px] text-paper"
          value={statusFilter}
          onChange={(event) => setStatusFilter(event.target.value as BudgetPeriodStatus | "")}
        >
          <option value="">Все статусы</option>
          {PERIOD_STATUSES.map((status) => (
            <option key={status} value={status}>
              {periodStatusLabel(status)}
            </option>
          ))}
        </select>
      }
      table={
        <table className="w-full text-left text-[13px]">
          <thead className="border-b border-hairline text-mute">
            <tr>
              <th className="px-4 py-3 font-medium">Код</th>
              <th className="px-4 py-3 font-medium">Название</th>
              <th className="px-4 py-3 font-medium">Даты</th>
              <th className="px-4 py-3 font-medium">Статус</th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <tr
                key={row.id}
                className={cn(
                  "cursor-pointer border-b border-hairline last:border-0 hover:bg-panel-2",
                  selectedId === row.id && "bg-panel-2",
                )}
                onClick={() => {
                  setSelectedId(row.id);
                  setArmDelete(false);
                  if (mode === "edit") openEdit(row);
                  else setMode(null);
                }}
              >
                <td className="px-4 py-3 font-mono text-paper">{row.code}</td>
                <td className="px-4 py-3 text-dim">{row.name}</td>
                <td className="px-4 py-3 text-mute">
                  {row.startsOn} — {row.endsOn}
                </td>
                <td className="px-4 py-3 text-paper">{periodStatusLabel(row.status)}</td>
              </tr>
            ))}
            {rows.length === 0 && (
              <tr>
                <td colSpan={4} className="px-4 py-8 text-mute">
                  Периоды не найдены
                </td>
              </tr>
            )}
          </tbody>
        </table>
      }
      side={
        mode ? (
          <div className="flex h-full flex-col">
            <FormHeader title={mode === "create" ? "Новый период" : "Редактирование"} onClose={() => setMode(null)} />
            <div className="space-y-3 p-4">
              <Field label="Код" htmlFor="period-code">
                <Input id="period-code" value={form.code} maxLength={40} onChange={(event) => setForm((current) => ({ ...current, code: event.target.value }))} />
              </Field>
              <Field label="Название" htmlFor="period-name">
                <Input id="period-name" value={form.name} maxLength={120} onChange={(event) => setForm((current) => ({ ...current, name: event.target.value }))} />
              </Field>
              <Field label="Начало" htmlFor="period-start">
                <Input id="period-start" type="date" value={form.startsOn} onChange={(event) => setForm((current) => ({ ...current, startsOn: event.target.value }))} />
              </Field>
              <Field label="Окончание" htmlFor="period-end">
                <Input id="period-end" type="date" value={form.endsOn} onChange={(event) => setForm((current) => ({ ...current, endsOn: event.target.value }))} />
              </Field>
              <Field label="Статус" htmlFor="period-status">
                <select
                  id="period-status"
                  className={selectClass}
                  value={form.status}
                  onChange={(event) =>
                    setForm((current) => ({ ...current, status: event.target.value as BudgetPeriodStatus }))
                  }
                >
                  {PERIOD_STATUSES.map((status) => (
                    <option key={status} value={status}>
                      {periodStatusLabel(status)}
                    </option>
                  ))}
                </select>
              </Field>
              <div className="flex gap-2 pt-2">
                <Button variant="ghost" disabled={busy} onClick={() => setMode(null)}>
                  Отмена
                </Button>
                <Button disabled={busy} onClick={save}>
                  {mode === "create" ? "Создать" : "Сохранить"}
                </Button>
              </div>
            </div>
          </div>
        ) : selected ? (
          <div className="flex h-full flex-col">
            <header className="border-b border-hairline px-4 py-3">
              <p className="meta mb-1">Период</p>
              <h2 className="font-display text-2xl text-paper">{selected.name}</h2>
              <p className="mt-1 font-mono text-[12px] text-mute">{selected.code}</p>
            </header>
            <div className="space-y-3 p-4 text-[13px]">
              <div className="flex justify-between gap-2 border-b border-hairline pb-2">
                <span className="text-mute">Даты</span>
                <span className="text-paper">
                  {selected.startsOn} — {selected.endsOn}
                </span>
              </div>
              <div className="flex justify-between gap-2 border-b border-hairline pb-2">
                <span className="text-mute">Статус</span>
                <span className="text-paper">{periodStatusLabel(selected.status)}</span>
              </div>
              <div className="flex flex-wrap gap-2 pt-2">
                <Button variant="line" disabled={busy} onClick={() => openEdit(selected)}>
                  <Pencil size={14} />
                  Изменить
                </Button>
                {armDelete ? (
                  <Button variant="danger" disabled={busy} onClick={() => remove(selected.id)}>
                    Подтвердить удаление
                  </Button>
                ) : (
                  <Button variant="danger" disabled={busy} onClick={() => setArmDelete(true)}>
                    <Trash2 size={14} />
                    Удалить
                  </Button>
                )}
              </div>
            </div>
          </div>
        ) : (
          <EmptySide text="Выберите период или создайте новый." />
        )
      }
    />
  );
}
