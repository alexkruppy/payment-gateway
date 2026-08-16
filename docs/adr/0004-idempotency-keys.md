# 4. Idempotent API commands via idempotency keys

Date: 2026-08-16

## Status

Accepted

## Context

Payment APIs are called by client systems that retry on timeouts and network
errors. Without idempotency, a retried `POST /payments` would create two
payment intents, and a retried capture would attempt a double capture of the
same authorization.

The naive solution — remembering "the same request came twice" in memory — is
wrong because:

- it is not durable (a restarted gateway forgets every key),
- it is not safe under concurrent retries (two parallel requests can both pass
  the "is this key new?" check).

## Decision

Persist idempotency records in PostgreSQL keyed by the `Idempotency-Key`
header:

- A mutating request computes a **SHA-256 hash of the canonical JSON
  serialization** of its payload and calls `IdempotencyStore.tryReserve(key,
  hash)`.
- `tryReserve` runs `INSERT ... ON CONFLICT DO NOTHING RETURNING ...` inside
  the request transaction. Because it holds the row lock until commit, a
  concurrent request with the same key **blocks** on the unique index and then
  observes the first transaction's stored response — no double execution.
- If the key was already reserved with the **same hash**, the stored response
  is replayed verbatim (200/201 with the original body, idempotent).
- If the key was already reserved with a **different hash**, the request is
  rejected with `422 IdempotencyConflictException` (RFC 7807).
- On success the service stores the serialized response under the key
  (`IdempotencyStore.complete`) in the same transaction.

The same mechanism is used by `ApplyPspResultService`, so webhook
re-deliveries (at-least-once) are safe by construction.

## Consequences

- Retries and concurrent duplicates are handled without double-charging or
  duplicate creation.
- One extra table (`idempotency_records`) and a small serialization cost per
  request.
- The hash must be stable across the lifetime of a key; the payload JSON is
  produced by Jackson from the same command type, so it is.

## Alternatives considered

- **Distributed lock / leader election** — heavyweight and still requires a
  durable record of "already processed".
- **In-memory cache of processed keys** — lost on restart; not safe under
  concurrency.
- **UUID-as-idempotency-key (request-issued payment id)** — simpler, but it
  does not detect a *different* payload reusing the same key and shifts key
  generation to the client.
