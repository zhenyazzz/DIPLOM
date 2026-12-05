import {
  createContext,
  useCallback,
  useContext,
  useEffect,
  useMemo,
  useState,
  type ReactNode,
} from "react";
import { flushSync } from "react-dom";
import { api, getToken, refreshAccessToken, setToken, type User } from "../lib/api";

type AuthState = {
  user: User | null;
  loading: boolean;
  login: (email: string, password: string) => Promise<void>;
  register: (email: string, displayName: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
  refreshMe: () => Promise<void>;
};

const AuthContext = createContext<AuthState | null>(null);

export function AuthProvider({ children }: { children: ReactNode }) {
  const [user, setUser] = useState<User | null>(null);
  const [loading, setLoading] = useState(true);

  const refreshMe = useCallback(async () => {
    if (!getToken()) {
      setUser(null);
      return;
    }
    const me = await api<User>("/api/v1/users/me");
    setUser(me);
  }, []);

  useEffect(() => {
    const onLost = () => setUser(null);
    window.addEventListener("portfolio-auth-lost", onLost);
    return () => window.removeEventListener("portfolio-auth-lost", onLost);
  }, []);

  useEffect(() => {
    let cancelled = false;
    (async () => {
      try {
        if (!getToken()) await refreshAccessToken();
        if (getToken()) await refreshMe();
      } catch {
        const renewed = await refreshAccessToken();
        if (cancelled) return;
        if (renewed) {
          try {
            await refreshMe();
            return;
          } catch {
            /* session is unusable */
          }
        }
        setToken(null);
        setUser(null);
      } finally {
        if (!cancelled) setLoading(false);
      }
    })();
    return () => {
      cancelled = true;
    };
  }, [refreshMe]);

  const login = useCallback(async (email: string, password: string) => {
    const tokens = await api<{ accessToken: string }>("/api/v1/auth/login", {
      method: "POST",
      body: JSON.stringify({ email, password }),
    });
    setToken(tokens.accessToken);
    await refreshMe();
  }, [refreshMe]);

  const register = useCallback(async (email: string, displayName: string, password: string) => {
    await api<User>("/api/v1/auth/register", {
      method: "POST",
      body: JSON.stringify({ email, displayName, password }),
    });
    await login(email, password);
  }, [login]);

  const logout = useCallback(async () => {
    try {
      await api<void>("/api/v1/auth/logout", { method: "POST" });
    } catch {
      /* ignore */
    }
    setToken(null);
    flushSync(() => setUser(null));
  }, []);

  const value = useMemo(
    () => ({ user, loading, login, register, logout, refreshMe }),
    [user, loading, login, register, logout, refreshMe],
  );

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth outside AuthProvider");
  return ctx;
}
