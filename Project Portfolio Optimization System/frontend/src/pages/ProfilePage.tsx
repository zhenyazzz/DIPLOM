import { useNavigate } from "react-router-dom";
import { LogOut, Mail, Shield } from "lucide-react";
import { motion } from "motion/react";
import { useAuth } from "../auth/AuthContext";
import { Button } from "../components/ui/Button";
import { initialsOf, roleLabel } from "../lib/api";
import { fadeUp, staggerContainer } from "../lib/motion";

export function ProfilePage() {
  const { user, logout } = useAuth();
  const navigate = useNavigate();

  if (!user) return null;

  return (
    <motion.div className="max-w-2xl space-y-5" variants={staggerContainer} initial="hidden" animate="show">
      <motion.section variants={fadeUp} className="rounded-xl border border-hairline bg-panel p-6 sm:p-8">
        <p className="meta mb-4">Профиль</p>
        <div className="flex items-start gap-4">
          <span className="grid size-16 place-items-center rounded-xl border border-hairline bg-ink font-display text-2xl text-accent">
            {initialsOf(user.displayName)}
          </span>
          <div>
            <h1 className="font-display text-3xl text-paper">{user.displayName}</h1>
            <p className="mt-1 flex items-center gap-2 text-[14px] text-mute">
              <Shield size={14} />
              {roleLabel(user.role)}
            </p>
            <p className="mt-1 flex items-center gap-2 text-[14px] text-dim">
              <Mail size={14} />
              {user.email}
            </p>
          </div>
        </div>
        <Button
          className="mt-6"
          variant="line"
          onClick={async () => {
            await logout();
            navigate("/");
          }}
        >
          <LogOut size={14} />
          Выйти
        </Button>
      </motion.section>

      <motion.section variants={fadeUp} className="rounded-xl border border-hairline bg-panel p-6 text-[14px] text-dim">
        <p className="meta mb-3">Доступ по вкладкам</p>
        <ul className="space-y-2">
          <li>Проекты – реестр и жизненный цикл инициатив</li>
          <li>Финансы – загрузка денежных потоков и финансовый снимок</li>
          <li>Оценки – критерии, модели и рейтинг SAW</li>
          <li>Оптимизация – локальная симуляция SAW / 0-1</li>
          <li>Уведомления – события после commit</li>
          {user.role === "ADMIN" && <li>Админ – роли и блокировка пользователей</li>}
        </ul>
      </motion.section>
    </motion.div>
  );
}
