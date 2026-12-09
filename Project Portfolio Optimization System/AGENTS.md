# Project Portfolio Optimizer

## Запреты для агента

- **Markdown**: не создавать и не править `.md`, кроме уже существующих `AGENTS.md`, `.cursor/rules/*.mdc` и **`.cursor/skills/**/SKILL.md`**. README / заметки / «follow-up» в репо не писать; пояснения — в Obsidian вне репо.
- **Заготовки и временные фиксы запрещены**: никаких stub/scaffold «на потом», полупроводки, хаков и недоделок. Сдача только полноценно рабочим изменением.
- **Комментарии в коде** — полный запрет (см. ниже).
- **Java `var`** — запрещён.
- **Тесты**: не удалять, не комментировать, не `@Disabled` / `skip` ради зелёного CI; не снижать порог покрытия изменённых строк ниже 70% (порог проверяет CI).
- **Сканеры локально запрещены**: не запускать Semgrep / gitleaks / Trivy / тяжёлый coverage gate локально. После кода: `mvn` только по изменённому модулю (unit + IT). Coverage (`--coverage`) и сканеры — только CI на PR.
- **DoD = evidence > diff** (`.cursor/rules/dod-evidence.mdc`): без локальных unit+integration, CLI-проверки на стенде (ответ + логи + DB/Redis) и UI-доказательства (если трогали фронт) задачу не закрывать и PR не открывать. Зелёный CI без этих артефактов = не сдано.
- **Git**: не делать `push` в `main`/`master`; изменения только через PR.
- **`.github/`**: не править workflows / CODEOWNERS / scanner configs без явного запроса и ревью (CODEOWNERS).
- **Сервисы локально, не в Docker.** Java-сервисы (identity, domain, gateway, calc, finance, fts, notify) агент запускает процессом `mvn -pl <module> spring-boot:run` на JDK 25. `stand-build.sh`, `--rebuild-changed` и пересборку образов не вызывать. Postgres, Redis и Kafka можно оставить уже запущенными контейнерами. Проверка задачи: unit + IT затронутого модуля и curl в локальный процесс. Бюджет на такую задачу — около 10 минут, не час на образы.

Фабрика (стенд, тесты, smoke): всё в `factory/`. Скилл `/task`: `.cursor/skills/task/SKILL.md`.

## Observability (ЛР7)

- HTTP: Micrometer Tracing (W3C `traceparent`) → MDC `traceId`/`spanId` автоматически.
- gRPC: `opentelemetry-grpc-1.6` `GrpcTelemetry` на client/server (`GrpcChannels` / `GrpcServerLifecycle`).
- Kafka: `spring.kafka.template.observation-enabled` + `spring.kafka.listener.observation-enabled` (W3C `traceparent`).
- PGLT профиль `observability`: Prometheus `19090`, Grafana `13000` (admin/admin), Loki `13100`, Tempo `13200` / OTLP `14317`–`14318`, Promtail → Loki. Grafana datasources provisioning в `infra/observability/grafana/`.

## Java: запрет `var`

В Java **нельзя** использовать `var`. Всегда явный тип переменной (`PublishedSnapshot snapshot = ...`, не `var snapshot = ...`). То же в тестах. Существующие `var` удаляем при правке файла / массовой зачистке.

## Комментарии в коде — полный запрет

Комментарии в коде **не пишем и не оставляем**. Это касается всего исходного кода (Java, TypeScript, JavaScript и т.д.):

- Javadoc `/** */` над классами, интерфейсами, методами, полями, константами и значениями перечислений;
- комментарии над методами репозиториев с `@Query`;
- блочные `/* */` и строчные `//` внутри методов и вне их.

Код должен объяснять себя сам:

- понятные имена классов, методов, полей и переменных;
- сложные цепочки разбиваем: сначала данные в переменную, потом преобразование;
- вместо «магических» строк — класс констант с говорящими именами.

Пояснения храним вне кода (Obsidian / docs), не в исходниках.

Существующие комментарии при правках файла **удаляем в том же коммите**. В чужом коде за пределами текущей задачи без согласования не трогаем, чтобы не раздувать diff. Массовая зачистка — отдельная задача/коммит.

Почему: комментарии быстро устаревают и начинают противоречить коду. Правильность имён и логики проверяет компилятор и ревью, комментарии — никто.

## Текст

Тире в текстах и отчётах – символ «–», не дефис и не длинное тире.

## GraphQL (gateway, ЛР4)

Внешний GraphQL API: Query (`project`, `projects` с фильтром/сортировкой, `projectRegistryStats`) и бизнес-Mutation жизненного цикла инициативы. Не CRUD и не прямой доступ к БД. Gateway вызывает domain и identity по gRPC (`libs/service-contracts`). События жизненного цикла и публикации финансового снимка идут через Kafka (`portfolio.notifications`, `portfolio.snapshots`). Заглушки каталога только в профиле `test`. Детали: `services/gateway/AGENTS.md`, запись в PostgreSQL: `services/domain/AGENTS.md`.

## Security (ЛР5)

- **Auth Service** = `services/identity` (порт 8080): регистрация, логин/refresh/logout, выпуск JWT, роли, **активные access-сессии в Redis** (TTL = access TTL). Refresh по-прежнему в PostgreSQL.
- **Gateway GraphQL** не хранит пользователей и не проверяет пароль. Перед Query/Mutation: JWT → проверка активной сессии через identity (`GET /api/v1/auth/sessions/active`) → RBAC по роли из JWT.
- Валидный JWT **без** ключа в Redis = `UNAUTHORIZED`. Недостаточно прав на операцию = `FORBIDDEN` (`extensions.code`).

### RBAC (GraphQL root fields)

| Операции | Роли |
|----------|------|
| `project`, `projects`, `projectRegistryStats` | INITIATOR, EXPERT_ANALYST, DECISION_MAKER, ADMIN |
| `registerInitiative`, `submitInitiative` | INITIATOR, ADMIN |
| `startReview`, `completeEvaluation` | EXPERT_ANALYST, ADMIN |
| `approveForPortfolio`, `returnForRevision`, `rejectInitiative` | DECISION_MAKER, ADMIN |
| `archiveInitiative` | ADMIN |

Локально: Redis + identity + gateway (см. `infra/docker-compose.yml`, `REDIS_HOST` / `IDENTITY_URL`).

## Flyway

Правки схемы вноси в уже существующий файл миграции этого сервиса. Новый `V{n}__….sql` для исправления или дополнения не создавай. Это правило репозитория; оно важнее совета в `02_DATABASE_Portfolio_Optimizer.md` §14.2 заводить новую версию.

## Lombok

Сущности — `@Getter`, `@Setter`, `@NoArgsConstructor`. Сервисы и контроллеры — `@RequiredArgsConstructor`. Неизменяемые DTO — `record`. `@Value` не используй.

## Domain package layout

В `services/domain` каждый BC (`project`, `scoring`, `reference`, `portfolio`, …): `entity/` · `repository/` · `service/` (интерфейсы) · `service/impl/` (`*ServiceImpl`) · `support/` · `web/`. Детали — `services/domain/AGENTS.md` и `.cursor/rules/domain-package-layout.mdc`.
