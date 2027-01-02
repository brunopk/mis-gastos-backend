# Design comparison: Opus 5.6 and Sonnet 5.6

This document compares [`design-opus-5-6.md`](design-opus-5-6.md) (Opus) with
[`design-sonnet-5-6.md`](design-sonnet-5-6.md) (Sonnet). Both are measured against [`proposal.md`](proposal.md) and
[`specs`](specs). Statements about the existing code are taken from the designs and were not checked again.

## Result

Use the Opus design as the base, with the changes listed in
[Changes to make to the Opus design](#changes-to-make-to-the-opus-design).

- Opus handles restarts and failures better: missed digests, the `systemd` restart loop, slow Gmail calls and deleted
  spends.
- Sonnet is shorter and simpler in some places, and covers a requirement that Opus omits: the warning for a missing
  rule.

## What both designs share

- `EventService.emit` joins the transaction of the caller, and saves the event with one pending delivery per channel.
- A poller delivers the pending rows, every 10 seconds by default.
- The mode and schedule are read from the current rule, never copied to the delivery.
- Each channel is a `DeliveryChannel` bean. Email supports both modes, and in-app only `IMMEDIATE`.
- Each delivery has its own transaction, and a repeated email is preferred over a lost one.
- Google tokens are encrypted in `google_auth_token`, through a custom `OAuth2AuthorizedClientService`.
- Emails are sent with the Gmail API, the `gmail.send` scope and an HTML Thymeleaf template.

## Differences

| Topic                   | Opus                                    | Sonnet                              | Preferred |
|-------------------------|-----------------------------------------|-------------------------------------|-----------|
| Digest due time         | Calculated from saved data              | Next run time kept in memory        | Opus      |
| Missed digest           | Sent after the next start               | Waits for the next schedule         | Opus      |
| Poller thread           | New scheduler with one thread           | Existing `taskScheduler`, shared    | Opus      |
| Invalid rule, `systemd` | Exit code 78 prevents the restart       | Restart loop accepted               | Opus      |
| Validation in `emit`    | No                                      | Yes, closes the app after commit    | Opus      |
| Deleting a spend        | `ON DELETE SET NULL`                    | Not defined                         | Opus      |
| Types, channels, modes  | `ENUM` columns                          | `VARCHAR` columns                   | Opus      |
| Missing rule warning    | Not mentioned                           | Logged in `emit`                    | Sonnet    |
| Pending state           | `status` and `delivered_at`             | `delivered_at` is `NULL`            | Sonnet    |
| Mark as read            | `PATCH /notifications/{id}` with a body | `PUT /notifications/{id}/read`      | Sonnet    |
| Table names             | `event_delivery`, `notification`        | `delivery`, `in_app_notification`   | Opus      |

### Digest scheduling

- Sonnet calculates the next run from the current time at each start. If the application is stopped at the scheduled
  time, the digest waits for the next one, which can be a month later.
  - It lists this as a non-goal, and the specs do not forbid it.
- Opus needs two more columns (`last_attempt_at` and `updated_at`), but has no state in memory and sends the missed
  digest after the start.
  - The cost is a dependency on the database and the application using the same time zone, which it lists as a risk.

See [Opus decision 4](design-opus-5-6.md#4-calculate-when-a-digest-is-due-from-the-saved-data) and
[Sonnet decision 5](design-sonnet-5-6.md#5-digest-schedules-are-evaluated-on-each-tick).

### Poller thread

- In Sonnet, a slow Gmail call delays the triggers of the recurrent spend tasks. It relies on an HTTP timeout that it
  mentions only in a risk.
- Opus isolates the poller and makes the timeouts part of the decision. A second `TaskScheduler` bean has a cost:
  - `@Scheduled` must name the `notificationScheduler` bean.
  - Any injection of `TaskScheduler` by type must still resolve to `taskScheduler`.

See [Opus decision 5](design-opus-5-6.md#5-run-the-poller-on-its-own-single-thread) and
[Sonnet decision 4](design-sonnet-5-6.md#4-one-dispatcher-tick-run-sequentially).

### Rule validation

- Both validate at startup and before delivering, which is what the specs require.
- Sonnet also validates in `emit`. This adds a third path that can close the application, and detects the problem only
  a few seconds earlier than the poller.
- Sonnet states that an event emitted with an invalid rule is delivered once the rule is fixed. This does not hold for
  an unknown event type or channel: no delivery row can be created for it. The `ENUM` columns of Opus avoid this case.
- With [`doc/linux.md`](/doc/linux.md) as it is, an invalid rule makes `systemd` restart the application every 2
  seconds. Only Opus prevents it.

See [Opus decision 7](design-opus-5-6.md#7-validate-the-rules-in-one-place-and-exit-with-a-dedicated-code) and
[Sonnet decision 6](design-sonnet-5-6.md#6-rule-validation-stops-the-application).

### Data model

- Sonnet defines a foreign key from `event` to `spend` with no delete behavior. By default, MariaDB would then reject
  deleting a spend that has an event.
- `ENUM` columns reject a typo when the user writes the rule, instead of closing the application later. The cost is an
  `ALTER TABLE` for each new value.
- In Opus, `status` repeats what `delivered_at` already says, and the two can contradict each other.
- `notification` matches the term defined in the [Terms](proposal.md#terms) section of the proposal.

See [Opus decision 2](design-opus-5-6.md#2-use-four-new-tables) and
[Sonnet decision 2](design-sonnet-5-6.md#2-data-model).

### Mark as read

Both options meet the specs. `PUT /notifications/{id}/read` needs no body and no error for `is_read: false`. Opus
chooses `PATCH` to match the style planned for tasks, which is a valid reason if consistency is preferred.

See [Opus decision 10](design-opus-5-6.md#10-expose-two-endpoints-for-notifications) and
[Sonnet decision 9](design-sonnet-5-6.md#9-notification-endpoints).

### Documentation

| File                                            | Opus                      | Sonnet |
|-------------------------------------------------|---------------------------|--------|
| [`doc/tasks.md`](/doc/tasks.md)                 | Yes                       | Yes    |
| [`doc/configuration.md`](/doc/configuration.md) | Yes                       | Yes    |
| [`doc/linux.md`](/doc/linux.md)                 | Yes                       | No     |
| [`doc/glossary.md`](/doc/glossary.md)           | Yes                       | No     |
| [`doc/google.md`](/doc/google.md)               | No, only a migration step | Yes    |
| [`README.md`](/README.md)                       | No                        | No     |

## Changes to make to the Opus design

1. Log a warning in `EventService.emit` for each channel without a rule. The
   [`delivery-rules`](specs/delivery-rules/spec.md) spec requires it.
2. Remove `event_delivery.status`, and treat a row with an empty `delivered_at` as pending. Move the index to
   `delivered_at`.
3. Replace the `PATCH` endpoint with `PUT /notifications/{id}/read`.
4. Add these files to the documentation step:
   - [`doc/google.md`](/doc/google.md): the new scope and the need to log in again.
   - [`README.md`](/README.md): the link to [`doc/tasks.md`](/doc/tasks.md), as the project conventions require.
5. Add the risk, present in Sonnet, that changing an email rule from `DIGEST` to `IMMEDIATE` sends one email for each
   pending event.
6. State that `@Scheduled` names the `notificationScheduler` bean, and check the injections of `TaskScheduler`.

## Open point in both designs

Both deliver old pending events when a rule is removed and later added again. The specs are not clear about this case:

- [`delivery-rules`](specs/delivery-rules/spec.md) says that a rule added after an event does not deliver that event.
- [`email-digest`](specs/email-digest/spec.md) says that an event is waiting if its type had an email rule when it was
  emitted, which supports both designs.

The `delivery-rules` spec should state the expected result explicitly.
