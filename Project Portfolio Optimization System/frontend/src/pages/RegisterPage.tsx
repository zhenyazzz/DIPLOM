import { useState } from "react";
import type { FormEvent } from "react";
import { Link, Navigate, useNavigate } from "react-router-dom";
import { ArrowUpRight, LoaderCircle } from "lucide-react";
import { motion } from "motion/react";
import { useAuth } from "../auth/AuthContext";
import { AmbientField } from "../components/ambient/AmbientField";
import { Button } from "../components/ui/Button";
import { Field, Input } from "../components/ui/Input";
import { ThemeToggle } from "../components/ui/ThemeToggle";
import { humanError } from "../lib/errors";
import { easeOutExpo, fadeUp, scaleIn, staggerContainer } from "../lib/motion";

export function RegisterPage() {
  const navigate = useNavigate();
  const { user, loading, register } = useAuth();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [displayName, setDisplayName] = useState("");
  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");

  if (!loading && user) {
    return <Navigate to="/projects" replace />;
  }

  async function onSubmit(event: FormEvent) {
    event.preventDefault();
    setBusy(true);
    setError(null);
    try {
      await register(email.trim(), displayName.trim(), password);
      navigate("/projects");
    } catch (err) {
      setError(humanError(err, "Не удалось зарегистрироваться"));
    } finally {
      setBusy(false);
    }
  }

  return (
    <div className="relative min-h-svh overflow-hidden bg-black text-paper">
      <AmbientField dense className="opacity-90" />
      <div className="pointer-events-none absolute inset-0 bg-gradient-to-b from-black/35 via-transparent to-black/45" />

      <header className="relative z-20 mx-auto flex h-16 max-w-[1120px] items-center justify-between px-5 lg:px-8">
        <Link to="/" className="flex items-center gap-3">
          <span className="grid size-8 place-items-center rounded-md bg-accent text-[13px] font-semibold text-accent-ink">
            P
          </span>
          <span className="font-display text-[18px] text-paper">PORTFEL</span>
        </Link>
        <div className="flex items-center gap-3">
          <ThemeToggle />
          <Button variant="line" className="h-10 px-4" onClick={() => navigate("/login")}>
            Войти
          </Button>
        </div>
      </header>

      <div className="relative z-10 mx-auto flex min-h-[calc(100svh-4rem)] max-w-[1120px] items-center justify-center px-5 py-10 lg:px-8">
        <div className="grid w-full max-w-[920px] items-center gap-10 lg:grid-cols-[1fr_1.05fr] lg:gap-16">
          <motion.div variants={staggerContainer} initial="hidden" animate="show" className="hidden lg:block">
            <motion.p variants={fadeUp} className="meta text-accent">
              Доступ
            </motion.p>
            <motion.h1
              variants={fadeUp}
              className="mt-3 font-display text-[clamp(2.6rem,4vw,3.6rem)] leading-[1.02] text-paper"
            >
              Регистрация
            </motion.h1>
            <motion.p variants={fadeUp} className="mt-5 max-w-sm text-[16px] leading-relaxed text-dim">
              Новый аккаунт получает роль инициатора и сразу входит в систему.
            </motion.p>
          </motion.div>

          <motion.form
            onSubmit={onSubmit}
            variants={scaleIn}
            initial="hidden"
            animate="show"
            transition={{ duration: 0.45, ease: easeOutExpo }}
            className="surface shadow-elev relative w-full rounded-xl bg-panel/95 p-7 backdrop-blur-md sm:p-8"
          >
            <p className="meta text-accent">Новый аккаунт</p>
            <h2 className="mt-2 font-display text-[1.85rem] text-paper">Создать</h2>
            <p className="mt-2 text-[14px] text-mute">Имя, email и пароль от 8 символов.</p>

            <div className="mt-6 grid gap-4">
              <Field label="Имя" htmlFor="displayName">
                <Input
                  id="displayName"
                  value={displayName}
                  onChange={(e) => setDisplayName(e.target.value)}
                  autoComplete="name"
                  required
                />
              </Field>
              <Field label="Email" htmlFor="email">
                <Input
                  id="email"
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  autoComplete="email"
                  required
                />
              </Field>
              <Field label="Пароль" htmlFor="password">
                <Input
                  id="password"
                  type="password"
                  value={password}
                  onChange={(e) => setPassword(e.target.value)}
                  autoComplete="new-password"
                  minLength={8}
                  required
                />
              </Field>
            </div>

            {error && <p className="mt-3 text-[13px] text-reject">{error}</p>}

            <Button type="submit" className="mt-6 w-full" disabled={busy} data-cursor-label="Создать">
              {busy ? (
                <>
                  <LoaderCircle className="animate-spin" size={14} />
                  Создание…
                </>
              ) : (
                <>
                  Создать аккаунт
                  <ArrowUpRight size={14} />
                </>
              )}
            </Button>

            <p className="mt-5 text-center text-[13px] text-mute">
              Уже есть аккаунт?{" "}
              <Link to="/login" className="text-accent hover:underline">
                Войти
              </Link>
            </p>
          </motion.form>
        </div>
      </div>
    </div>
  );
}
