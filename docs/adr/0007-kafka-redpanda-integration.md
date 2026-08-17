# ADR-0007: Kafka for integration events, Redpanda locally

**Status:** Accepted · **Date:** 2026-08-15

## Context

A hotel does not run alone. Channel managers, payment providers, revenue-management systems,
loyalty programmes and property-management systems all need to exchange messages with it.

There is an important distinction to hold onto:

- **Domain events** are internal. They are the source of truth, they are shaped by the model,
  and they change as the model is refined.
- **Integration events** are external. They are a published contract other organisations build
  against, and they are expensive to change.

Publishing domain events straight onto a shared broker collapses that distinction, and with it
the ability to refine the model — every internal rename becomes a breaking change for someone
else.

## Decision

Exchange integration messages over **Kafka**, using **Redpanda** locally
(`redpandadata/redpanda`, Kafka-protocol compatible, single binary, no ZooKeeper or KRaft
setup). The application depends only on `org.apache.kafka:kafka-clients` and never on anything
Redpanda-specific, so the local broker can be swapped for managed Kafka, MSK or Redpanda Cloud
without a code change.

`hotel-integration` is an **anti-corruption layer** in both directions:

- **Outbound.** A dedicated streaming event processor per slice translates
  selected domain events into versioned contracts in `contracts/` and publishes them. Its own
  tracking token means the outside world can lag, be replayed, or be switched off without
  touching the read models.
- **Inbound.** External messages become **commands**, never events. The domain remains free to
  refuse them. Nothing from outside is ever written directly into the event store.

Topics are versioned in their names (`hotel.something.v1`). A breaking change means a new topic
published alongside the old one, not an in-place change to a topic others already read.

**Nothing is wired to this today.** The publisher and its Kafka connection are live, but no
event in the current model has been chosen for export — deliberately, since every published
event becomes a contract that is expensive to withdraw, and guest name and email are personal
data. Commit `b190217` has both directions worked through as a reference.

## Consequences

- **Delivery is at-least-once in both directions.** Consumers of the outbound topics must
  tolerate duplicates, and so must this application's inbound consumer.
- **Inbound idempotency comes from the domain, not the transport.** A repeated command that
  trips its own DCB rule — `Register` on an address already taken, say — is refused; the consumer
  treats that refusal as "already applied" and commits the offset. This is deliberate — designing commands to be safely replayable is
  cheaper and more reliable than a deduplication table, and
  [ADR-0002](0002-dynamic-consistency-boundaries.md) already provides the mechanism.
- **Publishing is synchronous within the event handler.** A failed send throws, the token is
  not advanced, and the event is retried. Fire-and-forget would silently drop integration
  events whenever the broker hiccups.
- **Exporting an event creates an obligation.** Only add events to the outbound translator
  when something outside genuinely needs them.
- Two listeners are configured on Redpanda: `internal` (9092) for containers and `external`
  (19092) for the application on the host. Using the wrong one is the usual cause of "connects,
  then times out".

## Alternatives considered

- **An Axon Server–based integration channel.** Would couple external systems to Axon Server
  and to this application's internal event model — precisely the coupling this ADR avoids.
- **Full Apache Kafka locally.** The production target, but heavier to run on a laptop and
  behaviourally equivalent for this purpose.
- **Publishing domain events directly.** Less code today, an unchangeable model tomorrow.
