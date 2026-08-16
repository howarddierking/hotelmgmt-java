# ADR-0002: Dynamic Consistency Boundaries instead of aggregates

**Status:** Accepted · **Date:** 2026-08-15

## Context

Classic DDD event sourcing requires every command to target exactly one aggregate, and the
aggregate is the unit of both consistency and loading. That constraint bites hard in a hotel.

Consider the ordinary act of taking a reservation. It must be consistent with respect to:

- the room's availability over the requested dates,
- the guest's standing (blacklisted? unpaid balance?),
- the property's overbooking policy for that date range.

Those facts belong to three different things. With aggregates, the options are all bad:

- **One big aggregate** (`Property`) containing every room and reservation. Consistency is
  correct, but every reservation in the hotel now serialises against every other one, and the
  aggregate's event stream grows without bound.
- **Several aggregates plus a saga** for cross-aggregate rules. Consistency becomes eventual,
  so double-booking becomes possible and must be compensated after the fact — a refund and an
  apology instead of a rejection.
- **Reservation as an aggregate** with a read model consulted for availability. The check is
  against stale data, so it is a race, not a rule.

The aggregate boundary is fixed at design time, but the facts a decision depends on differ
per decision.

## Decision

Use **Dynamic Consistency Boundaries**. Events carry `@EventTag`s; each command handler
declares, via `@EventCriteriaBuilder`, exactly which tagged events its decision depends on.
Axon sources only those events, and appends the resulting events under a condition asserting
that nothing else matching that boundary was written in the meantime.

The boundary is therefore chosen per operation, not per entity.

The reference slice demonstrates the smallest interesting case — see
`RegisterRoomCommandHandler`. Registering a room must be globally unique on room number, a
rule with no natural aggregate at all. The boundary is "events tagged with this room number",
so two attempts to claim `101` contend, and claiming `101` and `102` never do.

## Consequences

- **Requires Axon Framework 5 and a DCB-capable event store.** Axon Server must run with
  `AXONIQ_AXONSERVER_STANDALONE_DCB=true`; see
  [ADR-0004](0004-axon-server-event-store.md).
- **Tag design becomes the central modelling activity.** Tags are the index the whole system
  queries by. `HotelTags` is the single source of tag keys precisely because a mistyped key
  produces an empty boundary — the decision still runs, just blind. That is the failure mode
  to guard against.
- **Boundaries must be kept narrow.** Every extra tag or event type in a criteria builder adds
  replay cost per command and creates contention with slices that had no business conflicting.
- **Uniqueness constraints become natural.** The set-validation problem that aggregates handle
  badly is a normal DCB query.
- **Less prior art.** Aggregates have twenty years of accumulated guidance; DCB has far less.
  Expect to reason from first principles more often.

## Alternatives considered

- **Aggregates with sagas for cross-entity rules.** The mainstream approach, and the one DCB
  exists to replace. Rejected because eventual consistency on a booking rule means
  compensating a double-booking rather than preventing it.
- **A single coarse aggregate per property.** Correct but serialises the hotel.
