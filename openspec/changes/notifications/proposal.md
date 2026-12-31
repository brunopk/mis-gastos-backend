# Proposal

## Why

When a manual task is created the user has to be told, because a manual task needs their action (e.g. pay a bill and register the spend). In a similar way, when an automatic task is created the user has to be told that the expense was correctly billed and automatically added in Mis Gastos (e.g. a task to check that Spotify was correctly billed).

Other events will need to reach the user in the future, and different events need different delivery. Some should be shown to the user immediately, such as an in-app notification for each pending expense. Others are better collected and sent later, grouped into a periodic email.

## What Changes

- **Events** record what the user should know about, with these types:
  - `EXPENSE_WAITING_TO_BE_PAID`
  - `EXPENSE_CREATED`
  - Other event types can be added later.
- This change adds the groundwork only: no task emits events yet.
  - `EXPENSE_WAITING_TO_BE_PAID` from `MANUAL` tasks is left for [issue #46](https://github.com/brunopk/mis-gastos-backend/issues/46).
  - `EXPENSE_CREATED` from `AUTOMATIC` tasks is left for [issue #47](https://github.com/brunopk/mis-gastos-backend/issues/47).
- A **delivery rule** defines, for an event type and a channel, how the event is delivered:
  - `IMMEDIATE`: delivered within seconds after the event is emitted.
  - `DIGEST`: grouped with other events and delivered on a schedule.
- Channels are pluggable, starting with in-app and email.
- Delivery rules are defined by the user, in the database, like `task_config`.
  - There are no built-in rules, and no endpoint to change them.
  - Rule changes apply without a restart.
  - A rule applies to the events emitted after it was added.
  - An event type with no rule for a channel is not delivered on that channel.
    - A warning is logged.
- A new doc, [`doc/tasks.md`](/doc/tasks.md), explains all the configuration:
  - Tasks: `task_config`, task types (`MANUAL`, `AUTOMATIC`).
  - Delivery rules: modes, schedule format and examples.
  - Properties: the digest recipient email.
- An event can be delivered on several channels. On each channel it is delivered only once.
- Each pending delivery is saved in the database until it succeeds. A failed immediate one is retried within
  seconds, and a failed digest on its next schedule.
- In-app notifications:
  - An in-app notification is created for each event with an `IMMEDIATE` in-app rule.
  - New endpoints to list in-app notifications and mark them as read.
- Email digests:
  - A scheduled job runs for each event type with a `DIGEST` email rule.
  - It groups the events of that type not yet emailed into one email.
  - A digest never mixes event types.
  - If there are no events, no email is sent.
  - The recipient is the email address set in the application properties.
  - Email is sent with the Gmail API, on behalf of the authorized Google account.
- Reading a notification does not remove its event from the digest.

## Terms

- **Event:** something the user should know about.
- **Notification:** the in-app message for an event.
- **Digest:** one email that groups the events of one type not yet emailed.
- **Delivery rule:** how an event type is delivered on a channel: `IMMEDIATE` or `DIGEST` with a schedule.

## Capabilities

### New Capabilities

- `events`: event model, event types.
- `delivery-rules`: rule per event type and channel, with its delivery mode and digest schedule.
- `in-app-notifications`: a notification per event, plus list and mark-as-read.
- `email-digest`: scheduled job per event type that groups its pending events and sends them by email.

### Modified Capabilities

- None. No specs exist yet in `openspec/specs/`.

## Impact

- New concepts: events, in-app notifications and digests.
- API: list in-app notifications and mark them as read.
- Google login: a new permission to send email, and tokens stored in the database.
- Limitation: single user. Notifications have no recipient.
- Non-goals:
  - Other channels (Firebase, SMS).
  - Other event types.
  - Emitting events from recurrent spend tasks.
  - Endpoints to change the configuration.
  - Resolving notifications when a task is completed.
  - Reminders for events still unresolved, e.g. an expense still waiting to be paid.