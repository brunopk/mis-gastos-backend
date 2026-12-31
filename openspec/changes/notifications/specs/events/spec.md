# Spec Delta

## Purpose

Defines events: records of something the user should know about. Events are the input for every delivery channel.

## ADDED Requirements

### Requirement: Event types

The system SHALL support these event types:
- `EXPENSE_WAITING_TO_BE_PAID`
- `EXPENSE_CREATED`

#### Scenario: Known event type
- **WHEN** an event is emitted with a supported type
- **THEN** the system stores the event

### Requirement: Event content

Each event SHALL record:
- Its type.
- When it was emitted.
- The spend it refers to, if there is one.

#### Scenario: Event for a spend
- **WHEN** an event is emitted for a spend
- **THEN** the stored event has its type, the emission time and a reference to that spend

### Requirement: Event delivery is triggered on emission

The system SHALL apply the delivery rules of the event type when an event is emitted.

The system SHALL record a pending delivery for each channel that has a rule for the event type.

#### Scenario: Event emitted
- **WHEN** an event is emitted
- **THEN** the system evaluates the delivery rule of its type for each channel
- **AND** records a pending delivery for each channel that has one

### Requirement: Pending deliveries are not lost

The system SHALL keep a delivery as pending until it succeeds, also across restarts.

The system SHALL retry a failed `IMMEDIATE` delivery.

#### Scenario: Restart before delivery
- **WHEN** the application stops after an event is emitted and before it is delivered
- **THEN** the event is delivered after the application starts again

#### Scenario: Immediate delivery fails once
- **WHEN** an `IMMEDIATE` delivery fails and the cause is then fixed
- **THEN** a later attempt delivers the event

### Requirement: Event emission does not break the emitter

A failure to deliver an event SHALL NOT make the operation that emitted it fail.

#### Scenario: Delivery fails
- **WHEN** an event is emitted and its delivery on a channel fails
- **THEN** the operation that emitted the event still completes
- **AND** the failure is logged
