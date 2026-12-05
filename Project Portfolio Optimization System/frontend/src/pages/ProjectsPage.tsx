import { useCallback, useEffect, useMemo, useState } from "react";
import { Plus } from "lucide-react";
import { motion } from "motion/react";
import { useAuth } from "../auth/AuthContext";
import { AssessmentPanel } from "../components/scoring/AssessmentPanel";
import { Button } from "../components/ui/Button";
import { Field, Input } from "../components/ui/Input";
import { graphql } from "../lib/api";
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

type ProjectCard = {
  id: string;
  code: string;
  title: string;
  description?: string | null;
  status: string;
  requestedBudget: string;
  department: { code: string; name: string };
  goals: { level: number; goal: { code: string; name: string } }[];
  initiator?: { displayName: string } | null;
};

const LIST_QUERY = `
  query Projects($filter: ProjectFilter) {
    projects(filter: $filter) {
      id code title description status requestedBudget
      department { code name }
      goals { level goal { code name } }
      initiator { displayName }
    }
    projectRegistryStats(filter: $filter) {
      totalCount
      totalRequestedBudget
      byStatus { status count }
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

export function ProjectsPage() {
  const { user } = useAuth();
  const [projects, setProjects] = useState<ProjectCard[]>([]);
  const [stats, setStats] = useState<{ totalCount: number; totalRequestedBudget: string } | null>(null);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [view, setView] = useState<RegistryView>("active");
  const [showForm, setShowForm] = useState(false);
  const [form, setForm] = useState({
    code: "",
    title: "",
    description: "",
    departmentCode: "IT",
    requestedBudget: "1000000",
    goalCode: "ALIGN",
    level: "3",
  });

  const selected = useMemo(
    () => projects.find((p) => p.id === selectedId) ?? null,
    [projects, selectedId],
  );

  const load = useCallback(async () => {
    const filter =
      view === "archive"
        ? { status: "ARCHIVED", excludeArchived: false }
        : { excludeArchived: true };
    const data = await graphql<{
      projects: ProjectCard[];
      projectRegistryStats: { totalCount: number; totalRequestedBudget: string };
    }>(LIST_QUERY, { filter });
    setProjects(data.projects);
    setStats(data.projectRegistryStats);
    setSelectedId((current) =>
      current && data.projects.some((project) => project.id === current) ? current : null,
    );
  }, [view]);

  useEffect(() => {
    load().catch((err) => setError(humanError(err, "Не удалось загрузить реестр")));
  }, [load]);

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
          description: form.description || null,
          departmentCode: form.departmentCode,
          ownerId: user.id,
          requestedBudget: form.requestedBudget,
          goals: [{ goalCode: form.goalCode, level: Number(form.level) }],
        },
      });
      setShowForm(false);
      setForm({ ...form, code: "", title: "", description: "" });
      await load();
    } catch (err) {
      setError(humanError(err, "Не удалось зарегистрировать инициативу"));
    } finally {
      setBusy(false);
    }
  }

  const canRegister = user?.role === "INITIATOR" || user?.role === "ADMIN";
  const canReview = user?.role === "EXPERT_ANALYST" || user?.role === "ADMIN";
  const canDecide = user?.role === "DECISION_MAKER" || user?.role === "ADMIN";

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
                  setShowForm(false);
                }}
              >
                Активные
              </Button>
              <Button
                variant={view === "archive" ? "primary" : "line"}
                onClick={() => {
                  setView("archive");
                  setShowForm(false);
                }}
              >
                Архив
              </Button>
            </div>
          </div>
          {canRegister && view === "active" && (
            <Button onClick={() => setShowForm((v) => !v)}>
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
                className="h-11 w-full rounded-md border border-hairline-strong bg-panel px-3 text-paper"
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
                className="h-11 w-full rounded-md border border-hairline-strong bg-panel px-3 text-paper"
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
              <Button disabled={busy || !form.code || !form.title} onClick={register}>
                Зарегистрировать
              </Button>
            </div>
          </div>
        )}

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
                    Реестр пуст
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </div>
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
            {selected.description && <p className="text-[14px] text-dim">{selected.description}</p>}
            <p className="text-[14px] text-paper">Запрос: {money(selected.requestedBudget)}</p>
            <ul className="space-y-1 text-[13px] text-mute">
              {selected.goals.map((g) => (
                <li key={g.goal.code}>
                  {g.goal.name} · уровень {g.level}
                </li>
              ))}
            </ul>
            {canReview &&
              (selected.status === "UNDER_REVIEW" ||
                selected.status === "EVALUATED" ||
                selected.status === "APPROVED_FOR_PORTFOLIO") && (
                <AssessmentPanel projectId={selected.id} disabled={busy || selected.status !== "UNDER_REVIEW"} />
              )}
            <div className="flex flex-wrap gap-2 border-t border-hairline pt-4">
              {canRegister && selected.status === "DRAFT" && (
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
