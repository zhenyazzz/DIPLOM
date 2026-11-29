# domain service

Port **8084**. Schema `domain`.

Единый предметный контур (пакеты, не отдельные процессы):

| Пакет | Ответственность |
|-------|-----------------|
| `reference/` | departments, budget_periods, strategic_goals |
| `project/` | projects, links, goals, attachments → FTS |
| `scoring/` | criteria, models, assessments, scores → calc SAW |
| `portfolio/` | scenarios, runs (async job), approvals (`GET /api/v1/approvals`, `POST /api/v1/scenarios/{id}/approvals`), reports → calc binary, finance, FTS |
| `audit/` | audit_log |
| `shared/` | клиенты, Money/ошибки |

Вызывает: calc, finance и fts по gRPC. После commit перехода статуса публикует `portfolio.notifications`. Сообщение `portfolio.snapshots` сверяет со снимком finance и помечает optimization runs как STALE.  
Канон: `01_ARCHITECTURE_Portfolio_Optimizer.md`.

Scaffold — таблицы и OpenAPI в волнах W2–W5.

Реестр инициатив: `ProjectQueryService` / `ProjectLifecycleService`. Контракты REST в `domain-api`: `ProjectQueryApi`, `ProjectCommandApi`; DTO в `com.portfolio.domain.api.project.dto`. Контроллеры в `domain-impl` только `implements` эти API. Entity (`ProjectEntity`, `DepartmentEntity`, `StrategicGoalEntity`) extends `common-web` `BaseEntity` (`@CreatedDate` / `@LastModifiedDate` / `@Version`); даты вручную не ставить. Только схема `domain`. Инициатор хранится как UUID, в identity сервис не ходит.

## Package layout (обязательно)

Внутри каждого BC-пакета (`project/`, `scoring/`, `reference/`, `portfolio/`, …):

| Подпакет | Содержимое |
|----------|------------|
| `entity/` | JPA entity, embeddable, composite id |
| `repository/` | Spring Data repositories |
| `service/` | **только интерфейсы** прикладных сервисов |
| `service/impl/` | `@Service` реализации `*ServiceImpl` |
| `support/` | статусы, маппинги, fingerprint, BC-исключения (не use-case сервисы) |
| `web/` | REST controllers |

- Корень `{bc}/` не захламлять классами repository/service.
- Зависимости снаружи BC (controller, gRPC, другой сервис) инжектят **интерфейс**, не `*Impl`.
- Порт наружу (например event publisher) — интерфейс в `service/` или `support/`; адаптер — `messaging/` / `integration/`.
- См. также `.cursor/rules/domain-package-layout.mdc`.

## Flyway

Правки схемы вноси в уже существующий файл миграции этого сервиса. Новый `V{n}__….sql` для исправления или дополнения не создавай. Это правило репозитория; оно важнее совета в `02_DATABASE_Portfolio_Optimizer.md` §14.2 заводить новую версию.

## Lombok

Сущности — `@Getter`, `@Setter`, `@NoArgsConstructor`. Сервисы и контроллеры — `@RequiredArgsConstructor`. Неизменяемые DTO — `record`. `@Value` не используй.
