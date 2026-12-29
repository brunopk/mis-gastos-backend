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

#### Scenario: Event emitted
- **WHEN** an event is emitted
- **THEN** the system evaluates the delivery rule of its type for each channel

### Requirement: Event emission does not break the emitter

A failure to deliver an event SHALL NOT make the operation that emitted it fail.

#### Scenario: Delivery fails
- **WHEN** an event is emitted and its delivery on a channel fails
- **THEN** the operation that emitted the event still completes
- **AND** the failure is logged
