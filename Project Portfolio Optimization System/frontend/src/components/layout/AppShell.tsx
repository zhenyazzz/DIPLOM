import { Suspense } from "react";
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

  const links = [
    { to: "/projects", label: "Проекты" },
    { to: "/finance", label: "Финансы" },
    { to: "/scoring", label: "Оценки" },
    { to: "/scenario", label: "Оптимизация" },
    { to: "/portfolios", label: "Портфели" },
    { to: "/notifications", label: "Уведомления" },
    ...(user?.role === "ADMIN" ? [{ to: "/admin", label: "Админ" }] : []),
  ];

  return (
    <div className="min-h-svh bg-black text-dim">
      <motion.header
        initial={{ opacity: 0, y: -10 }}
        animate={{ opacity: 1, y: 0 }}
        transition={{ duration: 0.45, ease: easeOutExpo }}
        className="sticky top-0 z-30 border-b border-hairline bg-black/90 backdrop-blur-md"
      >
        <div className="mx-auto flex h-14 max-w-[1440px] items-center justify-between gap-6 px-5 lg:px-8">
          <NavLink to="/projects" className="group flex min-w-0 items-center gap-2.5">
            <motion.span
              aria-hidden
              className="inline-block size-2 rotate-45 rounded-[1px] bg-accent"
              whileHover={{ rotate: 135, scale: 1.15 }}
              transition={springSoft}
            />
            <p className="truncate text-[15px] font-medium tracking-[-0.02em] text-paper transition-colors group-hover:text-accent">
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
                      "relative shrink-0 rounded-md px-3.5 py-1.5 text-[14px] font-medium tracking-[-0.01em]",
                      isActive ? "text-paper" : "text-mute hover:text-paper",
                    )
                  }
                >
                  {({ isActive }) => (
                    <>
                      {isActive && (
                        <motion.span
                          layoutId="nav-active-pill"
                          className="pointer-events-none absolute inset-0 rounded-md bg-panel-2"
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

          <motion.div
            className="flex items-center gap-3"
            initial={{ opacity: 0, x: 8 }}
            animate={{ opacity: 1, x: 0 }}
            transition={{ delay: 0.12, duration: 0.4, ease: easeOutExpo }}
          >
            <Link
              to="/notifications"
              aria-label={unread > 0 ? `Уведомления, непрочитанных ${unread}` : "Уведомления"}
              className="relative grid size-8 place-items-center rounded-md text-mute hover:bg-panel-2/70 hover:text-paper"
            >
              <Bell size={16} />
              {unread > 0 && (
                <span className="absolute -right-1 -top-1 grid h-4 min-w-4 place-items-center rounded-full bg-accent px-1 text-[10px] font-medium leading-none text-accent-ink">
                  {unread > 99 ? "99+" : unread}
                </span>
              )}
            </Link>
            <ThemeToggle />
            <Link
              to="/profile"
              data-cursor-label="Профиль"
              className={cn(
                "group flex items-center gap-2.5 rounded-md px-1.5 py-1 transition-colors",
                location.pathname === "/profile" ? "bg-panel-2" : "hover:bg-panel-2/70",
              )}
            >
              <span className="grid size-7 place-items-center overflow-hidden rounded-md border border-hairline bg-ink font-mono text-[10px] tracking-tight text-accent">
                {avatar ? (
                  <img src={avatar} alt="" className="size-full object-cover" />
                ) : (
                  initialsOf(user?.displayName ?? "?")
                )}
              </span>
              <div className="hidden text-right sm:block">
                <p className="text-[13px] font-medium text-paper transition-colors group-hover:text-accent">
                  {user?.displayName}
                </p>
                <p className="text-[11px] text-mute">{user ? roleLabel(user.role) : ""}</p>
              </div>
            </Link>
            <button
              type="button"
              className="hidden text-[12px] text-mute hover:text-paper md:inline"
              onClick={async () => {
                await logout();
                navigate("/");
              }}
            >
              Выйти
            </button>
          </motion.div>
        </div>
      </motion.header>

      <main className="mx-auto max-w-[1440px] px-5 py-6 lg:px-8 lg:py-8">
        <Suspense
          fallback={
            <div className="flex min-h-[40vh] items-center justify-center">
              <p className="text-[14px] font-medium text-mute">Загрузка…</p>
            </div>
          }
        >
          <motion.div
            key={location.pathname}
            initial={{ opacity: 0, y: 8 }}
            animate={{ opacity: 1, y: 0 }}
            transition={pageTransition.transition}
          >
            <Outlet />
          </motion.div>
        </Suspense>
      </main>
    </div>
  );
}
