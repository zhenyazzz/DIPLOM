const TOKEN_KEY = "portfolio.accessToken";

export type UserRole = "INITIATOR" | "EXPERT_ANALYST" | "DECISION_MAKER" | "ADMIN";

export type User = {
  id: string;
  email: string;
  displayName: string;
  role: UserRole;
  blocked: boolean;
};

export type ApiError = {
  status: number;
  code?: string;
  detail?: string;
  title?: string;
};

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function setToken(token: string | null) {
  if (token) localStorage.setItem(TOKEN_KEY, token);
  else localStorage.removeItem(TOKEN_KEY);
}

async function readError(response: Response): Promise<ApiError> {
  try {
    const body = await response.json();
    return {
      status: response.status,
      code: body.code,
      detail: body.detail ?? body.message,
      title: body.title,
    };
  } catch {
    return { status: response.status, detail: response.statusText };
  }
}

type ApiOptions = RequestInit & { skipRefresh?: boolean };

const NO_REFRESH = ["/api/v1/auth/login", "/api/v1/auth/register", "/api/v1/auth/refresh", "/api/v1/auth/logout"];

let refreshInFlight: Promise<string | null> | null = null;

/** Exchange the HttpOnly refresh cookie for a new access token. */
export async function refreshAccessToken(): Promise<string | null> {
  if (!refreshInFlight) {
    refreshInFlight = (async () => {
      try {
        const response = await fetch("/api/v1/auth/refresh", {
          method: "POST",
          credentials: "include",
        });
        if (!response.ok) return null;
        const data = (await response.json()) as { accessToken?: string };
        if (!data.accessToken) return null;
        setToken(data.accessToken);
        return data.accessToken;
      } catch {
        return null;
      } finally {
        refreshInFlight = null;
      }
    })();
  }
  return refreshInFlight;
}

function dropSession() {
  setToken(null);
  window.dispatchEvent(new Event("portfolio-auth-lost"));
}

export async function api<T>(path: string, init: ApiOptions = {}): Promise<T> {
  const { skipRefresh = false, ...rest } = init;
  const headers = new Headers(rest.headers);
  const token = getToken();
  if (token) headers.set("Authorization", `Bearer ${token}`);
  if (rest.body && !(rest.body instanceof FormData) && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  const response = await fetch(path, { ...rest, headers, credentials: "include" });
  if (response.status === 401 && !skipRefresh && !NO_REFRESH.some((prefix) => path.startsWith(prefix))) {
    const renewed = await refreshAccessToken();
    if (renewed) return api<T>(path, { ...init, skipRefresh: true });
    dropSession();
  }
  if (!response.ok) throw await readError(response);
  if (response.status === 204) return undefined as T;
  return response.json() as Promise<T>;
}

export async function graphql<T>(
  query: string,
  variables?: Record<string, unknown>,
  attempt = 0,
): Promise<T> {
  const token = getToken();
  const response = await fetch("/graphql", {
    method: "POST",
    credentials: "include",
    headers: {
      "Content-Type": "application/json",
      ...(token ? { Authorization: `Bearer ${token}` } : {}),
    },
    body: JSON.stringify({ query, variables }),
  });
  if (response.status === 401 && attempt === 0) {
    const renewed = await refreshAccessToken();
    if (renewed) return graphql<T>(query, variables, 1);
    dropSession();
  }
  const body = await response.json();
  if (!response.ok || body.errors?.length) {
    const first = body.errors?.[0];
    const code = first?.extensions?.code ?? first?.extensions?.errorType;
    throw {
      status: response.status || 400,
      code: typeof code === "string" ? code : undefined,
      detail: first?.message ?? "GraphQL error",
    } satisfies ApiError;
  }
  return body.data as T;
}

export type AuditOutcome = "SUCCESS" | "DENIED" | "FAILED";

export type AuditEntry = {
  id: string;
  occurredAt: string;
  actorId: string | null;
  action: string;
  entityType: string;
  entityId: string | null;
  requestId: string | null;
  outcome: AuditOutcome;
  payload: Record<string, unknown>;
};

export type AuditQuery = {
  actor?: string;
  entityType?: string;
  entityId?: string;
  from?: string;
  to?: string;
};

export function listAudit(query: AuditQuery = {}): Promise<AuditEntry[]> {
  const params = new URLSearchParams();
  if (query.actor) params.set("actor", query.actor);
  if (query.entityType) params.set("entityType", query.entityType);
  if (query.entityId) params.set("entityId", query.entityId);
  if (query.from) params.set("from", query.from);
  if (query.to) params.set("to", query.to);
  const search = params.toString();
  return api<AuditEntry[]>(search ? `/api/v1/audit?${search}` : "/api/v1/audit");
}

export function roleLabel(role: UserRole): string {
  switch (role) {
    case "INITIATOR":
      return "Инициатор";
    case "EXPERT_ANALYST":
      return "Эксперт-аналитик";
    case "DECISION_MAKER":
      return "ЛПР";
    case "ADMIN":
      return "Администратор";
  }
}

export function roleTitle(role: UserRole): string {
  switch (role) {
    case "INITIATOR":
      return "Инициатор проектов";
    case "EXPERT_ANALYST":
      return "Эксперт · оценка портфеля";
    case "DECISION_MAKER":
      return "ЛПР · утверждение портфеля";
    case "ADMIN":
      return "Администратор системы";
  }
}

export function initialsOf(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return "?";
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return (parts[0][0] + parts[1][0]).toUpperCase();
}
