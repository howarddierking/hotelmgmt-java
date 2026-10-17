# Hotel

An event-sourced hotel management system built on **Axon Framework 5** with **Dynamic
Consistency Boundaries**.

This repository contains the architectural scaffolding plus the slices of the event model
implemented so far:

| Slice | Pattern | What it does |
|---|---|---|
| `register` | Command | Creates a guest account, at most one per email address |
| `add_room` | Command | Puts a room into inventory, at most one per room number |
| `view_room_availability` | View | Answers "which rooms are free for these dates?" from a projection |
| `book_room` | Command | Books a room for a registered guest, unless a live booking overlaps the stay |
| `view_room_inventory` | View | Lists every room on the Room Management screen, so a duplicate is easy to spot |
| `extend_booking_window` | Translation | Turns the weekly Week Elapsed clock tick into a 180-day booking window |
| `track_booking_window` | View | Holds the current booking window |
| `track_availability_horizon` | View | Holds how far each room's availability has been seeded |
| `roll_availability` | Automation | Rolls every room that is behind the window, seeding its nights for booking |
| `check_in` | Command | Checks a guest in with their booking id and email, on a night of their stay |

Further slices are added by following [docs/adding-a-slice.md](docs/adding-a-slice.md); which
slices exist at all is decided in the event model, not here.

---

## Quick start

Requires **JDK 25**, **Docker**, and **bun** (or Node.js) for the UI.

```bash
# 1. Local infrastructure: event store, database, broker, telemetry
docker compose -f local/docker-compose.yml up -d

# 2. Build and test the JVM modules
./gradlew build

# 3. Run the application (starts with the OpenTelemetry agent attached)
./gradlew :hotel-app:run

# 4. In another terminal, the UI
cd ui && bun install && bun run dev
```

Then:

```bash
curl -X POST localhost:7070/api/registrations \
  -H 'Content-Type: application/json' \
  -d '{"name":"Ada Lovelace","email":"ada@example.com"}'
```

Posting the same email a second time returns **409 Conflict** with
`"code":"guest-already-registered"` — that is the Dynamic Consistency Boundary refusing a
duplicate, with no aggregate involved and no contention with any other address.

### What is running where

| | URL | Notes |
|---|---|---|
| UI | <http://localhost:5173> | Vite dev server |
| API | <http://localhost:7070> | Javalin |
| Aspire Dashboard | <http://localhost:18888> | traces, metrics, logs |
| Axon Server | <http://localhost:8024> | event store dashboard |
| Redpanda Console | <http://localhost:8085> | browse integration topics (none published yet) |
| PostgreSQL | `localhost:5432` | `hotel` / `hotel` / `hotel` |

---

## Layout

```
modules/
  hotel-core/          the domain — DCB vertical slices, Axon only
  hotel-persistence/   JDBC read-model adapters, Flyway migrations, token store
  hotel-api/           Javalin routes and wire DTOs
  hotel-integration/   Kafka anti-corruption layer
  hotel-app/           composition root: main, wiring, observability
  hotel-otel-extension/ OpenTelemetry agent extension: keeps only traces a slice started
ui/                    React + TypeScript + Vite
local/                 docker-compose stack for the local inner dev loop
docs/                  architecture, slice guide, ADRs
```

`hotel-core` knows nothing about HTTP, Kafka or SQL. The dependency rules are enforced by the
build, not by convention — see [ADR-0010](docs/adr/0010-module-boundaries.md).

---

## Documentation

- **[Provenance](docs/provenance.md)** — what produced this repo, at what versions, and which
  documents are reusable versus local to this application
- **[Logical specification](docs/logical-spec.md)** — what any implementation of this model must
  satisfy, independent of stack
- **[Binding: Axon](docs/binding-axon.md)** — how it fits together on this stack, with diagrams of the write
  path, integration boundary and observability topology.
- **[Adding a slice](docs/adding-a-slice.md)** — the step-by-step recipe for implementing a
  feature from an event model.

### Decision records

| # | Decision |
|---|---|
| [0001](docs/adr/0001-event-sourcing-with-axon.md) | Event sourcing on Axon Framework 5 |
| [0002](docs/adr/0002-dynamic-consistency-boundaries.md) | Dynamic Consistency Boundaries instead of aggregates |
| [0003](docs/adr/0003-java-25.md) | Java 25 |
| [0004](docs/adr/0004-axon-server-event-store.md) | Axon Server as the event store — **and its licence** |
| [0005](docs/adr/0005-javalin-api.md) | Javalin for the HTTP API |
| [0006](docs/adr/0006-react-vite-ui.md) | React + TypeScript + Vite for the UI |
| [0007](docs/adr/0007-kafka-redpanda-integration.md) | Kafka for integration events, Redpanda locally |
| [0008](docs/adr/0008-opentelemetry-aspire-dashboard.md) | OpenTelemetry, visualised with the Aspire Dashboard |
| [0009](docs/adr/0009-postgres-read-models.md) | PostgreSQL for read models and tracking tokens |
| [0010](docs/adr/0010-module-boundaries.md) | Module boundaries and vertical slices |
| [0011](docs/adr/0011-gradle-build.md) | Gradle with a version catalog |

---

## Licensing note

The Axon Framework **core** (`org.axonframework:axon-messaging`, `-modelling`,
`-eventsourcing`, `-test`) is Apache-2.0.

The **Axon Server connector** (`io.axoniq.framework:axon-server-connector`) is licensed under
the [AxonIQ Terms of Service](https://www.axoniq.io/legal/terms-of-service): free for
evaluation, with registration and a commercial licence required for continued use. It is
referenced only by `hotel-app`. See [ADR-0004](docs/adr/0004-axon-server-event-store.md) before
deploying.

---

## Operational facts worth knowing early

- **Axon Server holds the source of truth.** PostgreSQL holds only derived state — read models
  and tracking tokens — and can be dropped and rebuilt by replaying. Deleting the
  `axonserver-events` volume is not recoverable.
- **Reads are eventually consistent.** A write returns once the event is durable; the
  projection catches up asynchronously.
- **`AXONIQ_AXONSERVER_STANDALONE_DCB=true` is required.** Without it Axon Server runs in
  classic aggregate mode and DCB append conditions do not work.
- **Security is not implemented.** No authentication, authorisation or rate limiting anywhere.
  That has to be designed before this leaves a developer's machine.
