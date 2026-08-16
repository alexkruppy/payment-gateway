# 5. PSP failover, retries and circuit breaking

Date: 2026-08-16

## Status

Accepted

## Context

A gateway routes payments to multiple payment service providers. Providers
fail: timeouts, 5xx responses, connection resets, temporary outages. The
gateway must keep authorizing/capturing when the preferred PSP is down, but
must **not** silently retry a genuinely declined payment on another provider.

## Decision

Three cooperating components (all in `infrastructure/psp`):

1. **`PspClient`** — thin HTTP client (JDK `HttpClient` + Spring `RestClient`)
   with connect/read timeouts and a `PspUnavailableException` for transport
   errors and 5xx responses. A decline (4xx business error) is *not* mapped to
   "unavailable".

2. **`ResilientPspAdapter`** — Resilience4j **circuit breaker** (closed →
   open → half-open, default 10 calls / 50 % failure / 5 s wait) and **retry**
   with initial backoff, wrapping the raw `MockPspAdapter`. Only `PspUnavailableException`
   counts as a failure for both.

3. **`FailoverPspAdapter`** — implements `PspAdapter` and tries PSPs in order,
   putting the requested (`preferredPsp`) provider first. It fails over only
   on `PspUnavailableException`; a `Declined` result is returned immediately —
   the provider answered, so trying another provider would double-answer.

`DefaultPspSelectionPolicy` picks the preferred PSP if it is configured,
otherwise the first configured one; `PspConfig` builds the adapter chain from
`gateway.psps`.

## Consequences

- Transient provider outages are absorbed by retry + failover without
  affecting the payment flow; circuit breaking stops hammering a dead provider.
- Decline semantics are preserved: a card decline is final and never re-routed.
- Extra moving parts and configuration (`gateway.psp-call.*`) per logical PSP;
  only "unavailable" counts as a circuit failure, so configuration must keep
  that mapping honest (5xx/timeout → `PspUnavailableException`).

## Alternatives considered

- **Parallel fan-out to all PSPs** — wastes capacity, doubles authorization
  attempts against the card network, and complicates idempotency.
- **Failover on any error including declines** — would submit the same card
  to several acquirers; unacceptable both financially and for risk.
- **Single PSP, no resilience** — simplest, but the gateway would hard-fail
  whenever the provider blinks.
