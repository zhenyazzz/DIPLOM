import { useCallback, useEffect, useMemo, useState } from "react";
import { Plus } from "lucide-react";
import { motion } from "motion/react";
import { useAuth } from "../auth/AuthContext";
import { AssessmentPanel } from "../components/scoring/AssessmentPanel";
import { Button } from "../components/ui/Button";
import { Field, Input } from "../components/ui/Input";
import { api, graphql } from "../lib/api";
import { humanError } from "../lib/errors";
import { PROJECT_STATUS_LABEL, money } from "../lib/status";
import { fadeUp, staggerContainer } from "../lib/motion";
import { cn } from "../lib/cn";
import {
  activeScoringModel,
  isAssessmentLocked,
  listAssessments,
  listScoringModels,
  pickAssessment,
} from "../lib/scoring";
import { listBudgetPeriods, listDepartments, type BudgetPeriod, type Department } from "../lib/reference";

type ProjectCard = {
  id: string;
  code: string;
  title: string;
  description?: string | null;
  status: string;
  requestedBudget: string;
  department: { id: string; code: string; name: string };
  goals: { level: number; goal: { id: string; code: string; name: string } }[];
  initiator?: { id: string; displayName: string } | null;
  businessCase?: string | null;
  plannedStart?: string | null;
  plannedFinish?: string | null;
  riskCategory?: string | null;
  currency?: string | null;
};

type DirectoryItem = { id: string; code: string; title: string };

type ProjectLink = {
  id: string;
  fromProjectId: string;
  toProjectId: string;
  linkType: string;
};

type RegisterForm = {
  code: string;
  title: string;
  description: string;
  departmentCode: string;
  requestedBudget: string;
  goalCode: string;
  level: string;
  businessCase: string;
  plannedStart: string;
  plannedFinish: string;
  riskCategory: string;
};

type EditDraft = {
  title: string;
  description: string;
  businessCase: string;
  requestedBudget: string;
  plannedStart: string;
  plannedFinish: string;
  riskCategory: string;
  currency: string;
};

const PAGE_SIZE = 8;

function overlapsPeriod(project: ProjectCard, period: BudgetPeriod): boolean {
  const start = project.plannedStart;
  const finish = project.plannedFinish;
  if (!start && !finish) return true;
  const periodStart = period.startsOn;
  const periodEnd = period.endsOn;
  if (start && start > periodEnd) return false;
  if (finish && finish < periodStart) return false;
  return true;
}

const SELECT_CLASS = "h-11 w-full rounded-md border border-hairline-strong bg-panel px-3 text-paper";

const RISK_LABEL: Record<string, string> = {
  LOW: "Низкий",
  MEDIUM: "Средний",
  HIGH: "Высокий",
  CRITICAL: "Критический",
};

const LINK_TYPE_LABEL: Record<string, string> = {
  DEPENDENCY: "Зависимость",
  MUTUAL_EXCLUSION: "Взаимоисключение",
};

const EMPTY_REGISTER: RegisterForm = {
  code: "",
  title: "",
  description: "",
  departmentCode: "IT",
  requestedBudget: "1000000",
  goalCode: "ALIGN",
  level: "3",
  businessCase: "",
  plannedStart: "",
  plannedFinish: "",
  riskCategory: "",
};

const LIST_QUERY = `
  query Projects($filter: ProjectFilter, $q: String, $page: Int, $size: Int) {
    projects(filter: $filter, q: $q, page: $page, size: $size) {
      id code title description status requestedBudget
      businessCase plannedStart plannedFinish riskCategory currency
      department { id code name }
      goals { level goal { id code name } }
      initiator { id displayName }
    }
    directory: projects(filter: { excludeArchived: false }) {
      id code title
    }
    projectRegistryStats(filter: $filter, q: $q) {
      totalCount
      totalRequestedBudget
    }
  }
`;

const REGISTER = `
  mutation Register($input: RegisterInitiativeInput!) {
    registerInitiative(input: $input) {
      id code status
    }
  }
`;

