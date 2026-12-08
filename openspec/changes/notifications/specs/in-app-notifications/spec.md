# Spec Delta

## Purpose

Defines in-app notifications: the message shown to the user inside the app for an event. The user can list them and mark them as read.

## ADDED Requirements

### Requirement: Notification per event

The system SHALL create one in-app notification for each event whose type has an `IMMEDIATE` in-app rule.

#### Scenario: Immediate in-app rule
- **WHEN** an event is emitted and its type has an `IMMEDIATE` in-app rule
- **THEN** one unread notification is created for that event

TODO: what if I want to support multiple channels for the same event (in app and diggest) each one with its rules?? DIGEST/INMEDIATE may not be a property of the event

#### Scenario: Digest in-app rule
- **WHEN** an event is emitted and its type has a `DIGEST` in-app rule
- **THEN** no notification is created at emission time

### Requirement: List notifications

The system SHALL provide an endpoint to list in-app notifications.

Each notification SHALL show:
- Its event type.
- When it was created.
- Whether it was read.

#### Scenario: Notifications exist
- **WHEN** the user lists notifications
- **THEN** the response has every notification with its read state

#### Scenario: No notifications
- **WHEN** the user lists notifications and none exist
- **THEN** the response is an empty list

### Requirement: Mark as read

The system SHALL provide an endpoint to mark a notification as read.

#### Scenario: Unread notification
- **WHEN** the user marks an unread notification as read
- **THEN** the notification is read

#### Scenario: Already read
- **WHEN** the user marks a read notification as read
- **THEN** the notification stays read
- **AND** the request succeeds

#### Scenario: Unknown notification
- **WHEN** the user marks a notification that does not exist as read
- **THEN** the system responds with a not found error

### Requirement: Reading does not affect email

Reading a notification SHALL NOT remove its event from the email digest.

#### Scenario: Read before the digest
- **WHEN** the user reads a notification
- **AND** its event type has a `DIGEST` email rule
- **THEN** the next digest still includes the event

### Requirement: No recipient

Notifications SHALL NOT have a recipient.

#### Scenario: Single user
- **WHEN** the user lists notifications
- **THEN** the response has all notifications of the system
