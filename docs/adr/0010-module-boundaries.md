# ADR-0010: Module boundaries and vertical slices

**Status:** Accepted · **Date:** 2026-08-15 · **Revised:** 2026-08-16 (flattened the slice layout)

## Context

The brief calls for clean separation between UI, API and core application code. Two different
kinds of structure are needed to deliver that, and they are easy to confuse:

- **Horizontal** separation, between the domain and the technologies that deliver it. This is
  what stops HTTP concerns leaking into business rules.
- **Vertical** separation, between slices. This is what stops a change to reservations from
  requiring a change to housekeeping.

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

### Vertical — a flat list of slices inside `hotel-core`

```
com.hotel.core.
  ├─ events/          facts — the one thing slices share
  ├─ shared/          tag keys, ids, the domain-rule exception base
  ├─ registerroom/    a slice: command + handler + entity + criteria + config
  ├─ roominventory/   a slice: projection + read model + port + queries + config
  └─ …                one directory per slice, flat
```

One directory per slice, named for the slice. A slice owns everything it needs and registers
itself through a `configure(...)` method. Slices communicate **only through events** — never
by calling into each other, never by importing from each other's package.

**No grouping by entity or capability.** This is the structural consequence of
[ADR-0002](0002-dynamic-consistency-boundaries.md). Under DCB a slice is not "part of" a Room
or a Reservation: it selects whatever consistency boundary its own decision needs, and two
slices in the same system may legitimately draw different boundaries over the same events.
Filing slices under an entity asserts an ownership relationship the model does not have — it
is aggregate thinking reappearing as a directory tree, and it makes the structure lie about
how independent the slices actually are.

The tell is where the boundary identity lives. `RoomNumber` — the entity id for the
`registerroom` slice — sits *inside that slice*, because it is that decision's notion of
identity and no one else's. A different room slice would be free to key on `RoomId`, or on a
pair of tags, without negotiating.

**No `write/` `read/` `automation/` sub-layers either.** A slice containing a
`@CommandHandler` is a write slice; one containing a projection is a read slice. The files
already say so, and a slice is small enough to read at a glance — the extra directory level was
ceremony that bought nothing.

## Consequences

- Five Gradle modules instead of one. More build files, in exchange for dependency rules that
  are enforced rather than aspirational.
- **Events are the single shared dependency**, and the one thing every slice may import. That
  is the deliberate coupling point, and putting them in one `events/` package rather than
  inside a slice keeps it visible and countable.
- Adding a slice touches only new files plus one registration line, which is the property that
  makes an event model implementable incrementally.
- `HotelDomainConfiguration` becomes a long flat list as slices accumulate. That is accepted:
  it is an accurate inventory of what the system does, and a shallow tree of aggregates would
  only look tidier by hiding the same count.
- Some duplication across slices is expected and correct. Two slices folding the same event into
  different state is not a DRY violation — they are answering different questions, and merging
  them would re-create the coarse aggregate [ADR-0002](0002-dynamic-consistency-boundaries.md)
  exists to avoid.

## Alternatives considered

- **A single module with package-level layering.** Simpler build; boundaries enforced only by
  code review, which is to say not enforced.
- **A module per capability.** More isolation, but slices in a hotel share too many events for
  the build-file overhead to pay off at this size. Worth revisiting if `hotel-core` becomes
  unwieldy — though the unit to split out would be a set of slices, not an entity.
- **Grouping slices under the entity they mostly concern** (`room/registerroom/`), as AxonIQ's
  university demo does. Rejected: it reads as familiar, but it reintroduces exactly the
  entity-centric decomposition DCB removes, and it forces a false choice for any slice whose
  boundary spans two entities — which, in a hotel, is most of the interesting ones.