type RegistryView = "active" | "archive";

type Action =
  | {
      kind:
        | "submitInitiative"
        | "startReview"
        | "completeEvaluation"
        | "approveForPortfolio"
        | "archiveInitiative"
        | "unarchiveInitiative";
      id: string;
    }
  | { kind: "returnForRevision" | "rejectInitiative"; id: string; reason?: string };

function blank(value: string): string | null {
  const trimmed = value.trim();
  return trimmed.length === 0 ? null : trimmed;
}

function draftFrom(project: ProjectCard): EditDraft {
  return {
    title: project.title,
    description: project.description ?? "",
    businessCase: project.businessCase ?? "",
    requestedBudget: project.requestedBudget,
    plannedStart: project.plannedStart ?? "",
    plannedFinish: project.plannedFinish ?? "",
    riskCategory: project.riskCategory ?? "",
    currency: project.currency || "BYN",
  };
}

function linkCaption(link: ProjectLink, projectId: string): string {
  if (link.linkType === "MUTUAL_EXCLUSION") return "Взаимоисключение с";
  if (link.fromProjectId === projectId) return "Зависит от";
  return "Требуется для";
}

export function ProjectsPage() {
  const { user } = useAuth();
  const [projects, setProjects] = useState<ProjectCard[]>([]);
  const [directory, setDirectory] = useState<DirectoryItem[]>([]);
  const [links, setLinks] = useState<ProjectLink[]>([]);
  const [stats, setStats] = useState<{ totalCount: number; totalRequestedBudget: string } | null>(null);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [view, setView] = useState<RegistryView>("active");
  const [query, setQuery] = useState("");
  const [q, setQ] = useState("");
  const [page, setPage] = useState(0);
  const [departmentCode, setDepartmentCode] = useState("");
  const [periodId, setPeriodId] = useState("");
  const [departments, setDepartments] = useState<Department[]>([]);
  const [periods, setPeriods] = useState<BudgetPeriod[]>([]);
  const [showForm, setShowForm] = useState(false);
  const [editing, setEditing] = useState(false);
  const [edit, setEdit] = useState<EditDraft | null>(null);
  const [linkTarget, setLinkTarget] = useState("");
  const [linkType, setLinkType] = useState("DEPENDENCY");
  const [form, setForm] = useState<RegisterForm>(EMPTY_REGISTER);

  const selected = useMemo(
    () => projects.find((item) => item.id === selectedId) ?? null,
    [projects, selectedId],
  );

  const pageCount = Math.max(1, Math.ceil((stats?.totalCount ?? 0) / PAGE_SIZE));

  const selectedPeriod = useMemo(
    () => periods.find((period) => period.id === periodId) ?? null,
    [periodId, periods],
  );

  const load = useCallback(async () => {
    const filter: Record<string, unknown> =
      view === "archive"
        ? { status: "ARCHIVED", excludeArchived: false }
        : { excludeArchived: true };
    if (departmentCode) filter.departmentCode = departmentCode;
    const data = await graphql<{
      projects: ProjectCard[];
      directory: DirectoryItem[];
      projectRegistryStats: { totalCount: number; totalRequestedBudget: string };
    }>(LIST_QUERY, { filter, q: q || null, page, size: PAGE_SIZE });
    let rows = data.projects;
    if (selectedPeriod) {
      rows = rows.filter((project) => overlapsPeriod(project, selectedPeriod));
    }
    setProjects(rows);
    setDirectory(data.directory);
    setStats(
      selectedPeriod
        ? { totalCount: rows.length, totalRequestedBudget: data.projectRegistryStats.totalRequestedBudget }
        : data.projectRegistryStats,
    );
    setSelectedId((current) =>
      current && rows.some((project) => project.id === current) ? current : null,
    );
  }, [view, q, page, departmentCode, selectedPeriod]);

  useEffect(() => {
    Promise.all([listDepartments(true), listBudgetPeriods("")])
      .then(([deps, budgetPeriods]) => {
        setDepartments(deps);
        setPeriods(budgetPeriods);
      })
      .catch(() => undefined);
  }, []);

  useEffect(() => {
    const timer = window.setTimeout(() => {
      const next = query.trim();
      setQ((current) => {
        if (current !== next) setPage(0);
        return next;
      });
    }, 300);
    return () => window.clearTimeout(timer);
  }, [query]);

  useEffect(() => {
    load().catch((err) => setError(humanError(err, "Не удалось загрузить реестр")));
  }, [load]);

  useEffect(() => {
    setEditing(false);
    setEdit(null);
    setLinkTarget("");
  }, [selectedId]);

  useEffect(() => {
    if (!selectedId) {
      setLinks([]);
      return;
    }
    let cancelled = false;
    api<ProjectLink[]>(`/api/v1/projects/${selectedId}/links`)
      .then((rows) => {
        if (!cancelled) setLinks(rows);
      })
      .catch((err) => {
        if (!cancelled) setError(humanError(err, "Не удалось загрузить связи"));
      });
    return () => {
      cancelled = true;
    };
  }, [selectedId]);

  async function reloadLinks(projectId: string) {
    const rows = await api<ProjectLink[]>(`/api/v1/projects/${projectId}/links`);
    setLinks(rows);
  }

  async function ensureAssessmentsSubmitted(projectId: string) {
    const models = await listScoringModels();
    const model = activeScoringModel(models);
    if (!model) throw { detail: "Нет активной модели оценки" };
    const rows = await listAssessments(projectId, model.id);
    const missing = model.weights.filter((weight) => {
      const assessment = pickAssessment(rows, weight.criterionId);
      return !isAssessmentLocked(assessment);
    });
    if (missing.length > 0) {
      throw {
        detail: `Сначала сдайте критерии: ${missing.map((item) => item.criterionName).join(", ")}`,
      };
    }
  }

  async function runAction(action: Action) {
    setBusy(true);
    setError(null);
    try {
      if (action.kind === "completeEvaluation") {
        await ensureAssessmentsSubmitted(action.id);
      }
      const mutation =
        action.kind === "returnForRevision" || action.kind === "rejectInitiative"
          ? `mutation($id: ID!, $reason: String) { ${action.kind}(id: $id, reason: $reason) { id status } }`
          : `mutation($id: ID!) { ${action.kind}(id: $id) { id status } }`;
      await graphql(mutation, {
        id: action.id,
        ...("reason" in action ? { reason: action.reason } : {}),
      });
      await load();
    } catch (err) {
      setError(humanError(err, "Операция отклонена"));
    } finally {
      setBusy(false);
    }
  }

  async function register() {
    if (!user) return;
    setBusy(true);
    setError(null);
    try {
      await graphql(REGISTER, {
        input: {
          code: form.code,
          title: form.title,
          description: blank(form.description),
          departmentCode: form.departmentCode,
          ownerId: user.id,
          requestedBudget: form.requestedBudget,
          goals: [{ goalCode: form.goalCode, level: Number(form.level) }],
          businessCase: blank(form.businessCase),
          plannedStart: blank(form.plannedStart),
          plannedFinish: blank(form.plannedFinish),
          riskCategory: blank(form.riskCategory),
          currency: "BYN",
        },
      });
      setShowForm(false);
      setForm({ ...EMPTY_REGISTER, departmentCode: form.departmentCode, goalCode: form.goalCode, level: form.level });
      setPage(0);
      await load();
    } catch (err) {
      setError(humanError(err, "Не удалось зарегистрировать инициативу"));
    } finally {
      setBusy(false);
    }
  }

  async function saveCard() {
    if (!selected || !edit) return;
    setBusy(true);
    setError(null);
    try {
      await api(`/api/v1/projects/${selected.id}`, {
        method: "PUT",
        body: JSON.stringify({
          title: edit.title.trim(),
          description: blank(edit.description),
          businessCase: blank(edit.businessCase),
          departmentId: selected.department.id,
          requestedBudget: edit.requestedBudget,
          goals: selected.goals.map((item) => ({ goalId: item.goal.id, level: item.level })),
          plannedStart: blank(edit.plannedStart),
          plannedFinish: blank(edit.plannedFinish),
          riskCategory: blank(edit.riskCategory),
          currency: edit.currency || "BYN",
        }),
      });
      setEditing(false);
      await load();
    } catch (err) {
      setError(humanError(err, "Не удалось сохранить карточку"));
    } finally {
      setBusy(false);
    }
  }

  async function addLink() {
    if (!selected || !linkTarget) return;
    setBusy(true);
    setError(null);
    try {
      await api(`/api/v1/projects/${selected.id}/links`, {
        method: "POST",
        body: JSON.stringify({ toProjectId: linkTarget, linkType }),
      });
      setLinkTarget("");
      await reloadLinks(selected.id);
    } catch (err) {
      setError(humanError(err, "Не удалось добавить связь"));
    } finally {
      setBusy(false);
    }
  }

  async function removeLink(linkId: string) {
    if (!selected) return;
    setBusy(true);
    setError(null);
    try {
      await api(`/api/v1/projects/${selected.id}/links/${linkId}`, { method: "DELETE" });
      await reloadLinks(selected.id);
    } catch (err) {
      setError(humanError(err, "Не удалось удалить связь"));
    } finally {
      setBusy(false);
    }
  }

  const canRegister = user?.role === "INITIATOR" || user?.role === "ADMIN";
  const canReview = user?.role === "EXPERT_ANALYST" || user?.role === "ADMIN";
  const canDecide = user?.role === "DECISION_MAKER" || user?.role === "ADMIN";
  const ownsCard = Boolean(user && selected?.initiator?.id === user.id);
  const canChangeLinks = Boolean(selected && (ownsCard || user?.role === "ADMIN"));
  const canEditCard = Boolean(
    selected &&
      canChangeLinks &&
      (selected.status === "DRAFT" || selected.status === "RETURNED_FOR_REVISION"),
  );
  const linkChoices = directory.filter((item) => item.id !== selected?.id);

  return (
    <motion.div className="grid gap-5 xl:grid-cols-[1.15fr_0.85fr]" variants={staggerContainer} initial="hidden" animate="show">
      <motion.section variants={fadeUp} className="min-w-0">
        <div className="mb-7 flex flex-wrap items-end justify-between gap-4 border-b border-hairline pb-6">
          <div>
            <p className="meta mb-3">Реестр</p>
            <h1 className="font-display text-4xl text-paper sm:text-5xl">
              {view === "archive" ? "Архив" : "Проекты"}
            </h1>
            <p className="mt-2 text-[15px] text-mute">
              {stats ? `${stats.totalCount} инициатив · ${money(stats.totalRequestedBudget)}` : "Реестр инициатив"}
            </p>
            <div className="mt-4 flex gap-2">
              <Button
                variant={view === "active" ? "primary" : "line"}
                onClick={() => {
                  setView("active");
                  setPage(0);
                  setShowForm(false);
                }}
              >
                Активные
              </Button>
              <Button
                variant={view === "archive" ? "primary" : "line"}
                onClick={() => {
                  setView("archive");
                  setPage(0);
                  setShowForm(false);
                }}
              >
                Архив
              </Button>
            </div>
          </div>
          {canRegister && view === "active" && (
            <Button onClick={() => setShowForm((value) => !value)}>
              <Plus size={14} />
              Новая инициатива
            </Button>
          )}
        </div>

        {error && <p className="mb-4 text-[14px] text-reject">{error}</p>}

        {showForm && view === "active" && (
          <div className="mb-5 grid gap-3 rounded-lg border border-hairline bg-panel p-4 sm:grid-cols-2">
            <Field label="Код" htmlFor="code">
              <Input id="code" value={form.code} onChange={(e) => setForm({ ...form, code: e.target.value })} />
            </Field>
            <Field label="Название" htmlFor="title">
              <Input id="title" value={form.title} onChange={(e) => setForm({ ...form, title: e.target.value })} />
            </Field>
            <Field label="Подразделение" htmlFor="dept">
              <select
                id="dept"
                className={SELECT_CLASS}
                value={form.departmentCode}
                onChange={(e) => setForm({ ...form, departmentCode: e.target.value })}
              >
                <option value="IT">IT</option>
                <option value="FIN">FIN</option>
                <option value="OPS">OPS</option>
              </select>
            </Field>
            <Field label="Бюджет" htmlFor="budget">
              <Input
                id="budget"
                value={form.requestedBudget}
                onChange={(e) => setForm({ ...form, requestedBudget: e.target.value })}
              />
            </Field>
            <Field label="Цель" htmlFor="goal">
              <select
                id="goal"
                className={SELECT_CLASS}
                value={form.goalCode}
                onChange={(e) => setForm({ ...form, goalCode: e.target.value })}
              >
                <option value="ALIGN">ALIGN</option>
                <option value="VALUE">VALUE</option>
                <option value="RISK">RISK</option>
              </select>
            </Field>
            <Field label="Уровень вклада 1–5" htmlFor="level">
              <Input id="level" value={form.level} onChange={(e) => setForm({ ...form, level: e.target.value })} />
            </Field>
            <div className="sm:col-span-2">
              <Field label="Описание" htmlFor="desc">
                <Input
                  id="desc"
                  value={form.description}
                  onChange={(e) => setForm({ ...form, description: e.target.value })}
                />
              </Field>
            </div>
            <div className="sm:col-span-2">
              <Field label="Бизнес-обоснование" htmlFor="reg-case">
                <textarea
                  id="reg-case"
                  className="min-h-24 w-full rounded-md border border-hairline-strong bg-panel px-3.5 py-2.5 text-[15px] text-paper outline-none focus:border-paper"
                  value={form.businessCase}
                  onChange={(e) => setForm({ ...form, businessCase: e.target.value })}
                />
              </Field>
            </div>
            <Field label="Плановое начало" htmlFor="reg-start">
              <Input
                id="reg-start"
                type="date"
                value={form.plannedStart}
                onChange={(e) => setForm({ ...form, plannedStart: e.target.value })}
              />
            </Field>
            <Field label="Плановое окончание" htmlFor="reg-finish">
              <Input
                id="reg-finish"
                type="date"
                value={form.plannedFinish}
                onChange={(e) => setForm({ ...form, plannedFinish: e.target.value })}
              />
            </Field>
            <Field label="Категория риска" htmlFor="reg-risk">
              <select
                id="reg-risk"
                className={SELECT_CLASS}
                value={form.riskCategory}
                onChange={(e) => setForm({ ...form, riskCategory: e.target.value })}
              >
                <option value="">Не задана</option>
                <option value="LOW">Низкий</option>
                <option value="MEDIUM">Средний</option>
                <option value="HIGH">Высокий</option>
                <option value="CRITICAL">Критический</option>
              </select>
            </Field>
            <Field label="Валюта" htmlFor="reg-currency">
              <select id="reg-currency" className={SELECT_CLASS} value="BYN" onChange={() => undefined}>
                <option value="BYN">BYN</option>
              </select>
            </Field>
            <div className="sm:col-span-2">
              <Button disabled={busy || !form.code || !form.title} onClick={register}>
                Зарегистрировать
              </Button>
            </div>
          </div>
        )}

        <div className="mb-3 grid gap-3 sm:grid-cols-3">
          <Field label="Поиск по коду или названию" htmlFor="project-q">
            <Input
              id="project-q"
              value={query}
              placeholder="Например, PRJ-CRM"
              onChange={(e) => setQuery(e.target.value)}
            />
          </Field>
          <Field label="Подразделение" htmlFor="project-dept">
            <select
              id="project-dept"
              className={SELECT_CLASS}
              value={departmentCode}
              onChange={(e) => {
                setDepartmentCode(e.target.value);
                setPage(0);
              }}
            >
              <option value="">Все</option>
              {departments.map((department) => (
                <option key={department.id} value={department.code}>
                  {department.code} · {department.name}
                </option>
              ))}
            </select>
          </Field>
          <Field label="Период планирования" htmlFor="project-period">
            <select
              id="project-period"
              className={SELECT_CLASS}
              value={periodId}
              onChange={(e) => {
                setPeriodId(e.target.value);
                setPage(0);
              }}
            >
              <option value="">Все</option>
              {periods.map((period) => (
                <option key={period.id} value={period.id}>
                  {period.code} · {period.name}
                </option>
              ))}
            </select>
          </Field>
        </div>

        <div className="overflow-hidden rounded-lg border border-hairline bg-panel">
          <table className="w-full text-left text-[13px]">
            <thead className="border-b border-hairline text-mute">
              <tr>
                <th className="px-4 py-3 font-medium">Код</th>
                <th className="px-4 py-3 font-medium">Название</th>
                <th className="px-4 py-3 font-medium">Статус</th>
                <th className="px-4 py-3 font-medium">Бюджет</th>
              </tr>
            </thead>
            <tbody>
              {projects.map((project) => (
                <tr
                  key={project.id}
                  className={cn(
                    "cursor-pointer border-b border-hairline last:border-0 hover:bg-panel-2/60",
                    selectedId === project.id && "bg-panel-2",
                  )}
                  onClick={() => setSelectedId(project.id)}
                >
                  <td className="px-4 py-3 font-mono text-[12px] text-accent">{project.code}</td>
                  <td className="px-4 py-3 text-paper">{project.title}</td>
                  <td className="px-4 py-3 text-dim">
                    {PROJECT_STATUS_LABEL[project.status] ?? project.status}
                  </td>
                  <td className="px-4 py-3 text-dim">{money(project.requestedBudget)}</td>
                </tr>
              ))}
              {projects.length === 0 && (
                <tr>
                  <td colSpan={4} className="px-4 py-8 text-center text-mute">
                    {q ? "Ничего не найдено" : "Реестр пуст"}
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>

        {(pageCount > 1 || page > 0) && (
          <div className="mt-3 flex items-center justify-between gap-3">
            <Button variant="line" disabled={busy || page <= 0} onClick={() => setPage((current) => current - 1)}>
              Назад
            </Button>
            <p className="text-[13px] text-mute">
              Страница {page + 1} из {pageCount}
            </p>
            <Button
              variant="line"
              disabled={busy || page + 1 >= pageCount}
              onClick={() => setPage((current) => current + 1)}
            >
              Дальше
            </Button>
          </div>
        )}
      </motion.section>

      <motion.aside variants={fadeUp} className="rounded-xl border border-hairline bg-panel p-5 sm:p-6">
        {!selected ? (
          <p className="text-[14px] text-mute">Выберите инициативу в реестре.</p>
        ) : (
          <div className="space-y-4">
            <div>
              <p className="meta mb-2">{selected.code}</p>
              <h2 className="font-display text-2xl text-paper">{selected.title}</h2>
              <p className="mt-2 text-[14px] text-dim">
                {PROJECT_STATUS_LABEL[selected.status] ?? selected.status} · {selected.department.name}
              </p>
            </div>

            {editing && edit ? (
              <div className="grid gap-3">
                <Field label="Название" htmlFor="edit-title">
                  <Input id="edit-title" value={edit.title} onChange={(e) => setEdit({ ...edit, title: e.target.value })} />
                </Field>
                <Field label="Описание" htmlFor="edit-desc">
                  <Input
                    id="edit-desc"
                    value={edit.description}
                    onChange={(e) => setEdit({ ...edit, description: e.target.value })}
                  />
                </Field>
                <Field label="Бизнес-обоснование" htmlFor="edit-case">
                  <textarea
                    id="edit-case"
                    className="min-h-24 w-full rounded-md border border-hairline-strong bg-panel px-3.5 py-2.5 text-[15px] text-paper outline-none focus:border-paper"
                    value={edit.businessCase}
                    onChange={(e) => setEdit({ ...edit, businessCase: e.target.value })}
                  />
                </Field>
                <Field label="Бюджет" htmlFor="edit-budget">
                  <Input
                    id="edit-budget"
                    value={edit.requestedBudget}
                    onChange={(e) => setEdit({ ...edit, requestedBudget: e.target.value })}
                  />
                </Field>
                <Field label="Плановое начало" htmlFor="edit-start">
                  <Input
                    id="edit-start"
                    type="date"
                    value={edit.plannedStart}
                    onChange={(e) => setEdit({ ...edit, plannedStart: e.target.value })}
                  />
                </Field>
                <Field label="Плановое окончание" htmlFor="edit-finish">
                  <Input
                    id="edit-finish"
                    type="date"
                    value={edit.plannedFinish}
                    onChange={(e) => setEdit({ ...edit, plannedFinish: e.target.value })}
                  />
                </Field>
                <Field label="Категория риска" htmlFor="edit-risk">
                  <select
                    id="edit-risk"
                    className={SELECT_CLASS}
                    value={edit.riskCategory}
                    onChange={(e) => setEdit({ ...edit, riskCategory: e.target.value })}
                  >
                    <option value="">Не задана</option>
                    <option value="LOW">Низкий</option>
                    <option value="MEDIUM">Средний</option>
                    <option value="HIGH">Высокий</option>
                    <option value="CRITICAL">Критический</option>
                  </select>
                </Field>
                <Field label="Валюта" htmlFor="edit-currency">
                  <select
                    id="edit-currency"
                    className={SELECT_CLASS}
                    value={edit.currency || "BYN"}
                    onChange={(e) => setEdit({ ...edit, currency: e.target.value })}
                  >
                    <option value="BYN">BYN</option>
                  </select>
                </Field>
                <div className="flex flex-wrap gap-2">
                  <Button disabled={busy || !edit.title.trim()} onClick={saveCard}>
                    Сохранить
                  </Button>
                  <Button variant="line" disabled={busy} onClick={() => setEditing(false)}>
                    Отмена
                  </Button>
                </div>
              </div>
            ) : (
              <>
                {selected.description && <p className="text-[14px] text-dim">{selected.description}</p>}
                {selected.businessCase && (
                  <p className="text-[14px] text-paper">
                    <span className="text-mute">Обоснование. </span>
                    {selected.businessCase}
                  </p>
                )}
                <p className="text-[14px] text-dim">
                  План: {selected.plannedStart || "—"} — {selected.plannedFinish || "—"}
                </p>
                <p className="text-[14px] text-dim">
                  Риск: {selected.riskCategory ? (RISK_LABEL[selected.riskCategory] ?? selected.riskCategory) : "—"}
                  {" · "}
                  Валюта: {selected.currency || "BYN"}
                </p>
                <p className="text-[14px] text-paper">Запрос: {money(selected.requestedBudget)}</p>
                <ul className="space-y-1 text-[13px] text-mute">
                  {selected.goals.map((item) => (
                    <li key={item.goal.code}>
                      {item.goal.name} · уровень {item.level}
                    </li>
                  ))}
                </ul>
              </>
            )}

            <div className="space-y-3 border-t border-hairline pt-4">
              <p className="text-[13px] font-medium text-dim">Связи</p>
              {links.length === 0 && <p className="text-[13px] text-mute">Связей нет</p>}
              <ul className="space-y-2">
                {links.map((link) => {
                  const otherId = link.fromProjectId === selected.id ? link.toProjectId : link.fromProjectId;
                  const other = directory.find((item) => item.id === otherId);
                  return (
                    <li key={link.id} className="flex items-center justify-between gap-3 text-[13px]">
                      <span className="text-paper">
                        {linkCaption(link, selected.id)} {other ? other.code : otherId.slice(0, 8)}
                        <span className="text-mute"> · {LINK_TYPE_LABEL[link.linkType] ?? link.linkType}</span>
                      </span>
                      {canChangeLinks && (
                        <Button variant="ghost" disabled={busy} onClick={() => removeLink(link.id)}>
                          Убрать
                        </Button>
                      )}
                    </li>
                  );
                })}
              </ul>
              {canChangeLinks && (
                <div className="grid gap-2">
                  <select
                    className={SELECT_CLASS}
                    value={linkTarget}
                    onChange={(e) => setLinkTarget(e.target.value)}
                    aria-label="Связанный проект"
                  >
                    <option value="">Выберите проект</option>
                    {linkChoices.map((item) => (
                      <option key={item.id} value={item.id}>
                        {item.code} · {item.title}
                      </option>
                    ))}
                  </select>
                  <select
                    className={SELECT_CLASS}
                    value={linkType}
                    onChange={(e) => setLinkType(e.target.value)}
                    aria-label="Тип связи"
                  >
                    <option value="DEPENDENCY">Зависимость</option>
                    <option value="MUTUAL_EXCLUSION">Взаимоисключение</option>
                  </select>
                  <Button variant="line" disabled={busy || !linkTarget} onClick={addLink}>
                    Добавить связь
                  </Button>
                </div>
              )}
            </div>

            {canReview &&
              (selected.status === "UNDER_REVIEW" ||
                selected.status === "EVALUATED" ||
                selected.status === "APPROVED_FOR_PORTFOLIO") && (
                <AssessmentPanel projectId={selected.id} disabled={busy || selected.status !== "UNDER_REVIEW"} />
              )}
            <div className="flex flex-wrap gap-2 border-t border-hairline pt-4">
              {canEditCard && !editing && (
                <Button
                  variant="line"
                  disabled={busy}
                  onClick={() => {
                    setEdit(draftFrom(selected));
                    setEditing(true);
                  }}
                >
                  Изменить карточку
                </Button>
              )}
              {canRegister && (selected.status === "DRAFT" || selected.status === "RETURNED_FOR_REVISION") && (
                <Button disabled={busy} onClick={() => runAction({ kind: "submitInitiative", id: selected.id })}>
                  Подать
                </Button>
              )}
              {canReview && selected.status === "SUBMITTED" && (
                <Button disabled={busy} onClick={() => runAction({ kind: "startReview", id: selected.id })}>
                  На экспертизу
                </Button>
              )}
              {canReview && selected.status === "UNDER_REVIEW" && (
                <Button disabled={busy} onClick={() => runAction({ kind: "completeEvaluation", id: selected.id })}>
                  Завершить оценку
                </Button>
              )}
              {canDecide && selected.status === "EVALUATED" && (
                <>
                  <Button disabled={busy} onClick={() => runAction({ kind: "approveForPortfolio", id: selected.id })}>
                    В портфель
                  </Button>
                  <Button
                    variant="line"
                    disabled={busy}
                    onClick={() =>
                      runAction({ kind: "returnForRevision", id: selected.id, reason: "Нужна доработка" })
                    }
                  >
                    На доработку
                  </Button>
                  <Button
                    variant="danger"
                    disabled={busy}
                    onClick={() => runAction({ kind: "rejectInitiative", id: selected.id, reason: "Отклонено" })}
                  >
                    Отклонить
                  </Button>
                </>
              )}
              {user?.role === "ADMIN" && selected.status !== "ARCHIVED" && (
                <Button
                  variant="ghost"
                  disabled={busy}
                  onClick={() => runAction({ kind: "archiveInitiative", id: selected.id })}
                >
                  В архив
                </Button>
              )}
              {user?.role === "ADMIN" && selected.status === "ARCHIVED" && (
                <Button
                  disabled={busy}
                  onClick={() => runAction({ kind: "unarchiveInitiative", id: selected.id })}
                >
                  Вернуть из архива
                </Button>
              )}
            </div>
          </div>
        )}
      </motion.aside>
    </motion.div>
  );
}
