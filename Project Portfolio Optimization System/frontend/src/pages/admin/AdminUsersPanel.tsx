import { useCallback, useEffect, useMemo, useState } from "react";
import { Pencil, Plus, Shield, Trash2, X } from "lucide-react";
import { motion } from "motion/react";
import { Button } from "../../components/ui/Button";
import { Field, Input } from "../../components/ui/Input";
import { api, roleLabel, type User, type UserRole } from "../../lib/api";
import { humanError } from "../../lib/errors";
import { fadeUp, staggerContainer } from "../../lib/motion";
import { cn } from "../../lib/cn";

const ROLES: UserRole[] = ["INITIATOR", "EXPERT_ANALYST", "DECISION_MAKER", "ADMIN"];

type FormMode = "create" | "edit" | null;

type UserForm = {
  email: string;
  displayName: string;
  password: string;
  role: UserRole;
};

const EMPTY_FORM: UserForm = {
  email: "",
  displayName: "",
  password: "",
  role: "INITIATOR",
};

export function AdminUsersPanel() {
  const [users, setUsers] = useState<User[]>([]);
  const [selectedId, setSelectedId] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [busy, setBusy] = useState(false);
  const [mode, setMode] = useState<FormMode>(null);
  const [form, setForm] = useState<UserForm>(EMPTY_FORM);

  const load = useCallback(async () => {
    setUsers(await api<User[]>("/api/v1/admin/users"));
  }, []);

  useEffect(() => {
    load().catch((err) => setError(humanError(err, "Нет доступа к списку пользователей")));
  }, [load]);

  const selected = useMemo(
    () => users.find((u) => u.id === selectedId) ?? null,
    [users, selectedId],
  );

  function openCreate() {
    setMode("create");
    setForm(EMPTY_FORM);
    setError(null);
    setMessage(null);
  }

  function openEdit(user: User) {
    setSelectedId(user.id);
    setMode("edit");
    setForm({
      email: user.email,
      displayName: user.displayName,
      password: "",
      role: user.role,
    });
    setError(null);
    setMessage(null);
  }

  function closeForm() {
    setMode(null);
    setForm(EMPTY_FORM);
  }

  async function saveForm() {
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      if (mode === "create") {
        if (!form.email.trim() || !form.displayName.trim() || form.password.length < 8) {
          setError("Укажите email, имя и пароль не короче 8 символов");
          return;
        }
        const created = await api<User>("/api/v1/admin/users", {
          method: "POST",
          body: JSON.stringify({
            email: form.email.trim(),
            displayName: form.displayName.trim(),
            password: form.password,
            role: form.role,
          }),
        });
        await load();
        setSelectedId(created.id);
        setMode(null);
        setMessage(`Пользователь «${created.displayName}» создан`);
      } else if (mode === "edit" && selectedId) {
        if (!form.email.trim() || !form.displayName.trim()) {
          setError("Укажите email и имя");
          return;
        }
        if (form.password && form.password.length < 8) {
          setError("Новый пароль должен быть не короче 8 символов");
          return;
        }
        const body: Record<string, string> = {
          email: form.email.trim(),
          displayName: form.displayName.trim(),
          role: form.role,
        };
        if (form.password) body.password = form.password;
        const updated = await api<User>(`/api/v1/admin/users/${selectedId}`, {
          method: "PUT",
          body: JSON.stringify(body),
        });
        await load();
        setMode(null);
        setMessage(`Пользователь «${updated.displayName}» обновлён`);
      }
    } catch (err) {
      setError(humanError(err, mode === "create" ? "Не удалось создать пользователя" : "Не удалось сохранить"));
    } finally {
      setBusy(false);
    }
  }

  async function removeUser(user: User) {
    if (!window.confirm(`Удалить «${user.displayName}» без возможности восстановления?`)) {
      return;
    }
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      await api<void>(`/api/v1/admin/users/${user.id}`, { method: "DELETE" });
      if (selectedId === user.id) {
        setSelectedId(null);
        setMode(null);
      }
      await load();
      setMessage(`Пользователь «${user.displayName}» удалён`);
    } catch (err) {
      setError(humanError(err, "Не удалось удалить пользователя"));
    } finally {
      setBusy(false);
    }
  }

  async function setBlocked(userId: string, blocked: boolean) {
    setBusy(true);
    setError(null);
    try {
      await api<User>(`/api/v1/admin/users/${userId}/blocked`, {
        method: "PUT",
        body: JSON.stringify({ blocked }),
      });
      await load();
      setMessage(blocked ? "Пользователь заблокирован" : "Пользователь разблокирован");
    } catch (err) {
      setError(humanError(err, "Не удалось изменить блокировку"));
    } finally {
      setBusy(false);
    }
  }

  return (
    <motion.div className="flex min-h-0 flex-1 flex-col gap-4" variants={staggerContainer} initial="hidden" animate="show">
      <div className="flex justify-end">
        <Button onClick={openCreate} data-cursor-label="Создать">
          <Plus size={14} />
          Создать пользователя
        </Button>
      </div>

      {(error || message) && (
        <p className={cn("text-[14px]", error ? "text-reject" : "text-signal")}>
          {error ?? message}
        </p>
      )}

      <div className="grid min-h-0 flex-1 gap-4 lg:grid-cols-[minmax(0,1fr)_minmax(18rem,24rem)]">
        <motion.div variants={fadeUp} className="overflow-hidden rounded-lg border border-hairline bg-panel">
          <table className="w-full text-left text-[13px]">
            <thead className="border-b border-hairline text-mute">
              <tr>
                <th className="px-4 py-3 font-medium">Пользователь</th>
                <th className="px-4 py-3 font-medium">Роль</th>
                <th className="px-4 py-3 font-medium">Статус</th>
              </tr>
            </thead>
            <tbody>
              {users.map((user) => (
                <tr
                  key={user.id}
                  className={cn(
                    "cursor-pointer border-b border-hairline last:border-0 hover:bg-panel-2",
                    selectedId === user.id && "bg-panel-2",
                  )}
                  onClick={() => {
                    setSelectedId(user.id);
                    if (mode === "edit") openEdit(user);
                    else setMode(null);
                  }}
                >
                  <td className="px-4 py-3">
                    <p className="text-paper">{user.displayName}</p>
                    <p className="text-[12px] text-mute">{user.email}</p>
                  </td>
                  <td className="px-4 py-3 text-dim">{roleLabel(user.role)}</td>
                  <td className="px-4 py-3">
                    <span
                      className={cn(
                        "rounded-full px-2 py-0.5 text-[11px]",
                        user.blocked ? "bg-reject/15 text-reject" : "bg-signal/15 text-signal",
                      )}
                    >
                      {user.blocked ? "Заблокирован" : "Активен"}
                    </span>
                  </td>
                </tr>
              ))}
              {users.length === 0 && (
                <tr>
                  <td colSpan={3} className="px-4 py-8 text-mute">
                    Пользователи не найдены
                  </td>
                </tr>
              )}
            </tbody>
          </table>
        </motion.div>

        <motion.section variants={fadeUp} className="overflow-hidden rounded-xl border border-hairline bg-panel">
          {mode ? (
            <div className="flex h-full flex-col">
              <header className="flex items-center justify-between border-b border-hairline px-4 py-3">
                <h2 className="text-[14px] font-medium text-paper">
                  {mode === "create" ? "Новый пользователь" : "Редактирование"}
                </h2>
                <button
                  type="button"
                  className="text-mute hover:text-paper"
                  onClick={closeForm}
                  aria-label="Закрыть"
                >
                  <X size={16} />
                </button>
              </header>
              <div className="space-y-3 p-4">
                <Field label="Имя" htmlFor="admin-name">
                  <Input
                    id="admin-name"
                    value={form.displayName}
                    onChange={(e) => setForm((f) => ({ ...f, displayName: e.target.value }))}
                  />
                </Field>
                <Field label="Email" htmlFor="admin-email">
                  <Input
                    id="admin-email"
                    type="email"
                    value={form.email}
                    onChange={(e) => setForm((f) => ({ ...f, email: e.target.value }))}
                  />
                </Field>
                <Field
                  label={mode === "create" ? "Пароль" : "Новый пароль (необязательно)"}
                  htmlFor="admin-password"
                >
                  <Input
                    id="admin-password"
                    type="password"
                    autoComplete="new-password"
                    value={form.password}
                    onChange={(e) => setForm((f) => ({ ...f, password: e.target.value }))}
                    placeholder={mode === "edit" ? "Оставьте пустым, чтобы не менять" : ""}
                  />
                </Field>
                <Field label="Роль" htmlFor="admin-role">
                  <select
                    id="admin-role"
                    className="h-11 w-full rounded-md border border-hairline-strong bg-ink px-3 text-[15px] text-paper"
                    value={form.role}
                    onChange={(e) =>
                      setForm((f) => ({ ...f, role: e.target.value as UserRole }))
                    }
                  >
                    {ROLES.map((role) => (
                      <option key={role} value={role}>
                        {roleLabel(role)}
                      </option>
                    ))}
                  </select>
                </Field>
                <div className="flex gap-2 pt-2">
                  <Button variant="ghost" disabled={busy} onClick={closeForm}>
                    Отмена
                  </Button>
                  <Button disabled={busy} onClick={saveForm}>
                    {mode === "create" ? "Создать" : "Сохранить"}
                  </Button>
                </div>
              </div>
            </div>
          ) : selected ? (
            <div className="flex h-full flex-col">
              <header className="border-b border-hairline px-4 py-3">
                <p className="meta mb-1">Карточка</p>
                <h2 className="font-display text-2xl text-paper">{selected.displayName}</h2>
                <p className="mt-1 font-mono text-[12px] text-mute">{selected.email}</p>
              </header>
              <div className="space-y-3 p-4 text-[13px]">
                <div className="flex justify-between gap-2 border-b border-hairline pb-2">
                  <span className="text-mute">Роль</span>
                  <span className="text-paper">{roleLabel(selected.role)}</span>
                </div>
                <div className="flex justify-between gap-2 border-b border-hairline pb-2">
                  <span className="text-mute">Статус</span>
                  <span className={selected.blocked ? "text-reject" : "text-signal"}>
                    {selected.blocked ? "Заблокирован" : "Активен"}
                  </span>
                </div>
                <div className="flex justify-between gap-2 border-b border-hairline pb-2">
                  <span className="text-mute">ID</span>
                  <span className="truncate font-mono text-[11px] text-dim">{selected.id}</span>
                </div>
                <div className="flex flex-wrap gap-2 pt-2">
                  <Button variant="line" disabled={busy} onClick={() => openEdit(selected)}>
                    <Pencil size={14} />
                    Изменить
                  </Button>
                  <Button
                    variant={selected.blocked ? "line" : "danger"}
                    disabled={busy}
                    onClick={() => setBlocked(selected.id, !selected.blocked)}
                  >
                    <Shield size={14} />
                    {selected.blocked ? "Разблокировать" : "Блокировать"}
                  </Button>
                  <Button variant="danger" disabled={busy} onClick={() => removeUser(selected)}>
                    <Trash2 size={14} />
                    Удалить
                  </Button>
                </div>
              </div>
            </div>
          ) : (
            <div className="flex h-full items-center justify-center px-6 py-16 text-sm text-mute">
              Выберите пользователя или создайте нового.
            </div>
          )}
        </motion.section>
      </div>
    </motion.div>
  );
}
