export const PROJECT_STATUS_LABEL: Record<string, string> = {
  DRAFT: "Черновик",
  SUBMITTED: "Подана",
  UNDER_REVIEW: "На экспертизе",
  EVALUATED: "Оценена",
  APPROVED_FOR_PORTFOLIO: "В портфеле",
  REJECTED: "Отклонена",
  RETURNED_FOR_REVISION: "На доработке",
  ARCHIVED: "Архив",
};

export const IMPORT_STATUS_LABEL: Record<string, string> = {
  READY_FOR_REVIEW: "Готов к сохранению",
  COMPLETED_WITH_ERRORS: "Есть ошибки",
  FAILED: "Не удалось загрузить",
  PUBLISHED: "Сохранён",
  UPLOADED: "Загружен",
  PARSING: "Обработка",
  VALIDATING: "Проверка данных",
  REJECTED: "Отклонён",
};

export function money(value: string | number | null | undefined): string {
  if (value == null || value === "") return "—";
  const n = typeof value === "number" ? value : Number(value);
  if (Number.isNaN(n)) return String(value);
  return new Intl.NumberFormat("be-BY", {
    style: "currency",
    currency: "BYN",
    maximumFractionDigits: 0,
  }).format(n);
}

export function formatDiscountRate(rate: number): string {
  return `${(rate * 100).toLocaleString("be-BY", { maximumFractionDigits: 2 })}%`;
}
