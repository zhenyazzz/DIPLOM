import { useCallback, useEffect, useState } from "react";
import { Shield } from "lucide-react";
import { motion } from "motion/react";
import { Button } from "../components/ui/Button";
import { api, roleLabel, type ApiError, type User, type UserRole } from "../lib/api";
import { fadeUp, staggerContainer } from "../lib/motion";

const ROLES: UserRole[] = ["INITIATOR", "EXPERT_ANALYST", "DECISION_MAKER", "ADMIN"];

export function AdminPage() {
  const [users, setUsers] = useState<User[]>([]);
  const [error, setError] = useState<string | null>(null);
  const [busyId, setBusyId] = useState<string | null>(null);

  const load = useCallback(async () => {
    setUsers(await api<User[]>("/api/v1/admin/users"));
  }, []);

  useEffect(() => {
    load().catch((err: ApiError) => setError(err.detail ?? "Нет доступа к списку пользователей"));
  }, [load]);

  async function changeRole(userId: string, role: UserRole) {
    setBusyId(userId);
    try {
      await api<User>(`/api/v1/admin/users/${userId}/role`, {
        method: "PUT",
        body: JSON.stringify({ role }),
      });
      await load();
    } catch (err) {
      setError((err as ApiError).detail ?? "Не удалось сменить роль");
    } finally {
      setBusyId(null);
    }
  }

  async function setBlocked(userId: string, blocked: boolean) {
    setBusyId(userId);
    try {
      await api<User>(`/api/v1/admin/users/${userId}/blocked`, {
        method: "PUT",
        body: JSON.stringify({ blocked }),
      });
      await load();
    } catch (err) {
      setError((err as ApiError).detail ?? "Не удалось изменить блокировку");
    } finally {
      setBusyId(null);
    }
  }

  return (
    <motion.div variants={staggerContainer} initial="hidden" animate="show">
      <motion.div variants={fadeUp} className="mb-7 border-b border-hairline pb-6">
        <p className="meta mb-3">Пользователи</p>
        <h1 className="font-display text-4xl text-paper sm:text-5xl">Админ</h1>
        <p className="mt-2 text-[15px] text-mute">Роли и блокировка учётных записей</p>
      </motion.div>

      {error && <p className="mb-4 text-[14px] text-reject">{error}</p>}

      <motion.div variants={fadeUp} className="overflow-hidden rounded-lg border border-hairline bg-panel">
        <table className="w-full text-left text-[13px]">
          <thead className="border-b border-hairline text-mute">
            <tr>
              <th className="px-4 py-3 font-medium">Пользователь</th>
              <th className="px-4 py-3 font-medium">Роль</th>
              <th className="px-4 py-3 font-medium">Статус</th>
              <th className="px-4 py-3 font-medium">Действия</th>
            </tr>
          </thead>
          <tbody>
            {users.map((user) => (
              <tr key={user.id} className="border-b border-hairline last:border-0">
                <td className="px-4 py-3">
                  <p className="text-paper">{user.displayName}</p>
                  <p className="text-[12px] text-mute">{user.email}</p>
                </td>
                <td className="px-4 py-3">
                  <select
                    className="h-9 rounded-md border border-hairline-strong bg-ink px-2 text-paper"
                    value={user.role}
                    disabled={busyId === user.id}
                    onChange={(e) => changeRole(user.id, e.target.value as UserRole)}
                  >
                    {ROLES.map((role) => (
                      <option key={role} value={role}>
                        {roleLabel(role)}
                      </option>
                    ))}
                  </select>
                </td>
                <td className="px-4 py-3 text-dim">{user.blocked ? "Заблокирован" : "Активен"}</td>
                <td className="px-4 py-3">
                  <Button
                    variant={user.blocked ? "line" : "danger"}
                    disabled={busyId === user.id}
                    onClick={() => setBlocked(user.id, !user.blocked)}
                  >
                    <Shield size={14} />
                    {user.blocked ? "Разблокировать" : "Блокировать"}
                  </Button>
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </motion.div>
    </motion.div>
  );
}
