# Design: notifications

## Context

The motivation and scope are described in [`proposal.md`](proposal.md). The requirements are in
[`specs/`](specs). This document covers how to meet them.

Current state of the code that matters for this change:

- Scheduling:
  - [`TaskConfig`](/src/main/java/com/bruno/misgastos/config/TaskConfig.java) builds a `TaskScheduler` with one thread.
  - [`TaskDispatcher`](/src/main/java/com/bruno/misgastos/utils/TaskDispatcher.java) reads `task_config` only at
    startup, so rule changes cannot follow the same approach.
- Gmail:
  - [`GoogleMailServiceImpl`](/src/main/java/com/bruno/misgastos/services/google/GoogleMailServiceImpl.java) does not
    work yet, because its credential is `null`.
  - It encodes the message with standard Base64, while the Gmail API expects the URL-safe variant.
- Google authorization:
  - The authorized clients and the email to principal mapping are kept in memory, so both are lost on restart.
  - The `gmail.send` scope is not requested, and no offline access is requested.
  - The `google_auth_token` table and
    [`EncryptionUtils`](/src/main/java/com/bruno/misgastos/utils/EncryptionUtils.java) exist but are not used.

## Goals / Non-Goals

**Goals:**

- Store each event and its pending deliveries atomically with the operation that emits it.
- Deliver outside the emitting operation, surviving failures and restarts.
- Let a new channel be added as one class plus one enum value.
- Send email without an active user session.

**Non-Goals:**

