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

export async function api<T>(path: string, init: RequestInit = {}): Promise<T> {
  const headers = new Headers(init.headers);
  const token = getToken();
  if (token) headers.set("Authorization", `Bearer ${token}`);
  if (init.body && !(init.body instanceof FormData) && !headers.has("Content-Type")) {
    headers.set("Content-Type", "application/json");
  }
  const response = await fetch(path, { ...init, headers, credentials: "include" });
  if (!response.ok) throw await readError(response);
  if (response.status === 204) return undefined as T;
  return response.json() as Promise<T>;
}

export async function graphql<T>(
  query: string,
  variables?: Record<string, unknown>,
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

export function roleLabel(role: UserRole): string {
  switch (role) {
    case "INITIATOR":
      return "Инициатор";
    case "EXPERT_ANALYST":
      return "Эксперт";
    case "DECISION_MAKER":
      return "ЛПР";
    case "ADMIN":
      return "Админ";
  }
}

export function initialsOf(name: string): string {
  const parts = name.trim().split(/\s+/).filter(Boolean);
  if (parts.length === 0) return "?";
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return (parts[0][0] + parts[1][0]).toUpperCase();
}
