# ADR-0004: Axon Server as the event store — and its licence

**Status:** Accepted · **Date:** 2026-08-15

## Context

Dynamic Consistency Boundaries ([ADR-0002](0002-dynamic-consistency-boundaries.md)) are not a
pattern the application implements on top of any event store. They require the store itself to
support tag-indexed reads and conditional appends against a tag-based criteria set. Only some
storage engines can do it.

## Decision

Use **Axon Server** as the event store, connected via
`io.axoniq.framework:axon-server-connector`.

Locally it runs from `infra/docker-compose.yml` as `axoniq/axonserver:2026.1.0` with
`AXONIQ_AXONSERVER_STANDALONE_DCB=true`. **That flag is not optional** — without it the server
runs in classic aggregate mode and DCB append conditions do not work.

## Licensing — read this before deploying

The dependency set is deliberately split, and the two halves are licensed differently:

| Artifacts | Licence |
|---|---|
| `org.axonframework:axon-messaging`, `axon-modelling`, `axon-eventsourcing`, `axon-test` | **Apache-2.0** |
| `io.axoniq.framework:axon-server-connector` | **AxonIQ Terms of Service** |

Up to and including Axon Framework 5.0.x the Axon Server connector was published under
`org.axonframework` and was Apache-2.0. From **5.2 onward it moved to the `io.axoniq.framework`
group under the AxonIQ Terms of Service**: free for evaluation, with registration and a
commercial licence required for continued use beyond that.

This was raised and accepted as a deliberate trade-off in favour of the current release. The
consequence is real and belongs in any production planning: <https://www.axoniq.io/pricing>.

The split matters practically as well as legally. The domain in `hotel-core` depends only on
the Apache-2.0 core; the commercially licensed connector is referenced solely by `hotel-app`,
the composition root. Changing event store therefore touches one module.

## Consequences

- Axon Server must be running for the application to start; there is no embedded fallback in
  the default configuration.
- Slice tests are unaffected — they use Axon's in-memory event store and need no server, which
  is why they run in milliseconds.
- Axon Server owns its own data (`axonserver-data`, `axonserver-events` volumes). Deleting
  those volumes deletes the source of truth, not a cache. Postgres, by contrast, is
  disposable.

## Alternatives considered

- **Pin the whole stack to Axon 5.0.5**, where the connector is still Apache-2.0. Viable, and
  worth revisiting if the licence becomes a blocker, but it forgoes three minor releases of
  DCB, tracing and snapshotting work.
- **`io.axoniq.framework:axoniq-postgresql`**, a DCB-capable Postgres engine that would remove
  Axon Server. It carries the same AxonIQ Terms of Service, so it does not change the licensing
  position.
