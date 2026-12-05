import { useEffect, useState } from "react";
import { useNavigate } from "react-router-dom";
import { Building2, Calendar, Check, LogOut, Mail, Shield } from "lucide-react";
import { motion } from "motion/react";
import { useAuth } from "../auth/AuthContext";
import { Button } from "../components/ui/Button";
import { Field, Input } from "../components/ui/Input";
import { currentUser } from "../data/profile";
import { api, initialsOf, roleLabel, type User, type UserRole } from "../lib/api";
import { cn } from "../lib/cn";
import { AvatarChooser } from "../components/profile/AvatarChooser";
import { useAvatar, useAvatarChoice } from "../lib/avatar";
import { humanError } from "../lib/errors";
import {
  easeOutExpo,
  fadeUp,
  listItem,
  metricPop,
  springSoft,
  staggerContainer,
  staggerFast,
} from "../lib/motion";
const toneDot: Record<(typeof currentUser.activity)[number]["tone"], string> = {
  accent: "bg-accent",
  signal: "bg-signal",
  amber: "bg-amber",
  mute: "bg-mute",
};

const ROLE_TITLE: Record<UserRole, string> = {
  INITIATOR: "Инициатор проектов",
  EXPERT_ANALYST: "Эксперт · оценка портфеля",
  DECISION_MAKER: "ЛПР · утверждение портфеля",
  ADMIN: "Администратор системы",
};

const ROLE_ACCESS: Record<UserRole, string[]> = {
  INITIATOR: ["Реестр проектов", "Финансы", "Уведомления"],
  EXPERT_ANALYST: ["Реестр проектов", "Финансы", "Оценки SAW", "Уведомления"],
  DECISION_MAKER: ["Реестр проектов", "Оценки", "Оптимизация", "Портфели", "Уведомления"],
  ADMIN: [
    "Реестр проектов",
    "Финансы",
    "Оценки",
    "Оптимизация",
    "Портфели",
    "Уведомления",
    "Пользователи",
  ],
};

