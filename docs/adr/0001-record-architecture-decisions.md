# 1. Record architecture decisions

Date: 2026-08-16

## Status

Accepted

## Context

This project is a public portfolio / reference implementation of a payment
gateway. Decisions that shape the architecture (patterns, libraries,
infrastructure) must be recorded so a reader understands *why* something was
built the way it was, not just *what* was built.

## Decision

Every meaningful architectural decision is recorded in this directory as a
MADR-style ADR (this file included). Each ADR describes the context, the
decision, and the consequences.

## Consequences

- The rationale behind non-obvious choices (outbox, idempotency, PSP
  failover, webhook security) is explicit and reviewable.
- Adding an ADR is a small overhead that pays off during code reviews and for
  future maintainers.
