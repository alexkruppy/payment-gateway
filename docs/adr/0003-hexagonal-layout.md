# 3. Hexagonal (ports & adapters) package layout

Date: 2026-08-16

## Status

Accepted

## Context

The gateway must remain testable and framework-agnostic in its core. Business
rules (can a created payment be captured? can an authorized payment be
cancelled? can a declined payment be retried on another PSP?) must be
unit-testable without a database, a web server, Kafka or an actual PSP.

## Decision

Structure the code into three layers, with dependencies pointing inward:

```
domain/        framework-free aggregates, value objects, domain events,
               repository port, business exceptions
application/   use cases (services) + in/out port interfaces
infrastructure adapters for web, JPA persistence, Kafka, outbox relay,
               PSP clients, webhook processing
```

Rules:

- The `domain` layer imports **no** Spring, Jakarta or Kafka types.
- `application` depends only on `domain` and its own ports
  (`PspAdapter`, `PspCommandScheduler`, `DomainEventPublisher`,
  `IdempotencyStore`, `PspSelectionPolicy`).
- `infrastructure` implements the ports (e.g. `PaymentIntentRepositoryAdapter`
  implements `PaymentIntentRepository`) and the use cases
  (`CreatePaymentIntentService` implements `CreatePaymentUseCase`).
- Persistence entities and mappers never leak outside `infrastructure`.
- Rehydration of the aggregate (`PaymentIntent.restore`) is side-effect free
  and emits no domain events, so webhook re-delivery is safe (ADR-0004/0006).

## Consequences

- Business rules are covered by fast unit tests (`PaymentIntentTest`,
  `CreatePaymentIntentServiceTest`, `FailoverPspAdapterTest`); infrastructure
  is covered by slice tests and Testcontainers integration tests.
- Swapping the mock PSP for a real provider, or JPA for JDBC, touches only the
  adapter layer.
- More classes and mapping methods than a classic controller → service →
  repository layout.

## Alternatives considered

- **Controller → Service → Repository (layered)** — fine for CRUD, but domain
  rules end up scattered across services and hard to test without a context.
