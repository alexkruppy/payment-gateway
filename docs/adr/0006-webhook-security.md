# 6. Secure and idempotent PSP webhooks

Date: 2026-08-16

## Status

Accepted

## Context

Async PSPs (and the `ASYNC_WEBHOOK` mock behavior) report authorization /
capture results by POSTing a webhook to the gateway. Two problems must be
solved:

1. **Authenticity** — anyone could POST a forged "payment authorized" and
   release funds. The gateway must verify the webhook really comes from the
   configured PSP.
2. **At-least-once delivery** — PSPs re-deliver webhooks on network hiccups.
   Re-processing an `authorize` result on an already-authorized payment must
   be a no-op, not an error.

## Decision

1. **HMAC-SHA256 signature** — `WebhookVerifier` recomputes the HMAC of the
   raw request body using the PSP's `webhook-secret` and compares it to the
   `X-Signature` header with `MessageDigest.isEqual` (constant-time). The
   controller reads the body as `byte[]` and returns `401` on mismatch, so no
   parsing ever happens on an unauthenticated payload.

2. **Idempotent application** — `ApplyPspResultService` loads the aggregate,
   transitions it, and publishes the resulting domain event. `PaymentIntent`
   guards every transition (`authorize` only from `CREATED`, `capture` only
   from `AUTHORIZED`, etc.); a re-delivered webhook finds the aggregate in a
   state where the same transition is already done and is treated as a no-op
   (no save, no event). Delivery is therefore safe under at-least-once.

3. **Routing** — `WebhookService` looks up the PSP by `{pspId}` from
   `gateway.psps` (rejecting unknown providers) and applies only the result
   the provider is allowed to report (`AUTHORIZED` → authorize, `CAPTURED` →
   capture, `DECLINED` → fail).

## Consequences

- Forged webhooks are rejected before any state mutation; timing-safe
  comparison avoids signature-timing attacks.
- Redeliveries are idempotent by state-machine design, so no extra
  deduplication table is needed for webhooks (unlike the request path, where
  keys must also detect conflicting payloads).
- Webhook processing is asynchronous w.r.t. the original `create`/`capture`
  call, so `SYNC_APPROVE` and `ASYNC_WEBHOOK` flows coexist.

## Alternatives considered

- **Shared static secret over TLS only** — TLS authenticates the channel, not
  the message; HMAC additionally authenticates the payload and survives
  re-transmission over other channels.
- **Callback token in the URL** — leaks into access logs and proxies.
- **Apply based on a webhook id** — still requires the same state-machine
  guard to be safe; the guard alone is sufficient here.
