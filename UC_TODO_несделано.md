# UC / FR — статус готовности

Источник: пояснительная записка `КП_ИиСИК_Матюшев (1).docx` (UC-1…UC-14, FR-1…FR-24)  
Сверка с кодом: `Project Portfolio Optimization System`  
Дата: 2026-12-13  
Проверка: unit/IT (mvn), **без встроенного браузера**. Фронт подключён к API.

## Итог

**Готово для защиты ядра КП.** Все UC-1…UC-14 и FR из записки закрыты в коде (с осознанными границами v1 ниже).

| Зона | Статус |
|------|--------|
| UC-1…3 auth | Сделано |
| UC-4/5 проекты + links + search/filters | Сделано |
| UC-6/7 scoring | Сделано |
| UC-8/9/11 сценарий → run → approve → report | Сделано |
| UC-10 CSV + XLSX | Сделано (`.xls` / multi-sheet вне v1) |
| UC-12 users + hard-delete | Сделано |
| UC-13 справочники | Сделано (валюты: только BYN) |
| UC-14 audit | Сделано |
| FR-18 notify | Сделано (lifecycle, import, run, stale, model, approve; submit → менеджеры портфеля) |

## Закрытые хвосты (2026-12-13, добивка)

- [x] FR-18: `MODEL_ACTIVATED` + `RUN_STALE` при активации модели; stale+audit на publish снимка; submit → owner + portfolio managers (`portfolio.notify.portfolio-manager-user-ids`)
- [x] UC-14: audit на activate model / import publish / run / approve (run/approve уже были через `PortfolioAudit`)
- [x] UC-5 UI: фильтр подразделение + период; портфели — поиск/`page`/`size`
- [x] UC-9: calc solver учитывает `maxProjects` + links; UI выбора варианта расчёта (история runs)
- [x] Удалены orphan `portfoliosStore.ts` / `useOptimizationSim.ts`
- [x] Роли в UI: единые `roleLabel` / `roleTitle` под INITIATOR / EXPERT_ANALYST / DECISION_MAKER / ADMIN
- [x] OpenAPI scenarios/runs/approvals/reports/audit/reference — рабочие, не stub

## Сознательные границы v1 (не баги)

| Пункт | Комментарий |
|-------|-------------|
| `.xls` / несколько листов | Вне v1; XLSX = первый лист |
| Политика импорта | Пакет целиком: при ошибках строк publish отклоняется |
| Orphan user id после hard-delete | Нет FK из domain/finance на identity — осознанный долг |
| Валюты | Одна валюта BYN, CRUD валют нет |
| Period filter на проектах | По пересечению `plannedStart/Finish` с периодом (на текущей странице GraphQL); подразделение — серверный `departmentCode` |
| Solver + links | При constraints optional ≤ 20; иначе readiness/post-verify |
| Альтернативы | Сравнение через историю runs (один solver-result на запуск) |

## Рекомендация перед защитой

Прогнать локально сервисы + ручной smoke UI (логин ролями seed: initiator / analyst / decision / admin). Автобраузер не требуется по договорённости.
