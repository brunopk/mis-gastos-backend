# Spec Delta

## Purpose

Defines delivery rules: how each event type is delivered on each channel. The user defines the rules in the database.

## ADDED Requirements

### Requirement: Delivery rule per event type and channel

A delivery rule SHALL define, for one event type and one channel, one of these delivery modes:
- `IMMEDIATE`: the event is delivered as soon as it is emitted.
- `DIGEST`: the event is grouped with others and delivered on a schedule.

A rule with the `DIGEST` mode SHALL have a schedule.

#### Scenario: Immediate rule
- **WHEN** an event is emitted and its type has an `IMMEDIATE` rule for a channel
- **THEN** the event is delivered on that channel right away

#### Scenario: Digest rule
- **WHEN** an event is emitted and its type has a `DIGEST` rule for a channel
- **THEN** the event is not delivered right away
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


TODO: this spec should be generalized to any channel right ?


#### Scenario: No rule for a channel
- **WHEN** an event is emitted and its type has no rule for the in-app channel
- **THEN** no in-app notification is created
- **AND** a warning is logged

### Requirement: Several channels per event

An event SHALL be deliverable on several channels at once.

On each channel, the system SHALL deliver the event only once.

#### Scenario: Event on two channels
- **WHEN** an event type has an `IMMEDIATE` in-app rule and a `DIGEST` email rule
- **THEN** the event creates an in-app notification
- **AND** the event is included in one email digest

### Requirement: Rules are defined by the user

The system SHALL NOT provide built-in delivery rules.

The system SHALL NOT provide an endpoint to change delivery rules.

#### Scenario: Fresh installation
- **WHEN** the application starts without any delivery rule
- **THEN** no event is delivered
- **AND** a warning is logged for each emitted event