export function ProfilePage() {
  const navigate = useNavigate();
  const { user, logout, refreshMe } = useAuth();
  const [displayName, setDisplayName] = useState("");
  const [currentPassword, setCurrentPassword] = useState("");
  const [newPassword, setNewPassword] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [message, setMessage] = useState<string | null>(null);
  const [avatarOpen, setAvatarOpen] = useState(false);
  const avatar = useAvatar(user?.id);
  const avatarChoice = useAvatarChoice(user?.id);

  useEffect(() => {
    if (user) setDisplayName(user.displayName);
  }, [user]);

  if (!user) return null;
  const account = user;

  async function saveProfile() {
    setBusy(true);
    setError(null);
    setMessage(null);
    try {
      const name = displayName.trim();
      if (!name) {
        setError("Укажите имя");
        return;
      }
      if (newPassword && newPassword.length < 8) {
        setError("Новый пароль должен быть не короче 8 символов");
        return;
      }
      if (newPassword && !currentPassword) {
        setError("Укажите текущий пароль");
        return;
      }
      const body: Record<string, string> = {};
      if (name !== account.displayName) body.displayName = name;
      if (newPassword) {
        body.currentPassword = currentPassword;
        body.newPassword = newPassword;
      }
      if (Object.keys(body).length === 0) {
        setError("Нечего сохранять");
        return;
      }
      await api<User>("/api/v1/users/me", {
        method: "PUT",
        body: JSON.stringify(body),
      });
      await refreshMe();
      setCurrentPassword("");
      setNewPassword("");
      setMessage(newPassword ? "Профиль и пароль обновлены" : "Имя обновлено");
    } catch (err) {
      setError(humanError(err, "Не удалось сохранить профиль"));
    } finally {
      setBusy(false);
    }
  }

  return (
    <motion.div className="space-y-5" variants={staggerContainer} initial="hidden" animate="show">
      <motion.section
        variants={fadeUp}
        className="relative overflow-hidden rounded-xl border border-hairline bg-panel"
      >
        <div
          aria-hidden
          className="pointer-events-none absolute inset-0 opacity-[0.55]"
          style={{
            background:
              "radial-gradient(ellipse 80% 60% at 0% 0%, color-mix(in srgb, var(--color-accent) 22%, transparent), transparent 55%), radial-gradient(ellipse 50% 40% at 100% 100%, color-mix(in srgb, var(--color-signal) 12%, transparent), transparent 50%)",
          }}
        />
        <div
          aria-hidden
          className="pointer-events-none absolute inset-x-0 top-0 h-px bg-gradient-to-r from-transparent via-accent/50 to-transparent"
        />

        <div className="relative grid gap-8 p-6 sm:p-8 lg:grid-cols-[1.15fr_0.85fr] lg:items-end lg:gap-10">
          <div className="min-w-0">
            <p className="meta mb-4">Профиль</p>

            <div className="flex flex-wrap items-start gap-5">
              <div className="relative shrink-0">
                <motion.button
                  type="button"
                  initial={{ opacity: 0, scale: 0.9, rotate: -6 }}
                  animate={{ opacity: 1, scale: 1, rotate: 0 }}
                  transition={springSoft}
                  onClick={() => setAvatarOpen(true)}
                  data-cursor-label="Аватар"
                  className="relative grid size-[4.5rem] place-items-center overflow-hidden rounded-xl border border-hairline-strong bg-ink sm:size-20"
                >
                  {avatar ? (
                    <img src={avatar} alt="" className="size-full object-cover" />
                  ) : (
                    <span className="font-display text-2xl tracking-tight text-paper sm:text-3xl">
                      {initialsOf(user.displayName)}
                    </span>
                  )}
                  <motion.span
                    aria-hidden
                    className="absolute -right-1 -bottom-1 size-3 rotate-45 rounded-[1px] bg-accent"
                    animate={{ rotate: [45, 135, 45] }}
                    transition={{ duration: 8, repeat: Infinity, ease: "easeInOut" }}
                  />
                </motion.button>
                <button
                  type="button"
                  className="mt-2 block text-[11px] text-mute hover:text-paper"
                  onClick={() => setAvatarOpen(true)}
                >
                  Изменить
                </button>
              </div>

              <div className="min-w-0 flex-1">
                <h1 className="font-display text-[clamp(2rem,4vw,2.75rem)] leading-[1.05] text-paper">
                  {user.displayName}
                </h1>
                <p className="mt-2 text-[15px] text-mute">{ROLE_TITLE[user.role]}</p>
                <div className="mt-4 flex flex-wrap gap-2">
                  <span className="inline-flex items-center gap-1.5 rounded-full border border-hairline bg-accent-soft px-3 py-1 text-[12px] font-medium text-accent">
                    <Shield size={12} />
                    {roleLabel(user.role)}
                  </span>
                  <span className="inline-flex items-center gap-1.5 rounded-full border border-hairline bg-panel-2/60 px-3 py-1 text-[12px] text-dim">
                    <Building2 size={12} />
                    {user.blocked ? "Заблокирован" : "Активен"}
                  </span>
                </div>
              </div>
            </div>

            <div className="mt-6 flex flex-wrap gap-2">
              <Button
                variant="ghost"
                data-cursor-label="Выйти"
                onClick={async () => {
                  await logout();
                  navigate("/");
                }}
              >
                <LogOut size={14} />
                Выйти
              </Button>
            </div>
          </div>

          <motion.div
            variants={staggerFast}
            initial="hidden"
            animate="show"
            className="grid gap-3 sm:grid-cols-2 lg:grid-cols-1"
          >
            {[
              { icon: Mail, label: "Email", value: user.email },
              { icon: Shield, label: "Роль", value: roleLabel(user.role) },
              { icon: Calendar, label: "Организация", value: currentUser.organization },
            ].map((item) => (
              <motion.div
                key={item.label}
                variants={metricPop}
                className="flex items-start gap-3 rounded-lg border border-hairline bg-black/25 px-3.5 py-3 backdrop-blur-[2px]"
              >
                <item.icon className="mt-0.5 size-3.5 shrink-0 text-accent" strokeWidth={1.75} />
                <div className="min-w-0">
                  <p className="meta !normal-case !tracking-normal">{item.label}</p>
                  <p className="mt-0.5 truncate text-[13px] font-medium text-paper">{item.value}</p>
                </div>
              </motion.div>
            ))}
          </motion.div>
        </div>
      </motion.section>

      <AvatarChooser
        userId={account.id}
        initials={initialsOf(account.displayName)}
        choice={avatarChoice}
        open={avatarOpen}
        onClose={() => setAvatarOpen(false)}
        onMessage={(text) => {
          setError(null);
          setMessage(text);
        }}
      />

      <motion.section variants={fadeUp} className="overflow-hidden rounded-xl border border-hairline bg-panel">
        <header className="border-b border-hairline px-5 py-4">
          <p className="meta mb-1">Учётная запись</p>
          <h2 className="font-display text-2xl text-paper">Редактирование</h2>
        </header>
        <div className="grid gap-4 p-5 sm:grid-cols-2">
          <Field label="Имя" htmlFor="profile-name">
            <Input
              id="profile-name"
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
            />
          </Field>
          <div className="hidden sm:block" />
          <Field label="Текущий пароль" htmlFor="profile-current">
            <Input
              id="profile-current"
              type="password"
              autoComplete="current-password"
              value={currentPassword}
              onChange={(e) => setCurrentPassword(e.target.value)}
              placeholder="Нужен только для смены пароля"
            />
          </Field>
          <Field label="Новый пароль" htmlFor="profile-new">
            <Input
              id="profile-new"
              type="password"
              autoComplete="new-password"
              value={newPassword}
              onChange={(e) => setNewPassword(e.target.value)}
              placeholder="Оставьте пустым, чтобы не менять"
            />
          </Field>
          <div className="flex flex-wrap items-center gap-3 sm:col-span-2">
            <Button disabled={busy} onClick={saveProfile}>
              Сохранить
            </Button>
            {(error || message) && (
              <p className={cn("text-[13px]", error ? "text-reject" : "text-signal")}>
                {error ?? message}
              </p>
            )}
          </div>
        </div>
      </motion.section>

      <motion.div
        variants={staggerFast}
        initial="hidden"
        animate="show"
        className="grid grid-cols-2 overflow-hidden rounded-lg border border-hairline bg-panel sm:grid-cols-4"
      >
        {currentUser.stats.map((stat) => (
          <motion.div
            key={stat.label}
            variants={metricPop}
            className="border-r border-hairline px-4 py-4 last:border-r-0"
          >
            <p className="meta">{stat.label}</p>
            <p className="num mt-2 text-2xl text-paper">{stat.value}</p>
            <p className="mt-1 text-[12px] text-mute">{stat.hint}</p>
          </motion.div>
        ))}
      </motion.div>

      <motion.section variants={fadeUp} className="overflow-hidden rounded-xl border border-hairline bg-panel">
          <header className="border-b border-hairline px-5 py-4">
            <p className="meta mb-1">Активность</p>
            <h2 className="font-display text-2xl text-paper">Недавние события</h2>
          </header>
          <ul className="divide-y divide-hairline">
            {currentUser.activity.map((event, i) => (
              <motion.li
                key={event.id}
                variants={listItem}
                initial="hidden"
                animate="show"
                transition={{ delay: 0.1 + i * 0.05 }}
                className="flex gap-3 px-5 py-4"
              >
                <span className={cn("mt-1.5 size-2 shrink-0 rounded-full", toneDot[event.tone])} aria-hidden />
                <div className="min-w-0">
                  <p className="font-mono text-[10px] tracking-[0.06em] text-mute uppercase">{event.time}</p>
                  <p className="mt-1 text-[14px] font-medium text-paper">{event.title}</p>
                  <p className="mt-0.5 text-[13px] text-mute">{event.detail}</p>
                </div>
              </motion.li>
            ))}
          </ul>
      </motion.section>

      <motion.section variants={fadeUp} className="overflow-hidden rounded-xl border border-hairline bg-panel">
        <header className="border-b border-hairline px-5 py-4">
          <p className="meta mb-1">Доступ</p>
          <h2 className="text-[15px] font-medium text-paper">Разделы роли</h2>
        </header>
        <ul className="grid gap-2 p-4 sm:grid-cols-2">
          {ROLE_ACCESS[user.role].map((item, i) => (
            <motion.li
              key={item}
              initial={{ opacity: 0, y: 6 }}
              animate={{ opacity: 1, y: 0 }}
              transition={{ delay: 0.15 + i * 0.04, duration: 0.35, ease: easeOutExpo }}
              className="flex items-center gap-2.5 rounded-lg border border-hairline bg-panel-2/40 px-3 py-2.5"
            >
              <span className="grid size-5 place-items-center rounded-full bg-signal/15 text-signal">
                <Check size={12} strokeWidth={2.5} />
              </span>
              <span className="text-[13px] text-paper">{item}</span>
            </motion.li>
          ))}
        </ul>
      </motion.section>
    </motion.div>
  );
}
