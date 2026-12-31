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
- A new channel is added with:
  - One class that implements `DeliveryChannel`.
  - One new value in the `Channel` Java enum.
  - The same value in the `channel` `ENUM` columns of the database.
- Digests are sent without an active user session, also after a restart.
- Changes to delivery rules, including digest schedules, apply without a restart.
- A pending delivery is not lost when the application stops.

**Non-Goals:**
- Calling `EventService.emit` from recurrent spend tasks: see
  [issue #46](https://github.com/brunopk/mis-gastos-backend/issues/46) and
  [issue #47](https://github.com/brunopk/mis-gastos-backend/issues/47).
- Running more than one application instance.
- Replacing or removing `GoogleAuthToken`.

## Decisions

### 1. Data model

| Table            | Columns                                          | Unique                  |
|------------------|--------------------------------------------------|-------------------------|
| `event`          | `type`, `spend_id` (nullable), `created_at`      |                         |
| `delivery_rule`  | `event_type`, `channel`, `mode`, `schedule`      | `event_type`, `channel` |
| `event_delivery` | `event_id`, `channel`, `delivered_at` (nullable) | `event_id`, `channel`   |
| `notification`   | `event_id`, `created_at`, `read_at` (nullable)   | `event_id`              |

- `schedule` is used only by `DIGEST` rules. An `IMMEDIATE` rule with a schedule is invalid.
- `event_delivery` is the outbox, a table of pending work saved in the same transaction as the event and
  processed later. It has one row for each channel on which an event has to be delivered.
  - A row with an empty `delivered_at` is pending.
  - An `emailed_at` column in `event` was rejected: each new channel would need another column.
- Example: event 7 has type `EXPENSE_CREATED`, with an `IMMEDIATE` in-app rule and a `DIGEST` email rule.
  Emitting it creates two rows:

  | `event_id` | `channel` | `delivered_at`                                    |
  |------------|-----------|---------------------------------------------------|
  | 7          | `IN_APP`  | Empty until the next poll creates a notification. |
  | 7          | `EMAIL`   | Empty until the next digest is sent.              |

- These are `ENUM` columns, so the database rejects unknown values:

  | Columns                                  | Allowed values                                  |
  |------------------------------------------|-------------------------------------------------|
  | `event.type`, `delivery_rule.event_type` | `EXPENSE_WAITING_TO_BE_PAID`, `EXPENSE_CREATED` |
  | `channel`                                | `IN_APP`, `EMAIL`                               |
  | `mode`                                   | `IMMEDIATE`, `DIGEST`                           |

- `spend_id` is nullable so that
  [issue #46](https://github.com/brunopk/mis-gastos-backend/issues/46) can emit events without a spend.

### 2. Deliver with an outbox poller

`EventService.emit` runs in the caller's transaction. It saves the event and one pending `event_delivery` row
for each channel that has a rule for the event type. For a channel without a rule, it logs a warning.

Rows are created only at that moment, for both modes. A rule added later applies only to later events.
- Example: event 7 is emitted with no in-app rule, so it gets no `IN_APP` row.
  Adding that rule afterwards does not create a notification for event 7.

The immediate event dispatcher (`ImmediateEventDispatcher`) is the component that delivers pending `IMMEDIATE` events.
It runs in the existing `TaskScheduler`, with a fixed delay between runs. Each run:
1. Reads and validates the delivery rules.
2. Delivers each pending `event_delivery` row (one with an empty `delivered_at`) whose rule is `IMMEDIATE`,
   and then sets `delivered_at`.
   - The database changes for one row are saved all together, or not at all. For an in-app row:

     ```java
     for (EventDelivery row : pendingRows) {                   // Events 1, 2, 3
       try {
         transactionTemplate.executeWithoutResult(status -> {  // BEGIN
           notificationRepository.save(new Notification(row.getEvent()));
           row.setDeliveredAt(OffsetDateTime.now());
           eventDeliveryRepository.save(row);
         });                                                   // COMMIT: both saved
       } catch (Exception ex) {                                // ROLLBACK: neither saved
         LOGGER.error("Delivery failed for row {}", row.getId(), ex);
       }                                                       // Continue with the next row
     }
     ```

   - A failed row stays pending, so the next run tries it again.

The poll interval is the delay between runs, set by `mis-gastos.inmediate-event-dispatcher.poll-interval`, 
10 seconds by default.

- A delivery failure cannot roll back the emitter's changes.
- No event is delivered for changes that were rolled back.
- Delivering after the commit with a `@TransactionalEventListener` was rejected: a delivery is lost if it fails,
  or if the application stops before it.
- A message broker was rejected as too much for a single instance.

### 3. Channels as Spring beans

Each channel implements a `DeliveryChannel` interface, which declares:
- Its `Channel` enum value.
- The delivery modes it supports.
- How to deliver a list of events.

The immediate event dispatcher, the digest scheduler and the rule validation work only with that interface.

In-app supports `IMMEDIATE`.

Email supports `DIGEST`, because the proposal defines no email for a single event.

### 4. Rule validation

One validator reads all rules and logs every invalid one. A rule is invalid in the cases listed in
[the rule validation requirement](specs/delivery-rules/spec.md), and also when its cron expression cannot be parsed.

- At startup, the validator throws, which stops the application context.
- In each run of `ImmediateEventDispatcher` (see [decision 2](#2-deliver-with-an-outbox-poller)) or of
  `DigestScheduler` (see [decision 5](#5-digest-scheduling)), and before a digest is sent,
  an invalid rule closes the application:
  - `SpringApplication.exit` is called from a separate thread, with a non-zero exit code.
  - The task executor waits for running tasks to finish.

### 5. Digest scheduling

The digest scheduler (`DigestScheduler`) is the component that keeps one cron job for each `DIGEST` rule, in
the existing `TaskScheduler`. The jobs run on the `TaskExecutor`. The schedule uses the same cron format as
`task_config`.

It also runs in the `TaskScheduler` with a fixed delay, equal to the poll interval. Each run reads and validates
the delivery rules, and updates the jobs:
- A new `DIGEST` rule gets a job.
- A removed rule, or one that is no longer `DIGEST`, has its job cancelled.
- A rule with a different schedule has its job replaced.

- A reload endpoint was rejected: it has to be called after each change in the database.
- Updating the jobs from the immediate event dispatcher was rejected: it mixes delivery with scheduling.

Each run of a digest job:
1. Validates the rules and reads its rule again. It stops if the rule was removed or is no longer `DIGEST`.
   This covers a change made after the last run of the `DigestScheduler`, when the job is not cancelled yet.
2. Reads the pending `EMAIL` rows of the event type. It stops if there are none.
3. Renders a plain-text Thymeleaf template and sends it.
4. Sets `delivered_at` on those rows only after the send succeeds.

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
  - Storing the email-to-principal map in a new table was rejected: it adds a table, and code to keep it
    consistent with the authorized clients.

### 8. API

- `GET /notifications`: all notifications, newest first.
- `PUT /notifications/{id}/read`: idempotent, and responds 404 for an unknown id.

## Risks / Trade-offs

- [An in-app notification appears up to one poll interval after its event]\
  → Accepted: a few seconds of delay do not matter for these events.
- [A future channel that calls an external service can deliver twice, as a rollback cannot undo the call]\
  → Accepted: the only `IMMEDIATE` channel is in-app, which writes to the database.
- [A delivery that always fails is retried in each run and fills the log]\
  → Accepted: the log shows the problem, and the delivery succeeds once it is fixed.
- [The application stops between sending a digest and updating its rows, so the digest is sent twice]\
  → Accepted: a repeated email is better than a lost one.
- [Refresh tokens are stored in plain text in the database]\
  → Accepted: database access is restricted. Encryption can be added to the JDBC service later.
- [Google revokes the refresh token, and digests fail]\
  → Events stay pending and the failure is logged. Logging in again fixes it.
- [An invalid rule stops the whole application, and a service that restarts it keeps failing]\
  → The log names every invalid rule, so that it can be fixed in the database.

## Migration Plan

1. Run only the new `CREATE TABLE` statements on the existing database.
   [`sql/v2/create_db.sql`](/sql/v2/create_db.sql) drops the database, so it must not be run again.
2. Enable the Gmail API and set the digest recipient variable.
3. Deploy, then log in with the authorized Google account to grant the new permission.
4. Insert the delivery rules.

Rollback: deploy the previous version. The new tables can stay.