- The non-goals listed in [`proposal.md`](proposal.md#impact).
- Running more than one instance of the application.
- Backoff or a maximum number of attempts for failed deliveries.
- Sending a digest whose schedule fired while the application was stopped.

## Decisions

### 1. A delivery table used as an outbox

`EventService.emit(type, spendId)` is transactional and joins the caller's transaction. It does only database work:

1. Insert the `event`.
2. Read the rules of its type.
3. Insert one `delivery` row for each channel that has a rule.
4. Log a warning for each channel that has none.

Nothing is delivered inside `emit`, so a delivery failure cannot fail the emitter.

A `delivery` row holds only the event and the channel. It does not hold the rule or the mode:

- The mode is read from the current rule at delivery time.
- A pending row whose rule was removed stays pending, and nothing is sent for it.
- If a rule is added again for the same type and channel, the pending rows are delivered by it.
- A rule added after an event creates no row for it, so the event is not delivered by that rule.

Alternatives considered:

- Spring application events with `@TransactionalEventListener`: pending deliveries are lost on restart.
- A message broker: a new service to operate for a single-user application.

### 2. Data model

New tables in [`sql/v2/create_db.sql`](/sql/v2/create_db.sql):

| Table                 | Columns                                                   | Constraints                  |
|-----------------------|-----------------------------------------------------------|------------------------------|
| `event`               | `id`, `event_type`, `spend_id` (nullable), `created_at`   | FK to `spend`                |
| `delivery_rule`       | `id`, `event_type`, `channel`, `mode`, `cron_expression`  | Unique `event_type, channel` |
| `delivery`            | `id`, `event_id`, `channel`, `created_at`, `delivered_at` | Unique `event_id, channel`   |
| `in_app_notification` | `id`, `event_id`, `created_at`, `read_at` (nullable)      | Unique `event_id`            |

- `event.created_at` is the emission time.
- A delivery is pending while `delivered_at` is `NULL`.
- `event_type`, `channel` and `mode` are `VARCHAR` columns:
  - The application parses them, so an unknown value is reported as an invalid rule with the rest of them.
  - An `ENUM` column would also require an `ALTER TABLE` for each new channel or event type.
- `cron_expression` uses the same Spring six-field format as `task_config`, in the server time zone.

Java additions follow the existing layers: `EventType`, `Channel` and `DeliveryMode` enums, one entity and one
`*SpringDataRepository` per table.

### 3. Channels as beans

```java
public interface DeliveryChannel {
  Channel channel();
  Set<DeliveryMode> supportedModes();
  void deliver(List<Event> events);
}
```

- An immediate delivery passes one event. A digest passes all pending events of one type.
- `InAppChannel` supports `IMMEDIATE` and inserts one `in_app_notification` per event.
- `EmailChannel` supports `IMMEDIATE` and `DIGEST`, and sends one email per call.
- The dispatcher gets all the beans injected and indexes them by `channel()`.

### 4. One dispatcher tick, run sequentially

A single `@Scheduled(fixedDelayString = "${mis-gastos.notifications.poll-interval}")` method does all the work.
The property defaults to `10s`.

Each tick:

1. Reads all the rules.
2. Delivers each pending delivery whose rule is `IMMEDIATE`, one at a time.
3. For each `DIGEST` rule that is due, delivers all pending deliveries of its type and channel together.

Each delivery, or digest, runs in its own transaction: call the channel, then set `delivered_at`. A failure rolls it
back, is logged, and does not stop the others.

- A failed immediate delivery is retried on the next tick.
- A failed digest is retried on its next schedule.
- A digest with no pending deliveries is not sent.

The tick runs on the existing one-thread `TaskScheduler`, so two ticks never overlap and no row locking is needed.
`@EnableScheduling` is added to enable the annotation.

Alternative considered: delivering right after the emitting transaction commits, with the tick only for retries. It
lowers latency, but adds a second delivery path that can race with the tick. The poll interval already meets the
specification.

### 5. Digest schedules are evaluated on each tick

The dispatcher keeps, in memory, the expression and the next run time of each `DIGEST` rule:

- A new rule, or a changed expression, sets the next run to `CronExpression.next(now)`.
- A removed rule is dropped.
- A rule is due when the next run time is not after now. Its next run is then computed again.

Changes therefore apply within one poll interval, with no trigger to cancel or schedule again.

Alternatives considered:

- One `ScheduledFuture` per rule: requires comparing rules and canceling futures to reach the same result.
- Persisting the next run time: only needed to catch up on missed digests, which is not required.

### 6. Rule validation stops the application

A `DeliveryRuleValidator` checks every rule and collects all errors:

- Unknown event type, channel or mode.
- A mode that the channel does not support.
- `DIGEST` without a schedule, or with an expression that cannot be parsed.
- `IMMEDIATE` with a schedule.

It runs in three places:

| Where                              | On invalid rules                                                  |
|------------------------------------|-------------------------------------------------------------------|
| Startup                            | Log all errors and fail the startup                               |
| Tick, before processing any event  | Log all errors, process nothing, close the application            |
| `emit`                             | Log all errors, store the event, close the application afterwards |

In `emit`, the event and a delivery for each channel with a rule are still stored, and the application is closed
after the transaction commits. This keeps the emitter from failing, and the event is delivered once the rule is fixed.

Closing uses `SpringApplication.exit` with a non-zero code, called from a separate thread, so that the scheduler
thread does not wait for its own shutdown.

### 7. Google tokens are stored encrypted in the database

A database implementation of `OAuth2AuthorizedClientService` replaces the in-memory default:

- Spring Security then saves the tokens on login and after each refresh, and loads them for background jobs.
- `google_auth_token` changes:
  - New columns `principal_name` (unique) and `email`.
  - `access_token` and `refresh_token` become `TEXT`, since encrypted tokens can exceed 512 characters.
- Tokens are encrypted with `EncryptionUtils`, with a key from a new `MIS_GASTOS_TOKEN_ENCRYPTION_KEY` variable.
- A saved client without a refresh token keeps the stored one.
- `GoogleAuthService.getPrincipalByEmail` reads this table instead of the in-memory map.

Login changes:

- Add the `https://www.googleapis.com/auth/gmail.send` scope.
- Add `access_type=offline` and `prompt=consent` to the authorization request, so that Google returns a refresh token.

Alternative considered: `JdbcOAuth2AuthorizedClientService`. It needs no code, but stores the tokens in plain text
and does not map an email to a principal.

### 8. Sending email

- `GoogleMailServiceImpl` obtains the access token of `mis-gastos.google.authorized-account` through
  `OAuth2AuthorizedClientManager`, as `GoogleTasksServiceImpl` does, and uses URL-safe Base64.
- The recipient is `mis-gastos.notifications.digest-recipient`, set from `MIS_GASTOS_DIGEST_RECIPIENT`.
  `IMMEDIATE` email deliveries use it too.
- The body is a Thymeleaf HTML template in `resources/templates`:
  - One subject per event type.
  - One line per event, with its date, and the spend description and value if there is a spend.
- `ThymeleafUtils` gets an HTML engine, since the existing one uses `TEXT` mode.

### 9. Notification endpoints

| Endpoint                       | Response                                          |
|--------------------------------|---------------------------------------------------|
| `GET /notifications`           | `200` with all notifications, newest first        |
| `PUT /notifications/{id}/read` | `204`, also if already read. `404` if unknown     |

Each item of the list:

```json
{ "id": 1, "event_type": "EXPENSE_CREATED", "spend_id": 42, "created_at": "2027-01-01T12:00:00Z", "is_read": false }
```

- `spend_id` is an addition to the specification, so that a client can show what the notification is about.
- The controller, service and `NotificationDto` follow the existing conventions, with the mapping in `DtoMapper`.
- An unknown id throws `ResourceNotFoundException`.
- The list has no pagination.

### 10. Documentation

- New [`doc/tasks.md`](/doc/tasks.md) content, as listed in [`proposal.md`](proposal.md#what-changes).
- [`doc/configuration.md`](/doc/configuration.md): the two new environment variables and the poll interval.
- [`doc/google.md`](/doc/google.md): the new scope and the need to log in again.

## Risks / Trade-offs

- An email is sent twice if the application stops between sending it and setting `delivered_at`.\
  → Accepted: the window is very small and the Gmail API offers no idempotency key.
- A delivery that can never succeed is retried every poll interval and fills the log.\
  → Accepted: the log is the only signal of a broken delivery, and fixing the cause delivers the event.
- Delivery shares the only scheduler thread with the task triggers, so a slow Gmail call delays them.\
  → Accepted: the triggers only hand work to the executor, and the HTTP client has a timeout.
- The `systemd` service uses `Restart=on-failure`, so an invalid rule causes a restart loop until it is fixed.\
  → Accepted: the specification requires closing, and each attempt logs the invalid rules.
- A half-edited rule can close the application while events are pending.\
  → Accepted: rules are changed rarely, and one SQL statement per rule avoids intermediate states.
- Changing an email rule from `DIGEST` to `IMMEDIATE` sends one email for each pending event.\
  → Accepted: it follows from the new rule.
- Email fails until the user logs in once after the deployment, or after Google revokes the refresh token.\
  → Accepted: the deliveries stay pending and are sent after the next login.

## Migration Plan

`create_db.sql` drops the database, so it cannot be run on an existing installation. A separate migration script in
`sql/v2` creates the four new tables and alters `google_auth_token`, which holds no data today.

1. Run the migration script.
2. Set `MIS_GASTOS_TOKEN_ENCRYPTION_KEY` and `MIS_GASTOS_DIGEST_RECIPIENT`.
3. Deploy the application.
4. Log in with the authorized Google account, and accept the permission to send email.
5. Insert the delivery rules.

Rollback: deploy the previous version. The new tables and columns can stay, because it does not read them.

## Open Questions

None.
