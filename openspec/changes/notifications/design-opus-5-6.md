# Design

## Context

See the [Why](proposal.md#why) section in [`proposal.md`](proposal.md) for the motivation, and [`specs`](specs) for the
requirements. This is the current state that shapes the approach:

- Scheduling:
  - [`TaskDispatcher`](/src/main/java/com/bruno/misgastos/utils/TaskDispatcher.java) schedules the `task_config` rows
    once, at startup. It has no way to reschedule or cancel a task.
  - The `taskScheduler` bean has one thread, and `@EnableScheduling` is not used.
- Email:
  - [`GoogleMailServiceImpl`](/src/main/java/com/bruno/misgastos/services/google/GoogleMailServiceImpl.java) exists but
    cannot send: its credential is `null`, and it encodes the message with Base64 instead of the URL-safe variant that
    the Gmail API requires.
  - The Google login does not request any Gmail scope.
- Google tokens:
  - Spring keeps them in memory, and so does the email to principal map in
    [`GoogleAuthServiceImpl`](/src/main/java/com/bruno/misgastos/services/google/GoogleAuthServiceImpl.java).
    After a restart, no Google API can be called until the user logs in again.
  - The login does not request offline access, so Google does not return a refresh token.
  - The `google_auth_token` table, its entity and `EncryptionUtils` exist, but nothing uses them.
- Deployment:
  - One instance runs as a `systemd` service with `Restart=on-failure` (see [`doc/linux.md`](/doc/linux.md)).
  - There is no schema migration tool.
  - [`create_db.sql`](/sql/v2/create_db.sql) drops and recreates the whole database.

## Goals / Non-Goals

**Goals:**

- An emitted event and its pending deliveries are saved together with the operation that emits the event.
- All delivery state lives in the database, so a restart needs no recovery step.
- A new channel needs one new class and one new enum value, with no change to the delivery logic.
- Emails can be sent in the background, with no user session and after a restart.

**Non-Goals:**

- Running more than one instance of the application.
- Moving the recurrent spend tasks to the new scheduling approach.
- Using or removing the `send_mail`, `mail_subject` and `mail_body_template` columns of `task_config`.
- Cleaning up old events, deliveries and notifications.

## Decisions

### 1. Save deliveries on emission and deliver them from a poller

The flow has two separate halves, joined only by the database:

```text
emitter transaction                            poller (every 10 seconds)
-------------------                            -------------------------
operation (e.g. save a spend)                  read pending deliveries
EventService.emit(type, spendId)               read and validate the delivery rules
  insert event                                 for each due delivery or digest:
  for each channel with a rule:                  channel.deliver(type, events)
    insert pending event_delivery                mark as DELIVERED
```

- `EventService.emit` joins the transaction of the caller. It only writes to the database and never calls a channel.
- The poller runs with a fixed delay, set in `mis-gastos.notifications.poll-interval-in-seconds` (10 by default).
- A failed delivery cannot affect the emitter, because the emitter has already finished.

Joining the transaction has two benefits:

- An event exists only if its operation was committed.
- The event can reference a spend created in the same transaction, which a separate transaction could not see.

**Alternatives considered:**

- Deliver inside `emit`: a slow or failed Gmail call would block or break the emitter.
- Spring application events (`@TransactionalEventListener`): they live in memory, so a restart loses them. A poller
  would still be needed to recover.
- A message broker: one more service to run, for a few events per day.

### 2. Use four new tables

| Table            | Columns                                                                                     |
|------------------|---------------------------------------------------------------------------------------------|
| `event`          | `id`, `type`, `spend_id` (nullable), `emitted_at`                                           |
| `delivery_rule`  | `id`, `event_type`, `channel`, `mode`, `cron_expression` (nullable), `created_at`, `updated_at` |
| `event_delivery` | `id`, `event_id`, `channel`, `status`, `last_attempt_at` (nullable), `delivered_at` (nullable) |
| `notification`   | `id`, `event_id`, `created_at`, `read_at` (nullable)                                        |

- Unique keys:
  - `delivery_rule (event_type, channel)`: one rule per event type and channel.
  - `event_delivery (event_id, channel)`: one delivery per event and channel.
  - `notification (event_id)`: one notification per event.
- `event_delivery` has an index on `status`, because the poller filters by it.
- `type`, `channel`, `mode` and `status` are `ENUM` columns, like `task_config.task_type`. The database rejects unknown
  values, so a typo in a rule fails when the user writes it. Adding a value requires an `ALTER TABLE`.
- `delivery_rule.updated_at` uses `ON UPDATE CURRENT_TIMESTAMP`, because the user edits the rules with SQL and
  [decision 4](#4-calculate-when-a-digest-is-due-from-the-saved-data) depends on that value.
- `event.spend_id` uses `ON DELETE SET NULL`, so old events do not prevent deleting a spend.

`event_delivery` does not copy the mode or the schedule. The current rule always decides them, which is what makes rule
changes apply without a restart. This has the following effects:

| Change to a rule                    | Effect on the deliveries already pending                                      |
|-------------------------------------|-------------------------------------------------------------------------------|
| Mode or schedule changed            | They follow the new mode or schedule                                          |
| Rule removed                        | They stay pending and are not delivered                                       |
| Rule added again after being removed | They are delivered by the new rule, because a rule existed on their emission |
| Rule added for the first time       | None: older events have no `event_delivery` for that channel                  |

**Alternative considered:** one status column per channel in `event`. It needs fewer tables, but every new channel
changes the `event` table and the queries.

### 3. Implement each channel as a `DeliveryChannel`

Channels follow the same pattern as `TaskRunner`: an interface in a new `channels` package, with one Spring `@Component`
for each channel.

```java
public interface DeliveryChannel {
  Channel getChannel();

  Set<DeliveryMode> getSupportedModes();

  void deliver(EventType type, List<Event> events);
}
```

- `InAppDeliveryChannel`: supports `IMMEDIATE` and inserts one `notification` for each event.
- `EmailDeliveryChannel`: supports `IMMEDIATE` and `DIGEST`, and sends one email with all the events it receives.

The poller calls `deliver` with one event for an `IMMEDIATE` rule, and with all the pending events of the type for a
`DIGEST` rule. The specs limit only the in-app channel to one mode, so an `IMMEDIATE` email is valid. It is an email
with a single event and needs no extra code.

`EventService`, the poller and the rule validation receive a `List<DeliveryChannel>` from Spring, and never name a
specific channel.

**Alternative considered:** a `switch` on the channel inside the poller. It is shorter with two channels, but every new
channel changes the delivery logic.

### 4. Calculate when a digest is due from the saved data

The same poller handles both modes. No job is registered in a scheduler for each `DIGEST` rule. On each run, a pending
delivery with a `DIGEST` rule is due when:

```text
next(cron_expression, base) <= now

base = latest of:
  event.emitted_at
  event_delivery.last_attempt_at
  delivery_rule.updated_at
```

If at least one delivery of an event type is due on a channel, the digest includes all the pending ones of that type.
Each value in `base` covers one requirement:

- `emitted_at`: the event waits for the first scheduled time after its emission.
- `last_attempt_at`: a failed digest waits for its next scheduled time, instead of being retried every 10 seconds.
- `updated_at`: a changed schedule applies from the moment of the change, and never sends a digest for a past time.

Results of this approach:

- A digest missed while the application was stopped is sent after the next start, instead of waiting for the next
  schedule. This matters for a weekly or monthly digest.
- If no event is pending, there is nothing to calculate, so an empty digest cannot be sent.
- Schedules use the Spring cron format and the time zone of the server, like `task_config.cron_expression`.

**Alternative considered:** one `CronTrigger` for each rule in the `TaskScheduler`. It reuses a known mechanism, but the
application would have to detect rule changes, and cancel and register jobs to match. It also skips the digests missed
while the application was stopped.

### 5. Run the poller on its own single thread

The poller is a `@Scheduled` method that runs on a new `notificationScheduler` bean, with one thread.

- Two runs never overlap, so a delivery is never processed twice at the same time and no locking is needed.
- A slow Gmail call does not delay the recurrent spend tasks, which depend on the only thread of `taskScheduler`.
- Each run processes the `IMMEDIATE` deliveries before the digests, and in-app before email.
- The Gmail client has connection and read timeouts, so a call cannot block the poller forever.

The bean method returns `TaskScheduler`, not `ThreadPoolTaskScheduler`. The second type is also a `TaskExecutor`, and it
would be a second candidate where `TaskConfig` injects one.

**Alternative considered:** reuse `taskScheduler` and `taskExecutor`. The executor can run several threads, so two runs
could overlap, and a full queue would reject runs.

### 6. Mark as delivered in the same transaction as the delivery

Each call to `deliver` runs in its own transaction, which also sets `status` and `delivered_at`:

- On success, the transaction is committed.
- On failure:
  - The transaction is rolled back and the error is logged.
  - A second transaction sets `last_attempt_at`.
  - The poller continues with the next delivery, so one failure does not block the others.

The result depends on the channel:

- In-app: the notification and the status are saved together, so the delivery happens exactly once.
- Email: the status is saved after Gmail accepts the message. If the application stops between both steps, the email is
  sent again. See [Risks / Trade-offs](#risks--trade-offs).

**Alternative considered:** mark the events as emailed before sending. A crash would then lose the digest without any
notice, which the specs forbid.

### 7. Validate the rules in one place and exit with a dedicated code

`DeliveryRuleValidator` reads all the rules, logs every invalid one, and then throws `InvalidDeliveryRuleException`, an
`ApiException` with the new `INVALID_DELIVERY_RULE` error code. A rule is invalid in the cases listed in
[`delivery-rules`](specs/delivery-rules/spec.md), and also when its cron expression cannot be parsed, because such a
schedule can never run.

It runs at two moments:

- At startup, from a `SmartInitializingSingleton`. It runs before the web server accepts requests, and an exception
  there stops the startup.
- In the poller, when there are pending deliveries and before any of them is delivered.
  - Events waiting for a digest count as pending. A wrong rule is then found within seconds, not at the digest time.

`EventService.emit` does not validate. It only checks which channels have a rule, so a wrong rule never breaks the
emitter.

Closing the application needs two precautions:

- **Exit code:** with `Restart=on-failure`, `systemd` would restart the application every 2 seconds, forever.
  - The exception implements `ExitCodeGenerator` and returns 78, the usual code for a configuration error.
  - The unit file in [`doc/linux.md`](/doc/linux.md) gets `RestartPreventExitStatus=78`.
- **Thread:** the poller starts the exit from a new thread and returns. Closing the Spring context waits for the running
  scheduled methods, so closing it from the poller thread would wait for itself until the timeout.

**Alternative considered:** `CHECK` constraints in `delivery_rule`. They would reject a wrong rule earlier, but they
would repeat in SQL the modes that each channel declares in code. The application would still have to validate, as the
specs require.

### 8. Store the Google tokens in `google_auth_token`

A new `OAuth2AuthorizedClientService` implementation replaces the in-memory one from Spring. Spring calls it on each
login and on each token refresh, so Google Tasks also works after a restart, with no change to its code.

- Table:
  - New columns: `principal_name` (unique), `email` and `updated_at`.
  - The token columns become `TEXT`, because an encrypted Google token can exceed 512 characters.
- Encryption:
  - Both tokens are encrypted with the existing `EncryptionUtils`.
  - The key comes from a new `MIS_GASTOS_TOKEN_ENCRYPTION_KEY` environment variable: 32 random bytes in Base64.
- Principal: `GoogleAuthService.getPrincipalByEmail` reads the table, and its in-memory map is removed.
- Refresh token:
  - The login request adds `access_type=offline` and `prompt=consent`, in both security filter chains.
  - If a response has no refresh token, the stored one is kept.
- Access token: the private method of `GoogleTasksServiceImpl` that obtains it moves to `GoogleAuthService`, to share it
  with the mail service.

**Alternative considered:** `JdbcOAuth2AuthorizedClientService`, provided by Spring. It needs less code, but it stores
the tokens without encryption, needs its own table, and does not store the email used to find the principal.

### 9. Send the emails with the existing Gmail service

- `GoogleMailService.sendMail` keeps its signature. The implementation obtains the access token of
  `mis-gastos.google.authorized-account`, and encodes the message with the URL-safe Base64 variant.
- The Google login requests the `https://www.googleapis.com/auth/gmail.send` scope, which can send but not read emails.
- The recipient is `mis-gastos.notifications.digest-recipient`, from a new `MIS_GASTOS_DIGEST_RECIPIENT` variable.
- The body is a Thymeleaf template in HTML mode, which escapes the spend descriptions.
  - `ThymeleafUtils` only builds engines in text mode, so it gets a parameter for the mode.
- One template is shared by all event types. It lists the emission time of each event and, if there is a spend, its
  date, description and value.
- The subject depends on the event type. It comes from a `switch` with no `default`, so a new event type without a
  subject does not compile.

**Alternative considered:** SMTP with `spring-boot-starter-mail`. It needs a separate Gmail app password, and the
proposal already chose the Gmail API.

### 10. Expose two endpoints for notifications

| Request                     | Body                | Response                                                   |
|-----------------------------|---------------------|------------------------------------------------------------|
| `GET /notifications`        |                     | 200 with all the notifications, newest first               |
| `PATCH /notifications/{id}` | `{"is_read": true}` | 200 with the notification, or 404 (`RESOURCE_NOT_FOUND`)   |

- `NotificationDto` has `id`, `event_type`, `spend_id` (nullable), `created_at` and `is_read`.
  - `spend_id` is not required by the specs. Without it, the client could not tell which expense was created.
- `is_read` is calculated from `read_at`. Marking a read notification again keeps the first `read_at`.
- Any `is_read` value other than `true` returns 400, because marking as unread is not supported.
- The list has no pagination, like the other lists of the API.

**Alternative considered:** `POST /notifications/{id}/read`. It needs no body, but `PATCH` is the style already planned
for tasks in [`TaskController`](/src/main/java/com/bruno/misgastos/controllers/TaskController.java).

## Risks / Trade-offs

- **[An email can be sent twice]** The application can stop after Gmail accepts an email and before the status is saved,
  or the response can be lost in a timeout.\
  → Accepted: the Gmail API cannot detect repeated messages, and a repeated digest is better than a lost one.
- **[`EXPENSE_WAITING_TO_BE_PAID` does not say which expense]** An unpaid expense has no spend yet, so the event has
  only a type and a date.\
  → Accepted: no task emits events in this change.
  [Issue #46](https://github.com/brunopk/mis-gastos-backend/issues/46) must add a reference, such as a nullable
  `task_id` in `event`, before emitting this type.
- **[A wrong rule stops the whole application]** A mistake in one SQL statement also stops the API and the tasks.\
  → Accepted: the specs require it. The log names every invalid rule, and [`doc/tasks.md`](/doc/tasks.md) has valid
  examples.
- **[A slow email delays the in-app notifications]** Both share the poller thread.\
  → Mitigation: in-app goes first in each run, and the Gmail timeouts limit the delay.
- **[A permanent failure is logged every 10 seconds]** An `IMMEDIATE` delivery has no retry limit.\
  → Accepted: the specs require the delivery to stay pending until it succeeds.
- **[The database and the application use different time zones]** The database writes `delivery_rule.updated_at`, and
  the application compares it with its own clock. A wrong offset would move the digests.\
  → Mitigation: check with a real MariaDB that a value written by the database is read as the current time.
- **[Google revokes the refresh token]** Digests fail until the next login.\
  → Mitigation: the error is logged and the events stay pending. [`doc/google.md`](/doc/google.md) already explains how
  to publish the app, which avoids the expiration after 7 days.
- **[Losing the encryption key makes the stored tokens useless]**\
  → Accepted: a new login replaces them.
- **[Each login shows the Google consent screen]** This is caused by `prompt=consent`.\
  → Accepted: without it, Google returns a refresh token only the first time.

## Migration Plan

1. Create an upgrade script in [`sql/v2`](/sql/v2) and apply the same changes to
   [`create_db.sql`](/sql/v2/create_db.sql), which cannot be used on a database with data. The script:
   - Creates the four new tables.
   - Recreates `google_auth_token`, which is safe because nothing writes to it today.
2. Update the documentation:
   - [`doc/tasks.md`](/doc/tasks.md): tasks, delivery rules and properties, as listed in the proposal.
   - [`doc/configuration.md`](/doc/configuration.md): the two new environment variables.
   - [`doc/linux.md`](/doc/linux.md): `RestartPreventExitStatus=78`.
   - [`doc/glossary.md`](/doc/glossary.md): the terms in the [Terms](proposal.md#terms) section of the proposal.
3. In production, before starting the new version:
   - Back up the database and run the upgrade script.
   - Define `MIS_GASTOS_DIGEST_RECIPIENT` and `MIS_GASTOS_TOKEN_ENCRYPTION_KEY`.
   - Add the `gmail.send` scope to the Google consent screen.
   - Update the unit file and run `systemctl daemon-reload`.
4. Start the new version and log in with the authorized Google account, to grant the new scope and store the tokens.
5. Add the delivery rules.

**Rollback:** start the previous JAR. It ignores the new tables and variables, and it does not use `google_auth_token`,
so the database does not need to be restored.
