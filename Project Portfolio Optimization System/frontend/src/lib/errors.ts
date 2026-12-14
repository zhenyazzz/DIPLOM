import type { ApiError } from "./api";

const CODE_LABELS: Record<string, string> = {
  INTERNAL_ERROR: "Не удалось выполнить операцию. Попробуйте ещё раз",
  UNAUTHORIZED: "Нужно войти в систему",
  FORBIDDEN: "Недостаточно прав для этого действия",
  NOT_FOUND: "Запись не найдена",
  BAD_REQUEST: "Проверьте введённые данные",
  CONFLICT: "Конфликт данных. Проверьте ввод",
  DUPLICATE_CODE: "Запись с таким кодом уже есть",
  REFERENCE_IN_USE: "Нельзя удалить: на запись есть ссылки",
  PARENT_CYCLE: "Недопустимый цикл в иерархии подразделений",
  INVALID_PERIOD: "Некорректный период планирования",
  INVALID_STATUS: "Недопустимый статус",
  INVALID_REFERENCE: "Некорректная ссылка на справочник",
  CODE_REQUIRED: "Укажите код проекта",
  TITLE_REQUIRED: "Укажите название проекта",
  OWNER_REQUIRED: "Не указан владелец инициативы",
  INVALID_BUDGET: "Бюджет должен быть числом не меньше нуля",
  UNKNOWN_DEPARTMENT: "Подразделение не найдено",
  UNKNOWN_STRATEGIC_GOAL: "Стратегическая цель не найдена",
  GOALS_REQUIRED: "Выберите хотя бы одну стратегическую цель",
  DUPLICATE_GOAL: "Стратегические цели не должны повторяться",
  INVALID_CONTRIBUTION_LEVEL: "Уровень вклада должен быть от 1 до 5",
  ILLEGAL_STATUS_TRANSITION: "Это действие недоступно для текущего статуса",
  INVALID_DATES: "Дата окончания раньше даты начала",
  INVALID_RISK_CATEGORY: "Категория риска: LOW, MEDIUM, HIGH или CRITICAL",
  INVALID_CURRENCY: "В этой версии валюта только BYN",
  SELF_LINK: "Проект нельзя связать с самим собой",
  DEPENDENCY_CYCLE: "Такая зависимость создаёт цикл",
  DUPLICATE_LINK: "Такая связь уже есть",
  UNKNOWN_LINK_TYPE: "Тип связи: DEPENDENCY или MUTUAL_EXCLUSION",
  UNKNOWN_PROJECT_CODE: "Неизвестный код проекта",
  INVALID_PROJECT_CODE: "Неверный код проекта",
  VALIDATION_ERROR: "Проверьте введённые данные",
  INVALID_CREDENTIALS: "Неверный email или пароль",
  USER_BLOCKED: "Учётная запись заблокирована",
  RATE_LIMITED: "Слишком много попыток. Подождите немного",
  UPSTREAM_UNAVAILABLE: "Сервис временно недоступен. Попробуйте позже",
  UPSTREAM_TIMEOUT: "Сервис не ответил вовремя. Попробуйте ещё раз",
  WEIGHTS_NOT_NORMALIZED: "Сумма весов должна быть равна 1",
  MODEL_HAS_NO_WEIGHTS: "Добавьте хотя бы один критерий в модель",
  DUPLICATE_CRITERION: "Критерий указан в модели больше одного раза",
  CRITERION_INACTIVE: "Критерий неактивен",
  ILLEGAL_MODEL_STATUS: "Активировать можно только черновик модели",
  INVALID_WEIGHT: "Вес должен быть неотрицательным числом",
  INVALID_DIRECTION: "Направление должно быть MAX или MIN",
  INVALID_VALUE_TYPE: "Недопустимый тип значения критерия",
  NAME_REQUIRED: "Укажите название",
  NOT_READY: "Сценарий ещё не готов к оптимизации",
  STALE_RUN: "Результат устарел. Запустите расчёт заново",
  CONTRADICTORY_FLAGS: "Проект не может быть одновременно обязательным и запрещённым",
  SCENARIO_LOCKED: "Утверждённый сценарий нельзя менять",
  REPORT_NOT_AVAILABLE: "Отчёт строится только по завершённому расчёту",
  RUN_NOT_ACCEPTABLE: "Утверждать можно только успешный расчёт",
  MODEL_NOT_ACTIVE: "Нужна активная модель оценки",
  PERIOD_NOT_OPEN: "Бюджетный период должен быть открыт",
};

