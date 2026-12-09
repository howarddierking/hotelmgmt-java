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
| `book_room` | Command | Books a room for a registered guest, prices the stay and holds 75% of it on their card |
| `view_room_inventory` | View | Lists every room on the Room Management screen, so a duplicate is easy to spot |
| `extend_booking_window` | Translation | Turns the weekly Week Elapsed clock tick into a 180-day booking window |
| `track_booking_window` | View | Holds the current booking window |
| `track_availability_horizon` | View | Holds how far each room's availability has been seeded |
| `roll_availability` | Automation | Rolls every room that is behind the window, seeding its nights for booking |
| `check_in` | Command | Checks a guest in with their booking id and email, on a night of their stay, once the room is clean |
| `view_booking_lookup` | View | Finds a booking's room, so the Check-in Screen can fill it in |
| `check_out` | Command | Checks a guest out; nights they don't use become bookable again |
| `view_cleaning_schedule` | View | The Maintenance UI's list of rooms to clean, by checkout date |
| `ready_room` | Command | Marks a room clean once its guest has left |
| `hotel_proximity_translator` | Translation | Turns guests' phone positions (Kafka) into left / arrived at the hotel |
| `track_guest_presence` | View | Which checked-in guests are on the grounds, and when each must be out by |
| `check_out_automation` | Automation | Checks out a guest who has left the hotel after their checkout time |
| `track_folio` | View | Each booking's charges, from booking through settlement and sending |
| `settle_folio` | Automation | Captures the hold and charges any balance after checkout |
| `send_folio` | Automation | Emails the settled folio to the guest |
| `view_sales_report` | View | Revenue, settled bookings and average booking value |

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
| Redpanda Console | <http://localhost:8085> | browse integration topics; post test guest positions to `hotel.position-updated.v1` |
| PostgreSQL | `localhost:5432` | `hotel` / `hotel` / `hotel` |

### Starting over with empty stores

When the shape of a stored event changes, the old events no longer read as the new shape. Locally,
the simplest fix is to wipe the stores and start again. Stop the application and the UI first.

```bash
# Removes the containers and every volume: events, read models, broker data
docker compose -f local/docker-compose.yml down -v

# Brings the stack back up empty
docker compose -f local/docker-compose.yml up -d

# Runs the application. Its log should say "Created topic hotel.position-updated.v1"
# and "4 automation sweeps every PT5S".
./gradlew :hotel-app:run

# In another terminal
cd ui && bun run dev
```

Flyway recreates the read-model tables on startup, and the weekly clock seeds the booking window
straight away, so a new room is bookable within one sweep (5 seconds).

### Walkthrough: a stay from booking to sales report

This runs every slice once, through the UI at <http://localhost:5173>. The gateways are
simulators (see `hotel-integration/gateways`): watch the application's log for lines starting
`[simulated payment gateway]` and `[simulated email gateway]`, and the Aspire Dashboard for one
trace per slice.

1. **Room Management:** add a room, for example 101, floor 1, `double`, capacity 2, nightly rate
   180. It appears in the inventory.
2. **Register** a guest.
3. **Booking:** search from today to tomorrow, then book the room with your email and card
   `4242 4242 4242 4242` (any future expiry such as `12/30`, any CVC). The screen shows the booking
   id. The log shows the hold: 75% of the stay.
4. Book another stay with card `4000 0000 0000 0002`. It is refused as card-declined (402).
5. **Check-in:** paste the booking id and your email. The room number fills itself in from Booking
   Lookup.
6. **Check-out:** the same booking id and email. Within one sweep, the Folio Settler captures the
   hold and charges any balance, and the Folio Mailer logs the folio email.
7. **Sales Report:** shows the stay's revenue.
8. **Maintenance:** the room is Needs cleaning. Enter a name and mark it clean. A room is not
   ready for the next guest's check-in until then.
9. **A failed settlement:** book with card `4000 0000 0000 9995`, check in and check out. The
   capture is declined, the folio is recorded as Settlement failed, no email is sent, and the
   Sales Report doesn't change.
10. **Guest positions:** with a guest checked in, open the Redpanda Console at
    <http://localhost:8085>, go to the topic `hotel.position-updated.v1` and produce a record keyed
    by the guest's email with this value:

    ```json
    {"email":"ada@example.com","latitude":47.7,"longitude":-122.4,"timestamp":"2026-12-09T03:00:00Z"}
    ```

    That is off the hotel's grounds, so a Hotel Proximity Translator trace records Guest Left
    Hotel. Produce it again with `"latitude":47.6205,"longitude":-122.349` and it records Guest
    Arrived At Hotel. A repeated position changes nothing.

The Check-out Automation checks out a guest who is off the grounds after 11:00 on their checkout
day. A booking can't start in the past, so seeing it live takes a stay that ends tomorrow and a
departure posted after 11:00 that day. Its slice tests cover it.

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
