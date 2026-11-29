# Что сделать дальше

Ветка: `dev`. Идём по пунктам сверху вниз.

## Код (предметное ядро)

- [x] **1. Scoring (domain)** — критерии, модели, оценки → `CalcClient` SAW → сохранить баллы
- [x] **2. Finance** — импорт CSV через FTS → parse → cash flows → NPV → publish snapshot (+ Kafka уже есть)
- [ ] **3. Portfolio runs (domain)** — сценарий → run → `CalcClient` optimize → run_items / STALE
- [x] **4. Notify** — REST list/read, WebSocket push, email (`stub` или SMTP через `NOTIFY_EMAIL_MODE`)
- [x] **5. Frontend** — убрать mock: login / projects / scenario через gateway (GraphQL/REST)

## Документы / сдача (до 14.12.2026)

- [ ] **6. ПЗ** — разделы по бланку (анализ, проектирование, реализация, тестирование)
- [ ] **7. Плакаты / схемы** — архитектура, БД, сценарии (GFX из задания)
- [ ] **8. Тесты / QA** — минимум под § качества в бланке

## Уже сделано (не трогаем без нужды)

- identity + Redis-сессии + RBAC
- gateway GraphQL lifecycle
- domain: реестр инициатив + статусы
- fts, calc (SAW / 0-1), Kafka/gRPC контракты
