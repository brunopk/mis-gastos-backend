# Spec Delta

## Purpose

Defines delivery rules: how each event type is delivered on each channel. The user defines the rules in the database.

## ADDED Requirements

### Requirement: Delivery rule per event type and channel

A delivery rule SHALL define, for one event type and one channel, one of these delivery modes:
- `IMMEDIATE`: the event is delivered within the poll interval after it is emitted.
- `DIGEST`: the event is grouped with others and delivered on a schedule.

The poll interval is the time the system waits between two checks for pending deliveries. It SHALL be set in the
application properties, and SHALL be 10 seconds by default.

A rule with the `DIGEST` mode SHALL have a schedule.

#### Scenario: Immediate rule
- **WHEN** an event is emitted and its type has an `IMMEDIATE` rule for a channel
- **THEN** the event is delivered on that channel within the poll interval

#### Scenario: Digest rule
- **WHEN** an event is emitted and its type has a `DIGEST` rule for a channel
- **THEN** the event is not delivered immediately
- **AND** it is delivered in the next digest on that channel

### Requirement: Channels

The system SHALL support the in-app and email channels.

The system SHALL allow adding other channels without changing the delivery rules.

#### Scenario: Supported channels
- **WHEN** a delivery rule is defined
- **THEN** its channel is either in-app or email

### Requirement: Missing rule

The system SHALL NOT deliver an event on a channel when its type has no rule for that channel.

The system SHALL log a warning in that case.

#### Scenario: No rule for a channel
- **WHEN** an event is emitted and its type has no rule for a channel
- **THEN** the event is not delivered on that channel
- **AND** a warning is logged

### Requirement: Rule validation

The system SHALL validate delivery rules at startup.

The system SHALL validate delivery rules again before processing any event, on any channel.

A rule SHALL be invalid if its channel does not support its mode.

The in-app channel SHALL support only `IMMEDIATE`.

A `DIGEST` rule without a schedule SHALL be invalid.

An `IMMEDIATE` rule with a schedule SHALL be invalid.

The system SHALL log all invalid rules.

If any rule is invalid, the system SHALL close the application.

#### Scenario: Digest on in-app
- **WHEN** a `DIGEST` in-app rule exists
- **THEN** the error naming the rule is logged
- **AND** the application closes

#### Scenario: Schedule on an immediate rule
- **WHEN** an `IMMEDIATE` rule has a schedule
- **THEN** the error naming the rule is logged
- **AND** the application closes

#### Scenario: Valid rules
- **WHEN** all rules are valid
- **THEN** the application starts

#### Scenario: Several invalid rules
- **WHEN** several rules are invalid
- **THEN** all of them are logged
- **AND** the application closes

#### Scenario: Rule becomes invalid at runtime
- **WHEN** a rule is changed in the database to an invalid one
- **AND** an event is about to be processed
- **THEN** the invalid rule is logged
- **AND** the application closes

### Requirement: Several channels per event

An event SHALL be deliverable on several channels at once.

On each channel, the system SHALL deliver the event only once.

#### Scenario: Event on two channels
- **WHEN** an event type has an `IMMEDIATE` in-app rule and a `DIGEST` email rule
- **THEN** the event creates an in-app notification
- **AND** the event is included in one email digest

### Requirement: Rule changes apply without a restart

The system SHALL apply added, changed and removed delivery rules without a restart.

#### Scenario: Digest schedule changed
- **WHEN** the schedule of a `DIGEST` rule is changed in the database
- **THEN** the next digests follow the new schedule without a restart

#### Scenario: Digest rule removed
- **WHEN** a `DIGEST` rule is removed from the database
- **THEN** no more digests are sent for that rule

#### Scenario: Rule added after an event
- **WHEN** a rule is added after an event of its type was emitted
- **THEN** that event is not delivered by the new rule

### Requirement: Rules are defined by the user

The system SHALL NOT provide built-in delivery rules.

The system SHALL NOT provide an endpoint to change delivery rules.

#### Scenario: Fresh installation
- **WHEN** the application starts without any delivery rule
- **THEN** no event is delivered
- **AND** a warning is logged for each emitted event
