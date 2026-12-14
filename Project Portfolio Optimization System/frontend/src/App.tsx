import { lazy, Suspense, type ReactNode } from "react";
import { BrowserRouter, Navigate, Route, Routes } from "react-router-dom";
import { AuthProvider } from "./auth/AuthContext";
import { RequireAuth } from "./auth/RequireAuth";
import { NotificationsProvider } from "./notifications/NotificationsProvider";
import { AppShell } from "./components/layout/AppShell";
import { CustomCursor } from "./components/cursor/CustomCursor";
import { ThemeProvider } from "./theme/ThemeProvider";
import { useAuth } from "./auth/AuthContext";

const LandingPage = lazy(() =>
  import("./pages/LandingPage").then((m) => ({ default: m.LandingPage })),
);
const LoginPage = lazy(() =>
  import("./pages/LoginPage").then((m) => ({ default: m.LoginPage })),
);
const RegisterPage = lazy(() =>
  import("./pages/RegisterPage").then((m) => ({ default: m.RegisterPage })),
);
const ProjectsPage = lazy(() =>
  import("./pages/ProjectsPage").then((m) => ({ default: m.ProjectsPage })),
);
const FinancePage = lazy(() =>
  import("./pages/FinancePage").then((m) => ({ default: m.FinancePage })),
);
const ScoringPage = lazy(() =>
  import("./pages/ScoringPage").then((m) => ({ default: m.ScoringPage })),
);
const ScenarioPage = lazy(() =>
  import("./pages/ScenarioPage").then((m) => ({ default: m.ScenarioPage })),
);
const PortfoliosPage = lazy(() =>
  import("./pages/PortfoliosPage").then((m) => ({ default: m.PortfoliosPage })),
);
const ReportsPage = lazy(() =>
  import("./pages/ReportsPage").then((m) => ({ default: m.ReportsPage })),
);
const NotificationsPage = lazy(() =>
  import("./pages/NotificationsPage").then((m) => ({ default: m.NotificationsPage })),
);
const AdminPage = lazy(() =>
  import("./pages/AdminPage").then((m) => ({ default: m.AdminPage })),
);
const ProfilePage = lazy(() =>
  import("./pages/ProfilePage").then((m) => ({ default: m.ProfilePage })),
);

function Boot() {
  return (
    <div className="flex min-h-svh items-center justify-center bg-black">
      <p className="text-[14px] font-medium text-mute">Loading…</p>
    </div>
  );
}

function AdminOnly({ children }: { children: ReactNode }) {
  const { user } = useAuth();
  if (user?.role !== "ADMIN") return <Navigate to="/projects" replace />;
  return <>{children}</>;
}

export default function App() {
  return (
    <ThemeProvider>
      <AuthProvider>
        <NotificationsProvider>
          <BrowserRouter>
            <CustomCursor />
            <Suspense fallback={<Boot />}>
              <Routes>
                <Route path="/" element={<LandingPage />} />
                <Route path="/login" element={<LoginPage />} />
                <Route path="/register" element={<RegisterPage />} />
                <Route element={<RequireAuth />}>
                  <Route element={<AppShell />}>
                    <Route path="/projects" element={<ProjectsPage />} />
                    <Route path="/finance" element={<FinancePage />} />
                    <Route path="/scoring" element={<ScoringPage />} />
                    <Route path="/scenario" element={<ScenarioPage />} />
                    <Route path="/portfolios" element={<PortfoliosPage />} />
                    <Route path="/reports" element={<ReportsPage />} />
                    <Route path="/notifications" element={<NotificationsPage />} />
                    <Route
                      path="/admin"
                      element={
                        <AdminOnly>
                          <AdminPage />
                        </AdminOnly>
                      }
                    />
                    <Route path="/references" element={<Navigate to="/admin" replace />} />
                    <Route path="/profile" element={<ProfilePage />} />
                  </Route>
                </Route>
                <Route path="*" element={<Navigate to="/" replace />} />
              </Routes>
            </Suspense>
          </BrowserRouter>
        </NotificationsProvider>
      </AuthProvider>
    </ThemeProvider>
  );
}
