import { Suspense, useEffect, useState } from "react";
import { Link, NavLink, Outlet, useLocation, useNavigate } from "react-router-dom";
import { LayoutGroup, motion } from "motion/react";
import { Bell } from "lucide-react";
import { useAuth } from "../../auth/AuthContext";
import { useNotifications } from "../../notifications/NotificationsProvider";
import { ThemeToggle } from "../ui/ThemeToggle";
import { initialsOf, roleLabel } from "../../lib/api";
import { useAvatar } from "../../lib/avatar";
import { cn } from "../../lib/cn";
import { easeOutExpo, pageTransition, springSoft } from "../../lib/motion";

export function AppShell() {
  const location = useLocation();
  const navigate = useNavigate();
  const { user, logout } = useAuth();
  const avatar = useAvatar(user?.id);
  const { unread } = useNotifications();
  const [scrolled, setScrolled] = useState(false);

  useEffect(() => {
    const onScroll = () => setScrolled(window.scrollY > 8);
    onScroll();
    window.addEventListener("scroll", onScroll, { passive: true });
    return () => window.removeEventListener("scroll", onScroll);
  }, []);

  const links = [
    { to: "/projects", label: "Проекты" },
    { to: "/finance", label: "Финансы" },
    { to: "/scoring", label: "Оценки" },
    { to: "/scenario", label: "Оптимизация" },
    { to: "/portfolios", label: "Портфели" },
    { to: "/reports", label: "Отчёты" },
    { to: "/notifications", label: "Уведомления" },
    ...(user?.role === "ADMIN" ? [{ to: "/admin", label: "Админ" }] : []),
  ];

  return (
    <div className="min-h-svh bg-black text-dim mesh-bg">
      <motion.header
        initial={{ opacity: 0, y: -10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.45, ease: easeOutExpo }}
        className={cn(
          "sticky top-0 z-30 border-b border-hairline backdrop-blur-xl transition-[background-color,box-shadow]",
          scrolled ? "bg-black/90 shadow-elev" : "bg-black/70",
        )}
      >
        <div className="mx-auto flex h-16 max-w-[1440px] items-center justify-between gap-6 px-5 lg:px-8">
          <NavLink to="/projects" className="group flex min-w-0 items-center gap-3">
            <span className="grid size-8 place-items-center rounded-lg bg-accent text-[13px] font-bold text-accent-ink transition-transform group-hover:scale-105">
              P
            </span>
            <p className="font-display truncate text-[17px] tracking-[-0.04em] text-paper">
              PORTFEL
            </p>
          </NavLink>

          <LayoutGroup id="app-nav">
            <nav className="flex items-center gap-1 overflow-x-auto" aria-label="Разделы">
              {links.map((link) => (
                <NavLink
                  key={link.to}
                  to={link.to}
                  className={({ isActive }) =>
                    cn(
                      "relative shrink-0 rounded-xl px-3.5 py-2 text-[13px] font-semibold tracking-[-0.01em]",
                      isActive ? "text-paper" : "text-mute hover:text-paper",
                    )
                  }
                >
                  {({ isActive }) => (
                    <>
                      {isActive && (
                        <motion.span
                          layoutId="nav-active-pill"
                          className="pointer-events-none absolute inset-0 rounded-xl bg-panel-2"
                          transition={springSoft}
                        />
                      )}
                      <span className="relative z-10">{link.label}</span>
                    </>
                  )}
                </NavLink>
              ))}
            </nav>
          </LayoutGroup>

          <div className="flex items-center gap-3">
            <Link
              to="/notifications"
              aria-label={unread > 0 ? `Уведомления, непрочитанных ${unread}` : "Уведомления"}
              className="relative grid size-9 place-items-center rounded-xl text-mute transition-colors hover:bg-panel-2 hover:text-paper"
            >
              <Bell size={16} />
              {unread > 0 && (
                <span className="absolute -right-0.5 -top-0.5 grid h-4 min-w-4 place-items-center rounded-full bg-accent px-1 text-[10px] font-bold leading-none text-accent-ink pulse-soft">
                  {unread > 99 ? "99+" : unread}
                </span>
              )}
            </Link>
            <ThemeToggle />
            <Link
              to="/profile"
              data-cursor-label="Профиль"
              className={cn(
                "group flex items-center gap-2.5 rounded-xl px-1.5 py-1 transition-colors",
                location.pathname === "/profile" ? "bg-panel-2" : "hover:bg-panel-2/70",
              )}
            >
              <span className="grid size-8 place-items-center overflow-hidden rounded-xl border border-hairline bg-ink font-mono text-[10px] text-accent">
                {avatar ? (
                  <img src={avatar} alt="" className="size-full object-cover" />
                ) : (
                  initialsOf(user?.displayName ?? "?")
                )}
              </span>
              <div className="hidden text-right sm:block">
                <p className="text-[13px] font-semibold text-paper group-hover:text-accent">
                  {user?.displayName}
                </p>
                <p className="text-[11px] text-mute">{user ? roleLabel(user.role) : ""}</p>
              </div>
            </Link>
            <button
              type="button"
              className="hidden text-[12px] font-medium text-mute hover:text-paper md:inline"
              onClick={async () => {
                await logout();
                navigate("/");
              }}
            >
              Выйти
            </button>
          </div>
        </div>
      </motion.header>

      <main className="relative mx-auto max-w-[1440px] px-5 py-7 lg:px-8 lg:py-9">
        <Suspense
          fallback={
            <div className="flex min-h-[40vh] items-center justify-center">
              <p className="text-[14px] font-medium text-mute">Загрузка…</p>
            </div>
          }
        >
          <motion.div
            key={location.pathname}
            initial={pageTransition.initial}
            animate={pageTransition.animate}
            transition={pageTransition.transition}
          >
            <Outlet />
          </motion.div>
        </Suspense>
      </main>

    </div>
  );
}
