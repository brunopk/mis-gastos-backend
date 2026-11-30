# Proposal

## Why

The backend can send an FCM push (`FirebaseService.sendPushNotification`), but nothing uses it: `RecurrentSpendTaskRunnerImpl.processManualTask` has a `// TODO: send push notification`. When a manual task is created the user has to be told, because a manual task needs their action (e.g. pay a bill and register the spend). Calling Firebase directly from each task runner would not scale, since other events will need to notify the user in the future.

## What Changes

- Add a `NotificationService` that is the single entry point for notifying the user about an event. It builds the title/body, resolves the target device(s), sends the push through `FirebaseService` and records the outcome.
- Define a notification event type (initially only `MANUAL_TASK_CREATED`) so new event types can be added without changing callers' contracts.
- Notify the user when a manual task is created by `RecurrentSpendTaskRunnerImpl` (replaces the TODO).
- A failure to send a notification must be logged and must NOT make the task execution fail or roll back.
- Persist the notifications that were generated (event type, title, body, related task, status, timestamps) so they can be audited and, later, listed by the frontend.

## Capabilities

### New Capabilities
- `notification-management`: generating, sending and recording notifications for application events. First supported event: creation of a manual task.

### Modified Capabilities
<!-- None: there are no existing specs under openspec/specs/. -->

## Impact

- Code: new `NotificationService`/`NotificationServiceImpl`, `Notification` entity + `NotificationSpringDataRepository`, event type enum, `ErrorCode` additions if needed; `RecurrentSpendTaskRunnerImpl` calls the new service; `FirebaseService` is reused unchanged.
- Database: new `notification` table in `sql/v2/create_db.sql`, with a FK to `task`.
- API: none required for the first version (no endpoint to list notifications yet).
- Non-goals: user notification preferences, per-event opt-out, notifications for automatic tasks, Gmail-detected spends or task failures (future events).

## Open Questions

- Where do device tokens come from? Today the caller must supply one and nothing stores them. This proposal assumes a single configured token (property/env var) for now; a device-token registry (register/unregister endpoints) would be a separate change. Confirm or adjust.
