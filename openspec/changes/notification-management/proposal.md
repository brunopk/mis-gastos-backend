# Proposal

## Why

When a manual task is created the user has to be told, because a manual task needs their action (e.g. pay a bill and register the spend). Other events will need to reach the user in the future, and different events need different delivery. Some should be shown to the user immediately, such as an in-app notification for each pending expense. Others are better collected and sent later, grouped into a periodic email.

## What Changes

- Generate events when something relevant happens, starting with the creation of manual and automatic tasks.
- The scheduled recurrent spend task emits a manual-task-created event each time it creates a manual task (an expense waiting to be paid). This replaces the pending TODO to notify the user.
  - In-app: an in-app notification is created immediately for each event, so the user sees each pending expense right away.
  - Email: the event is also included in the daily email digest, as a summary of the pending expenses.
- The scheduled recurrent spend task also emits an event when it creates a spend automatically.
  - In-app: an in-app notification is created immediately for each event, so the user can see what was registered for them.
  - Email: the event is also included in the daily email digest, as a summary of the spends registered automatically.
- Collect pending events periodically, through a scheduled job that gathers them into digests.
- Send events to the user through pluggable channels, starting with in-app and email:
  - In-app: a notification per event, created immediately.
  - Email: a periodic digest that groups pending events, with a configurable frequency (daily, weekly, every 3 days). A digest is a single email that summarizes several events that have not been sent yet (e.g. "3 expenses waiting to be paid"), instead of one email per event. Each digest is recorded with its outcome (sent or failed).
  - Each event type declares its channels and, for email, its digest frequency.
- The user can list their in-app notifications and mark them as read.

## Capabilities

### New Capabilities
- `notification-management`: how the system tells the user about what happens in the app. It covers:
  - Generating events, starting with the creation of manual and automatic tasks
  - In-app notifications created from each event, which the user can list and mark as read
  - Collecting pending events periodically into digests, sent by email with a configurable frequency
  - Configuration of the digest frequency and each event type's channels, stored in the system and changed directly in the database for now

  Channels are pluggable, so others can be added later.

### Modified Capabilities
<!-- None: there are no existing specs under openspec/specs/. -->

## Impact

- New concepts: events, in-app notifications and digests.
- API: list in-app notifications and mark them as read.
- Limitation: single user. Notifications have no recipient.
- Non-goals: other channels (Firebase, SMS), other event types, endpoints to change the configuration, and resolving notifications when a task is completed.