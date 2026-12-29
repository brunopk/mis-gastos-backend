# Design

## Context

See [`proposal.md`](proposal.md) for motivation. Current state that shapes the approach:

- No code emits events yet, and this change adds no emitter.
- [`GoogleMailServiceImpl`](/src/main/java/com/bruno/misgastos/services/google/GoogleMailServiceImpl.java)
  cannot send email: its credential is `null`.
- Google tokens do not survive a restart or an expiry:
  - Authorized clients and the email-to-principal map are held in memory.
  - Offline access is not requested, so no refresh token is expected from Google.
  - The `GoogleAuthToken` entity is not used.
- The schema is a script, [`sql/v2/create_db.sql`](/sql/v2/create_db.sql). There is no migration tool.
- Scheduling uses a `TaskScheduler` and a `TaskExecutor`. Cron expressions are read from the database at startup.

## Goals / Non-Goals

**Goals:**
- A new channel is added by writing one class and one enum value.
- Digests are sent without an active user session, also after a restart.

**Non-Goals:**
- Calling `EventService.emit` from recurrent spend tasks: see
  [issue #46](https://github.com/brunopk/mis-gastos-backend/issues/46) and
  [issue #47](https://github.com/brunopk/mis-gastos-backend/issues/47).
- Retrying a failed immediate delivery.
- Reloading digest schedules without a restart.
- Running more than one application instance.
- Replacing or removing `GoogleAuthToken`.

## Decisions

### 1. Data model

| Table            | Columns                                          | Unique                  |
|------------------|--------------------------------------------------|-------------------------|
| `event`          | `type`, `spend_id` (nullable), `created_at`      |                         |
| `delivery_rule`  | `event_type`, `channel`, `mode`, `schedule`      | `event_type`, `channel` |
| `event_delivery` | `event_id`, `channel`, `delivered_at`            | `event_id`, `channel`   |
| `notification`   | `event_id`, `created_at`, `read_at` (nullable)   | `event_id`              |

- `event_delivery` records delivery for every channel. A pending digest event is one with no `EMAIL` row.
  - An `emailed_at` column in `event` was rejected: each new channel would need another column.
- `type`, `channel` and `mode` are `ENUM` columns, so the database rejects unknown values.
- `spend_id` is nullable so that
  [issue #46](https://github.com/brunopk/mis-gastos-backend/issues/46) can emit events without a spend.

### 2. Deliver after the emitter commits

`EventService.emit` saves the event in the caller's transaction and publishes a Spring application event.
A `@TransactionalEventListener` delivers it after the commit, in a new transaction, catching and logging failures.

- A delivery failure cannot roll back the emitter's changes.
- No event is delivered for changes that were rolled back.
- Calling the channels directly from `emit` was rejected: a failure could mark the caller's transaction for rollback.
- A message broker or an outbox poller was rejected as too much for a single instance.

### 3. Channels as Spring beans

Each channel implements a `DeliveryChannel` interface, which declares:
- Its `Channel` enum value.
- The delivery modes it supports.
- How to deliver a list of events.

The dispatcher and the rule validation work only with that interface. In-app supports `IMMEDIATE`.
Email supports `DIGEST`, because the proposal defines no email for a single event.

### 4. Rule validation

One validator reads all rules and logs every invalid one. A rule is invalid in the cases listed in
[the rule validation requirement](specs/delivery-rules/spec.md), and also when its cron expression cannot be parsed.

- At startup, the validator throws, which stops the application context.
- Before an event is delivered or a digest is sent, an invalid rule closes the application:
  - `SpringApplication.exit` is called from a separate thread, with a non-zero exit code.
  - The task executor waits for running tasks to finish.

### 5. Digest scheduling

A digest scheduler registers one cron job per `DIGEST` rule in the existing `TaskScheduler`, run on the
`TaskExecutor`. The schedule uses the same cron format as `task_config`.

Each run:
1. Validates the rules and reads the rule again. It stops if the rule is no longer a `DIGEST` rule.
2. Reads the pending events of the type. It stops if there are none.
3. Renders a plain-text Thymeleaf template and sends it.
4. Inserts the `event_delivery` rows only after the send succeeds.

Modelling digests as `task_config` rows was rejected: those rows require spend columns, such as `category_id`.

### 6. Send with the Gmail API

`GoogleMailServiceImpl` gets an access token from `OAuth2AuthorizedClientManager`, as
[`GoogleTasksServiceImpl`](/src/main/java/com/bruno/misgastos/services/google/GoogleTasksServiceImpl.java) does,
and calls `users.messages.send` for `me`.

- The `gmail.send` scope is added to the Google client registration.
- The recipient is `mis-gastos.notifications.digest-recipient`, set from an environment variable.
- SMTP with an app password was not chosen.

### 7. Keep Google authorization across restarts

- Login requests add `access_type=offline` and `prompt=consent`, so that Google returns a refresh token.
- A `JdbcOAuth2AuthorizedClientService` bean stores authorized clients in Spring's `oauth2_authorized_client` table.
  - Reusing `GoogleAuthToken` was rejected: it needs a custom service for what Spring already provides.
- `user-name-attribute` changes from `sub` to `email`, so the principal name is the authorized account.
  - The in-memory map and `getPrincipalByEmail` are no longer needed.
  - Persisting the map in another table was rejected as an extra moving part.

### 8. API

- `GET /notifications`: all notifications, newest first.
- `PUT /notifications/{id}/read`: idempotent, and responds 404 for an unknown id.

## Risks / Trade-offs

- [The application stops between the commit and the delivery, so an in-app notification is never created]\
  → Accepted: the event is stored, and digests still include it.
- [The application stops between sending a digest and saving its rows, so the digest is sent twice]\
  → Accepted: a repeated email is better than a lost one.
- [Refresh tokens are stored in plain text in the database]\
  → Accepted: database access is restricted. Encryption can be added to the JDBC service later.
- [Google revokes the refresh token, and digests fail]\
  → Events stay pending and the failure is logged. Logging in again fixes it.
- [An invalid rule stops the whole application, and a service that restarts it keeps failing]\
  → The log names every invalid rule, so that it can be fixed in the database.
- [A new or changed digest schedule has no effect until a restart]\
  → [`doc/tasks.md`](/doc/tasks.md) states that a restart is needed.

## Migration Plan

1. Run only the new `CREATE TABLE` statements on the existing database.
   [`sql/v2/create_db.sql`](/sql/v2/create_db.sql) drops the database, so it must not be run again.
2. Enable the Gmail API and set the digest recipient variable.
3. Deploy, then log in with the authorized Google account to grant the new permission.
4. Insert the delivery rules and restart.

Rollback: deploy the previous version. The new tables can stay.