const MESSAGE_LABELS: Record<string, string> = {
  "Project code already exists": CODE_LABELS.DUPLICATE_CODE,
  "Project not found": CODE_LABELS.NOT_FOUND,
  "Department not found": CODE_LABELS.UNKNOWN_DEPARTMENT,
  "Strategic goal not found": CODE_LABELS.UNKNOWN_STRATEGIC_GOAL,
  "Unexpected server error": CODE_LABELS.INTERNAL_ERROR,
  "Unexpected error": CODE_LABELS.INTERNAL_ERROR,
  "Domain call failed": CODE_LABELS.INTERNAL_ERROR,
  "Criterion code already exists": "Критерий с таким кодом уже есть",
  "Criterion weights must sum to 1": CODE_LABELS.WEIGHTS_NOT_NORMALIZED,
  "Only a draft model can be activated": CODE_LABELS.ILLEGAL_MODEL_STATUS,
  "Scoring model has no weights": CODE_LABELS.MODEL_HAS_NO_WEIGHTS,
  "Criterion is not active": CODE_LABELS.CRITERION_INACTIVE,
  "Criterion is listed more than once": CODE_LABELS.DUPLICATE_CRITERION,
  "GraphQL error": CODE_LABELS.INTERNAL_ERROR,
  "Email already registered": "Пользователь с таким email уже есть",
  "User not found": "Пользователь не найден",
  "Cannot demote or block the last active Admin":
    "Нельзя понизить, заблокировать или удалить последнего активного администратора",
  "Access denied": CODE_LABELS.FORBIDDEN,
  "Validation failed": CODE_LABELS.BAD_REQUEST,
  "Invalid email or password": CODE_LABELS.INVALID_CREDENTIALS,
  "Current password is required": "Укажите текущий пароль",
  "Current password is incorrect": "Текущий пароль неверный",
  "Nothing to update": "Нечего сохранять",
  "Missing refresh token": "Сессия истекла. Войдите снова",
  "Invalid refresh token": "Сессия истекла. Войдите снова",
  "Authentication required": CODE_LABELS.UNAUTHORIZED,
  "Role INITIATOR is not seeded": "Роль инициатора не настроена в системе",
  "Unknown role: INITIATOR": "Неизвестная роль",
  "Unknown role: EXPERT_ANALYST": "Неизвестная роль",
  "Unknown role: DECISION_MAKER": "Неизвестная роль",
  "Unknown role: ADMIN": "Неизвестная роль",
};

const UUID_RE =
  /[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}/i;

function extractCode(detail?: string, code?: string): string | undefined {
  if (code && CODE_LABELS[code]) return code;
  if (!detail) return code;
  const prefixed = detail.match(/^([A-Z][A-Z0-9_]+)\s*:/);
  if (prefixed?.[1]) return prefixed[1];
  const bare = detail.match(/^([A-Z][A-Z0-9_]+)\b/);
  if (bare?.[1] && CODE_LABELS[bare[1]]) return bare[1];
  return code;
}

function stripCodePrefix(detail: string): string {
  return detail.replace(/^[A-Z][A-Z0-9_]+\s*:\s*/, "").trim();
}

function looksTechnical(text: string): boolean {
  if (/^INTERNAL_ERROR\b/i.test(text)) return true;
  if (UUID_RE.test(text) && text.length < 80) return true;
  if (/Exception|at [a-z0-9_.]+\(|Stacktrace|SQL|NullPointer/i.test(text)) return true;
  if (/^[A-Z][A-Z0-9_]+$/.test(text)) return true;
  return false;
}


export function humanError(err: unknown, fallback: string): string {
  const api = err as ApiError | undefined;
  const detail = api?.detail?.trim();
  const code = extractCode(detail, api?.code);

  if (detail) {
    const stripped = stripCodePrefix(detail);
    if (MESSAGE_LABELS[detail]) return MESSAGE_LABELS[detail];
    if (MESSAGE_LABELS[stripped]) return MESSAGE_LABELS[stripped];
    if (/^Unknown role:/i.test(stripped)) return "Неизвестная роль";
  }

  if (code && CODE_LABELS[code] && code !== "CONFLICT") return CODE_LABELS[code];
  if (code === "CONFLICT" && detail) {
    const stripped = stripCodePrefix(detail);
    if (MESSAGE_LABELS[stripped]) return MESSAGE_LABELS[stripped];
    if (MESSAGE_LABELS[detail]) return MESSAGE_LABELS[detail];
    return CODE_LABELS.CONFLICT;
  }
  if (code && CODE_LABELS[code]) return CODE_LABELS[code];

  if (detail) {
    const stripped = stripCodePrefix(detail);
    if (!looksTechnical(stripped) && stripped.length > 0) return stripped;
  }

  if (api?.status === 401) return CODE_LABELS.UNAUTHORIZED;
  if (api?.status === 403) return CODE_LABELS.FORBIDDEN;
  if (api?.status === 404) return CODE_LABELS.NOT_FOUND;
  if (api?.status === 409) return CODE_LABELS.CONFLICT;
  if (api?.status === 429) return CODE_LABELS.RATE_LIMITED;
  if (api?.status && api.status >= 500) return CODE_LABELS.INTERNAL_ERROR;

  return fallback;
}
