# 2. Use the transactional outbox for domain events and PSP commands

Date: 2026-08-16

## Status

Accepted

## Context

Two kinds of "side effects" must never be lost when a payment intent changes:

1. **Domain events** (e.g. `PaymentIntentCreated`, `PaymentAuthorized`) go to
   Kafka so downstream systems (ledger, notifications) can react.
2. **PSP commands** (e.g. `AuthorizePaymentCommand`, `CapturePaymentCommand`)
   must eventually reach a payment provider, possibly after the HTTP request
   has already returned.

The naive approaches fail:

- Sending to Kafka / calling the PSP inside the request transaction creates a
  dual-write problem: if the DB commits but the external call fails, the
  external action is lost; if the external call succeeds but the transaction
  rolls back, the aggregate never existed.
- A separate "then call the PSP" thread in the request path couples request
  latency to provider availability.

## Decision

Write both domain events and PSP commands to a single `outbox_events` table
**inside the same database transaction** as the aggregate change
(`OutboxWriter` implements both `DomainEventPublisher` and
`PspCommandScheduler` with `Propagation.MANDATORY`). A single scheduled relay
(`OutboxRelay`) polls the table in creation order and dispatches:

- `DOMAIN_EVENT` rows → Kafka (`payment-events` topic),
- `PSP_COMMAND` rows → the configured PSP through `FailoverPspAdapter`
  (with retry + circuit breaker).

Rows are processed strictly in creation order, which preserves the ordering
contract authorize → capture for one payment. On success the row is marked
`published_at`; on transient failure it is retried with backoff until
`max-attempts`, then marked `failed` with `psp_unavailable`.

```
POST /api/v1/payments ──► CreatePaymentIntentService (@Transactional)
                             ├── PaymentIntentRepository.save(intent)
                             ├── OutboxWriter.publish(PaymentIntentCreated)        ── same tx
                             └── OutboxWriter.scheduleAuthorize(AuthorizeCommand)  ── same tx
                                                                                        │
OutboxRelay (@Scheduled) ──► SELECT unpublished ORDER BY id
                                ├── DOMAIN_EVENT ──► KafkaTemplate.send ──► payment-events
                                └── PSP_COMMAND ──► FailoverPspAdapter.execute ──► mock PSP
                                                                                        │
                                   success ──► published_at = now   |   failure ──► retry / failed
```

## Consequences

- Atomicity between aggregate state and side effects is guaranteed by the
  RDBMS; the HTTP response is not coupled to Kafka or PSP availability.
- At-least-once semantics: the relay is inherently at-least-once, so both the
  webhook applier and downstream consumers must be idempotent (ADR-0004).
- Added latency of up to `gateway.outbox.poll-interval` (default 1 s) before
  an event reaches Kafka or a PSP.
- Two extra moving parts: the scheduled relay and the partial index on
  unpublished rows (`V2__create_outbox.sql`).

## Alternatives considered

- **Direct side effects in the request path** — rejected for the dual-write
  problem and latency coupling.
- **Event sourcing** — stronger guarantees but heavier; outbox delivers the
  publish guarantee for this architecture without rewriting persistence.
