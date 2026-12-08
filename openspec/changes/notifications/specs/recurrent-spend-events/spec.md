# Spec Delta

## Purpose

Defines which events recurrent spend tasks emit, so the user knows about the spends that need action and the ones registered for them.

## ADDED Requirements

### Requirement: Manual tasks emit an event

A recurrent spend task of type `MANUAL` SHALL emit an `EXPENSE_WAITING_TO_BE_PAID` event for each spend it creates.

#### Scenario: Manual task creates a spend
- **WHEN** a `MANUAL` recurrent spend task creates a spend
- **THEN** an `EXPENSE_WAITING_TO_BE_PAID` event is emitted for that spend

### Requirement: Automatic tasks emit an event

A recurrent spend task of type `AUTOMATIC` SHALL emit an `EXPENSE_CREATED` event for each spend it creates.

#### Scenario: Automatic task creates a spend
- **WHEN** an `AUTOMATIC` recurrent spend task creates a spend
- **THEN** an `EXPENSE_CREATED` event is emitted for that spend

### Requirement: One event per spend

A recurrent spend task SHALL emit one event for each spend it creates, and none for a spend it does not create.

#### Scenario: Task creates no spend
- **WHEN** a recurrent spend task runs and creates no spend
- **THEN** no event is emitted

#### Scenario: Task creates several spends
- **WHEN** a recurrent spend task creates two spends
- **THEN** two events are emitted, one for each spend
