# ADR-0001: Event sourcing on Axon Framework 5

**Status:** Accepted · **Date:** 2026-08-15

## Context

A hotel's business is a sequence of things that happened: a room was registered, a
reservation was made, a guest checked in, a charge was posted, a folio was settled. Much of
the operational value — occupancy history, revenue analysis, dispute resolution, audit —
depends on knowing not just the current state but how it was reached and when.

A CRUD model destroys that information by construction: updating a row overwrites the fact
that produced it. Recovering history then means bolting on audit tables, change logs and
temporal columns, each of which is a partial, drifting reconstruction of what event sourcing
gives directly.

## Decision

Model the system as an event-sourced application on **Axon Framework 5**
(`org.axonframework`, Apache-2.0), pinned via `axon-framework-bom` in
`gradle/libs.versions.toml`.

Events are the source of truth. All queryable state is a projection derived from them and is
disposable.

Axon rather than a hand-rolled event store because it supplies, as a coherent whole, the
pieces that are individually tedious and collectively hard to get right: optimistic
concurrency on append, streaming event processors with tracking tokens, replay and reset,
message routing, and — decisively — Dynamic Consistency Boundaries (see
[ADR-0002](0002-dynamic-consistency-boundaries.md)).

## Consequences

- **Every state change must be expressible as an event.** This is a real design constraint,
  and a productive one: it forces the model to name what actually happens in the business.
- **Reads are eventually consistent.** A projection catches up asynchronously after a write.
  The UI and the API contract have to be honest about this rather than paper over it.
- **Events are permanent.** A published event's shape is far harder to change than a database
  column. Event design deserves more care up front than schema design does.
- **Replay is a first-class operation.** A projection can be rebuilt by resetting its token,
  which makes read-model bugs cheap to fix but means projections must be idempotent.

## Alternatives considered

- **CRUD with an audit trail.** Lower ceremony, but the audit trail is derived from the
  update rather than being the update, so it is always incomplete and never authoritative.
- **Event sourcing without a framework.** Full control, but reimplementing tracking tokens,
  segment claiming, replay and consistency-on-append is a large amount of subtle
  infrastructure that is not this project's value.
