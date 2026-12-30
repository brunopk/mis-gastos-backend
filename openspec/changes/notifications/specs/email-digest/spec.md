# Spec Delta

## Purpose

Defines email digests: one email that groups the events of one type not yet emailed. A digest is sent on the schedule of its delivery rule.

## ADDED Requirements

### Requirement: Digest per event type

The system SHALL send digests on the schedule of each `DIGEST` email rule.

Each digest SHALL contain only events of one type.

#### Scenario: Two event types with digest rules
- **WHEN** both `EXPENSE_WAITING_TO_BE_PAID` and `EXPENSE_CREATED` have a `DIGEST` email rule
- **THEN** each type is sent in its own email, on its own schedule

### Requirement: Pending events only

A digest SHALL contain every event of its type that is waiting to be emailed. An event is waiting when both are
true:
- Its type had an email rule when the event was emitted.
- No email with the event has been sent successfully yet.

#### Scenario: Events pending
- **WHEN** a digest schedule fires
- **AND** three events of that type were not emailed yet
- **THEN** one email is sent with those three events

#### Scenario: Already emailed
- **WHEN** a digest schedule fires
- **THEN** events emailed in an earlier digest are not included again

### Requirement: No empty digest

The system SHALL NOT send a digest when there are no pending events of its type.

#### Scenario: Nothing pending
- **WHEN** a digest schedule fires and no event of that type is pending
- **THEN** no email is sent

### Requirement: Recipient

The system SHALL send digests to the email address set in the application properties.

#### Scenario: Recipient configured
- **WHEN** a digest is sent
- **THEN** its recipient is the configured email address

### Requirement: Failed sending

The system SHALL keep the events of a digest as pending when sending the email fails.

The system SHALL log the failure.

#### Scenario: Email fails
- **WHEN** a digest email cannot be sent
- **THEN** its events are not marked as emailed
- **AND** the failure is logged
- **AND** the next digest of that type includes them

### Requirement: Events are emailed once

The system SHALL mark the events of a digest as emailed after the email is sent.

#### Scenario: Email sent
- **WHEN** a digest email is sent
- **THEN** its events are marked as emailed
