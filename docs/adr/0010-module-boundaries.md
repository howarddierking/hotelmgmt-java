# ADR-0010: Module boundaries and vertical slices

**Status:** Accepted · **Date:** 2026-08-15

## Context

The brief calls for clean separation between UI, API and core application code. Two different
kinds of structure are needed to deliver that, and they are easy to confuse:

- **Horizontal** separation, between the domain and the technologies that deliver it. This is
  what stops HTTP concerns leaking into business rules.
- **Vertical** separation, between capabilities. This is what stops a change to reservations
  from requiring a change to housekeeping.

Classic layering gives the first and actively works against the second: a single feature ends
up smeared across `controllers/`, `services/`, `repositories/` and `entities/`, so every change
touches four packages and no package is about anything in particular.

## Decision

Use **both**: horizontal separation between Gradle modules, vertical separation within the
domain module.

### Horizontal — modules

```
hotel-app  ──▶ hotel-api          ──▶ hotel-core
           ──▶ hotel-integration  ──▶ hotel-core
           ──▶ hotel-persistence  ──▶ hotel-core
```

| Module | Contains | May depend on |
|---|---|---|
| `hotel-core` | The domain: commands, events, entities, projections, queries | Axon + JSpecify only |
| `hotel-persistence` | JDBC adapters, Flyway migrations, token store | `hotel-core` |
| `hotel-api` | Javalin routes and DTOs | `hotel-core` |
| `hotel-integration` | Kafka producer/consumer, external contracts | `hotel-core` |
| `hotel-app` | Composition root: `main`, wiring, observability | all of the above |
| `ui` | React SPA | the HTTP API only |

The rule that matters: **`hotel-core` knows nothing about HTTP, Kafka or JDBC.** It declares
ports (`RoomViewRepository`, `IntegrationEventPublisher`) and the composition root binds them.

This is enforced by Gradle rather than by convention. Modules use `java-library` and
distinguish `api` from `implementation`, so a transitive dependency cannot be used by accident
— a leak fails the build. That is how the earlier version of `HotelApi` was caught returning
`Javalin` from a public method; it now exposes `start()`/`close()` and keeps the server type
private.

### Vertical — slices inside `hotel-core`

```
com.hotel.core.<capability>.
  ├─ events/                    facts, shared across the capability's slices
  ├─ write/<feature>/           command + handler + @EventSourcedEntity + config
  ├─ read/<feature>/            query + handler + projection + repository port + config
  └─ automation/<feature>/      event-driven reactions
```

A slice owns everything it needs and registers itself through a `configure(...)` method. Slices
communicate **only through events** — never by calling into each other. Adding a feature means
adding a directory and one line in the capability's module configuration; it does not mean
editing existing slices.

## Consequences

- Five Gradle modules instead of one. More build files, in exchange for dependency rules that
  are enforced rather than aspirational.
- A capability's events are shared across its slices. That is the deliberate coupling point —
  events are the contract, and keeping them in one `events/` package makes that visible.
- Adding a slice touches only new files plus one registration line, which is the property that
  makes an event model implementable incrementally.
- Some duplication across slices is expected and correct. Two slices folding the same event into
  different state is not a DRY violation — they are answering different questions, and merging
  them would re-create the coarse aggregate [ADR-0002](0002-dynamic-consistency-boundaries.md)
  exists to avoid.

## Alternatives considered

- **A single module with package-level layering.** Simpler build; boundaries enforced only by
  code review, which is to say not enforced.
- **A module per capability.** More isolation, but capabilities in a hotel share too many
  events for the build-file overhead to pay off at this size. Worth revisiting if the domain
  module becomes unwieldy.
