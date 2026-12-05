# notify service

Port **8087**. Schema `notify`.

- Public: `/api/v1/notifications/**` (через gateway)
- WebSocket: `/ws/notifications?access_token=` (nginx → notify напрямую, не через gateway)
- Kafka: `portfolio.notifications` → ingest

Пакеты: `entity/` · `repository/` · `service(+impl)/` · `support/` · `messaging/` · `integration/` · `web/` · `ws/`.

Ingest идемпотентен по id события: IN_APP + delivery SENT; после commit — всегда WS push; EMAIL только для allowlist в `NotificationEmailPolicy` (регистрация инициативы, approve/return/reject, сбой импорта). Каждый канал — своя `delivery_attempts`. Сбой доставки не откатывает бизнес-транзакцию.

## Email

| Mode | Env | Поведение |
|------|-----|-----------|
| `stub` (default) | `NOTIFY_EMAIL_MODE=stub` | только лог, attempt EMAIL = SENT |
| `smtp` | `NOTIFY_EMAIL_MODE=smtp` | HTML через `mail/notification.html` + `spring.mail` |

HTML: `NotificationEmailRenderer` + тексты/акценты в `NotificationEmailCopy`. CTA: `NOTIFY_APP_BASE_URL` (default `http://localhost:5173`).

SMTP (пример Gmail + app password):

```bash
NOTIFY_EMAIL_MODE=smtp
NOTIFY_MAIL_HOST=smtp.gmail.com
NOTIFY_MAIL_PORT=587
NOTIFY_MAIL_USERNAME=you@gmail.com
NOTIFY_MAIL_PASSWORD=app-password
NOTIFY_MAIL_FROM=you@gmail.com
NOTIFY_APP_BASE_URL=http://localhost:5173
# опционально: все письма себе (демо)
NOTIFY_MAIL_OVERRIDE_TO=you@gmail.com
```

Получатель: `NOTIFY_MAIL_OVERRIDE_TO` или email пользователя из identity gRPC (`GetParticipant`). Identity: `notify.identity-grpc` / `IDENTITY_GRPC`.

Канон: `01_ARCHITECTURE_Portfolio_Optimizer.md` §9.

## Flyway

Правки схемы вноси в уже существующий файл миграции этого сервиса. Новый `V{n}__….sql` для исправления или дополнения не создавай. Это правило репозитория; оно важнее совета в `02_DATABASE_Portfolio_Optimizer.md` §14.2 заводить новую версию.

## Lombok

Сущности — `@Getter`, `@Setter`, `@NoArgsConstructor`. Сервисы и контроллеры — `@RequiredArgsConstructor`. Неизменяемые DTO — `record`. `@Value` не используй.
