# Binding: Axon

**How the [logical specification](logical-spec.md) is realised on Java 25, Axon Framework 5 and
Axon Server.**

This document is binding-specific and is rewritten wholesale if the architecture changes. It
does not restate the reasoning behind the requirements it implements — it cites them by id, and
the reasoning lives in `logical-spec.md`. The slice-by-slice recipe is
[adding-a-slice.md](adding-a-slice.md).

This document describes how the pieces fit together. The reasoning behind each technology
choice lives in the [ADRs](adr/); this is the map, not the argument.

---

## 1. The system at a glance

```mermaid
flowchart TB
    subgraph browser["Browser"]
        ui["React SPA<br/><small>ui/</small>"]
    end

    subgraph jvm["hotel-app · one JVM process"]
        api["hotel-api<br/><small>Javalin routes, DTOs</small>"]
        core["hotel-core<br/><small>DCB slices — the domain</small>"]
        persistence["hotel-persistence<br/><small>JDBC adapters, migrations</small>"]
        integration["hotel-integration<br/><small>Kafka ACL</small>"]
    end

    subgraph infra["Local infrastructure · docker compose"]
        axon[("Axon Server<br/><small>event store · DCB</small>")]
        pg[("PostgreSQL<br/><small>read models · tokens</small>")]
        kafka{{"Redpanda<br/><small>integration events</small>"}}
        otel["Aspire Dashboard<br/><small>traces · metrics · logs</small>"]
    end

    ui -->|HTTPS/JSON| api
    api -->|commands & queries| core
    core --> persistence
    core --> integration
    persistence --> pg
    integration <--> kafka
    core <-->|append & source events| axon

    jvm -.->|OTLP| otel
    axon -.->|OTLP| otel
```

Everything inside `hotel-app` is one process. The four inner modules are compile-time
boundaries, not network boundaries — see [ADR-0010](adr/0010-module-boundaries.md).

---

## 2. Module dependencies

```mermaid
flowchart LR
    app["hotel-app<br/><small>composition root</small>"]
    api["hotel-api"]
    integration["hotel-integration"]
    persistence["hotel-persistence"]
    core["hotel-core"]

    app --> api
    app --> integration
    app --> persistence
    api --> core
    integration --> core
    persistence --> core
```

The direction never reverses. `hotel-core` depends on Axon and JSpecify and nothing else — no
HTTP, no Kafka, no JDBC. It declares *ports* for what it needs from the outside
(`IntegrationEventPublisher`, and a repository port per read slice) and `hotel-app` binds
them to adapters.

This is enforced by Gradle's `java-library` plugin, not by convention: a module that leaks an
`implementation` dependency into its public signatures fails the build.

| Module | Owns | Must not know about |
|---|---|---|
| `hotel-core` | Commands, events, entities, projections, queries | HTTP, Kafka, SQL |
| `hotel-persistence` | JDBC adapters, Flyway migrations, `JdbcTokenStore` | HTTP, Kafka |
| `hotel-api` | Javalin routes, wire DTOs, error mapping | SQL, Kafka |
| `hotel-integration` | Kafka producer/consumer, external contracts | HTTP, SQL |
| `hotel-app` | `main`, wiring, observability, configuration | — |
| `hotel-otel-extension` | An extension loaded into the OpenTelemetry agent, not the app: its sampler | Everything else — it runs in the agent's classloader |
| `ui` | React SPA | Anything but the HTTP API |

---

## 3. Vertical slices inside the domain

`hotel-core` is a **flat list of slices** — one directory per slice, named for the slice. This is
[INV-8](logical-spec.md#inv-8--a-slice-is-not-part-of-an-entity) in Java package terms;
[ADR-0010](adr/0010-module-boundaries.md) records the decision.

```
com.hotel.core
├── events/                         facts — the one thing slices share
│   ├── Registered.java             @Event pins the name it is stored under
│   ├── RoomAdded.java
│   ├── AvailabilityRolled.java     written by no slice yet; read by one
│   ├── RoomBooked.java             written by book_room; read by view_room_availability
│   └── CheckedOut.java             written by no slice yet; read by book_room
├── shared/                         cross-cutting domain vocabulary
│   ├── HotelTags.java              every event tag key, in one place
│   ├── Require.java                the command-totality guards
│   ├── DomainRuleViolatedException base type for "the business said no"
│   └── RuleViolation.java          what survives the trip back across the command or query bus
├── register/                       ← a write slice
│   ├── Register.java                  the command
│   ├── RegisterCommandHandler         handler + @EventSourcedEntity + criteria
│   ├── EmailAddress.java              the boundary's identity
│   ├── GuestAlreadyRegistered         the rule it can refuse with
│   └── RegisterConfiguration          registers itself
├── addroom/                        ← a write slice
├── bookroom/                       ← a write slice whose boundary has two branches
├── viewroomavailability/           ← a read slice
│   ├── RoomAvailability.java          the read model's row
│   ├── RoomAvailabilityRepository     the port — what the domain needs from storage
│   ├── RoomAvailabilityProjection     @EventHandler methods writing through the port
│   ├── FindAvailableRooms.java        the query, with its nested Result
│   ├── AvailableRoom.java             what the query answers with
│   ├── RoomAvailabilityQueryHandler   the rule the query turns on
│   └── ViewRoomAvailabilityConfiguration
├── viewroominventory/              ← a read slice, the same shape
├── extendbookingwindow/            ← a translation: Week Elapsed → Extend Booking Window
├── trackbookingwindow/             ← a read slice with no screen; the Maintainer reads it
├── trackavailabilityhorizon/       ← likewise
├── rollavailability/               ← an automation: the Availability Maintainer and its command
├── checkin/                        ← a write slice with two branches, and the first to ask what day it is
└── HotelDomainConfiguration        one line per slice, flat
```

**There is deliberately no grouping by entity or capability.** Under DCB a slice is not "part
of" a Guest or a Room: it selects whatever consistency boundary its own decision needs, and
different slices in the same system legitimately draw different boundaries over the same events.
Filing slices under an entity would assert an ownership relationship the model does not have —
it is aggregate thinking reappearing as a directory tree. Note that `EmailAddress`, the boundary
identity for `register`, lives *inside that slice*, because it is that decision's notion of
identity and nothing else's.

Nesting `write/` and `read/` inside that was a second layer of ceremony: a slice containing a
`@CommandHandler` is a write slice, and one containing a projection is a read slice. The files
already say so — `viewroomavailability/` above sits beside `register/` as a peer, not underneath
it, and neither knows the other exists.

**A read slice's port lives in the slice, its adapter in `hotel-persistence`.** The domain
declares `RoomAvailabilityRepository` — what it needs from storage — and the composition root
binds it to a JDBC adapter in a package named for the same slice. That is what lets the slice's
tests run against an in-memory implementation with no database, and it is why the rule a query
turns on can live in the domain instead of in SQL.

Slices communicate **only through events**. One slice never calls into another, never imports
from another's package. Adding a feature means adding one directory and one line in
`HotelDomainConfiguration` — never editing an existing slice.

---

## 4. Dynamic Consistency Boundaries — the core idea

In classic event sourcing, an aggregate is both the unit of loading and the unit of
consistency, fixed at design time. DCB decouples them: **each command handler declares the set
of events its decision depends on**, and that set is the consistency boundary for that
operation.

Mechanically, three annotations:

| Annotation | Where | Purpose |
|---|---|---|
| `@Event` | The event record | Pins the name it is **stored** under, independent of the Java package |
| `@EventTag` | Event record components | Indexes the event under `key → value` |
| `@EventSourcedEntity` | The handler's nested `State` | Marks state rebuilt from events |
| `@EventCriteriaBuilder` | A static method on `State` | Declares *which* tagged events form the boundary |

The `register` slice shows the smallest useful case — enforcing that an email address is
registered at most once across the whole hotel, a rule with no natural aggregate:

```java
@EventCriteriaBuilder
private static EventCriteria resolveCriteria(EmailAddress email) {
    return EventCriteria
            .havingTags(Tag.of(HotelTags.EMAIL, email.value()))
            .andBeingOneOfTypes(Registered.TYPE);
}
```

Axon sources only events matching that criteria, folds them into `State`, runs the decision,
and appends the new event **under a condition asserting nothing else matched that boundary
meanwhile**. So two concurrent attempts to register `ada@example.com` contend and one loses,
while registering `ada@example.com` and `grace@example.com` never contend at all.

### How this binding discharges the invariants

| Requirement | Mechanism here |
|---|---|
| [INV-1](logical-spec.md#inv-1--stored-event-names-are-permanent-and-language-independent) | `@Event(namespace, name)` on every event record; criteria reference `SomeEvent.TYPE`, never `class.getName()`. `EventNamingTest` is the test the invariant requires. |
| [INV-2](logical-spec.md#inv-2--commands-are-total) | `Require.text` / `Require.present` in each command's compact constructor — see §5. |
| [INV-3](logical-spec.md#inv-3--a-consistency-boundary-is-as-narrow-as-the-decision-requires) | The `@EventCriteriaBuilder` method, kept to the minimum tags and event types. |
| [INV-4](logical-spec.md#inv-4--selectable-fields-are-tagged-and-tag-keys-are-declared-vocabulary) | `@EventTag` on selectable components; keys declared in `HotelTags`, never inline. |
| [INV-5](logical-spec.md#inv-5--refused-rules-carry-stable-transport-independent-codes) | `DomainRuleViolatedException` + `RuleViolation`, thrown from command and query handlers alike — see §5 for why the base type matters over gRPC. Codes are the model's error codes verbatim. |
| [INV-6](logical-spec.md#inv-6--events-are-the-system-of-record-everything-else-is-derived) | Axon Server holds events; PostgreSQL holds only derived state — see §8. |
| [INV-7](logical-spec.md#inv-7--model-elements-are-observable-under-their-model-names) | `OpenTelemetrySpanFactory` tags every span with `axon.message.type` — see §7. |
| [INV-8](logical-spec.md#inv-8--a-slice-is-not-part-of-an-entity) | `hotel-core` is a flat list of slice directories — see §3. |
| [INV-9](logical-spec.md#inv-9--absence-of-derived-data-is-not-permission) | `RoomAvailabilityQueryHandler` counts the nights a room *has* and compares that to the nights requested, rather than looking for a night it lacks — see §5's read path. |
| [INV-10](logical-spec.md#inv-10--each-execution-of-a-slice-is-one-trace) | `OpenTelemetrySpanFactory` names each trace's root for its slice from `ModelSlice`, and `hotel-otel-extension` drops traces no slice started — see §7. |
| [INV-11](logical-spec.md#inv-11--an-external-effect-made-during-a-decision-does-not-outlive-a-failed-append) | Book Room takes the `ProcessingContext` and, once the hold is approved, registers `context.onError(...)` to void it, so a failed append releases the hold. Send Folio passes the booking id as the Email Gateway's idempotency key. **Settle Folio does not discharge it yet**: see [model-questions.md](model-questions.md). |

Two Axon-specific traps that no invariant predicts:

- **`@Nullable` on the injected entity is load-bearing.** It tells Axon that an empty boundary
  is normal rather than an error. Without it, "no events yet" throws
  `EntityNotFoundException` — and for a creation slice that is the normal case.
- **Axon's default name resolver derives event names from the Java class**, which is exactly the
  contract INV-1 forbids. `@Event` is not optional decoration here; it is what makes this binding
  compliant.

Both share the shape INV-4 warns about: a broken boundary does not throw, it comes back
**empty**, and an empty boundary is indistinguishable from "nothing has happened yet".

**A lost race is retried once.** When another writer appends to a boundary after a command read
it, the event store rejects the append (`AppendEventsTransactionRejectedException`, from the
in-memory store and Axon Server alike). That isn't the model's answer, so `ConflictRetry`
registers a `RetryScheduler`, which Axon applies to the command bus, and the command is decided
again straight away on the current facts. The loser of two Book Rooms then refuses with
`room-unavailable`, as the model says. Only that rejection is retried, and only once: a second
conflict fails as a 500. The first attempt's external effects are already undone by then
(INV-11). The slice tests' fixture applies the same retry.

A refusal decided by a service, such as `card-declined`, carries `DecidedFrom.SERVICE` and maps to
**402**. A service's refusal is neither the request's fault (422) nor history's (409).

Two conventions the first multi-branch slice, `book_room`, settled:

- **A boundary with several `reads` clauses is one `EventCriteria.either(...)`**, one branch per
  clause, keyed by a small record holding every value the branches select on
  (`BookingBoundary(roomNumber, email)`). The append condition then covers every branch, so a
  concurrent write to any of them fails one of the writers.
- **Values the system assigns are injected, not reached for.** `bookingId` and `bookedAt` come
  from a `Supplier<UUID>` and a `Clock` handed to the handler by its configuration, so `decide`
  stays deterministic and a slice test can fix both. There is one clock: `hotel-app` builds it in
  the hotel's time zone (`HOTEL_TIMEZONE`) and passes it to `HotelDomainConfiguration` and to the
  schedule. Timestamps are instants and don't depend on the zone, but "today" does. Check-in reads
  today's date from that clock, so a stay's first night starts at the hotel's midnight, not the
  server's. The model states "today" in tests with a `clock["Today"]` given, which becomes the
  fixture's fixed clock. A handler returns such a value when the
  caller has no other way to learn it, as `Book Room` returns the `bookingId`.

---

## 5. How a write flows

```mermaid
sequenceDiagram
    autonumber
    participant UI as React SPA
    participant API as hotel-api
    participant CB as CommandBus
    participant H as RegisterCommandHandler
    participant ES as Axon Server

    UI->>API: POST /api/registrations
    API->>CB: Register command
    CB->>H: handle(command, @InjectEntity State)
    H->>ES: source events matching the DCB criteria
    ES-->>H: matching events (usually none)
    Note over H: decide() — pure business rules
    H->>ES: append Registered<br/>+ condition on the same boundary
    ES-->>API: success
    API-->>UI: 201 Created
```

Every step above is synchronous: the write returns once the event is durable.

**A read slice adds an asynchronous tail** — see the read path below. Two consequences follow
from it, and they are permanent:

- **Reads become eventually consistent.** Re-reading immediately after a write is not
  guaranteed to show it. The UI has to be honest about that rather than paper over it.
- **A stalled projection stops read models updating but never blocks writes**, because it has
  its own token and its own processor.

**Two things are already true of the write path:**

- **If the append's condition fails**, Axon retries or surfaces a conflict. A refused domain
  rule surfaces as a `DomainRuleViolatedException` carrying the model's error code —
  `guest-already-registered` for the rule above. `hotel-api` maps it by what the refusal was
  decided from: **409 Conflict** when past events refuse the request, as a consistency check
  does, and **422 Unprocessable Content** when the request alone breaks the rule, whatever has
  happened (`room-type-reserved`, `invalid-stay-dates`). `RuleViolation.decidedFrom` carries
  that distinction across the bus.
- **The command bus is a process boundary, even locally.** Steps 2–4 go through Axon Server, so
  a handler's exception comes back with its Java type erased. The rule identity travels in
  Axon's serialisable exception `details` payload instead — which is why
  `DomainRuleViolatedException` extends a framework type rather than `RuntimeException`. Without
  that, every refused business rule would surface as a 500.

### How a read flows

`view_room_availability` is the worked example: two events maintain a read model, and a query
answers from it.

```mermaid
sequenceDiagram
    autonumber
    participant ES as Axon Server
    participant P as PooledStreamingEventProcessor<br/><small>Projection_RoomAvailability</small>
    participant PG as PostgreSQL
    participant UI as React SPA
    participant API as hotel-api
    participant QH as RoomAvailabilityQueryHandler

    ES-->>P: AvailabilityRolled / RoomBooked
    P->>PG: seed nights · trim past · mark unavailable
    P->>PG: advance tracking token

    UI->>API: GET /api/rooms/availability?checkIn=…
    API->>QH: FindAvailableRooms
    QH->>PG: nights in [checkIn, checkOut) for rooms of this type and size
    PG-->>QH: one row per room per night
    Note over QH: count each room's available nights;<br/>offer it only if the count equals<br/>the nights requested
    QH-->>API: FindAvailableRooms.Result
    API-->>UI: 200 OK
```

Steps 1–3 happen on the processor's own thread, milliseconds after the write that produced the
event and entirely independently of steps 4–9.

**Discharging [INV-9](logical-spec.md#inv-9--absence-of-derived-data-is-not-permission).** The
note in step 8 is the whole of it, and getting it backwards is easy: "offer the room unless some
night says it is taken" is the same sentence to a reader and the opposite instruction to a
machine. Availability rows exist only from today through the booking horizon, so under the
backwards phrasing a search for next decade matches every room in the hotel — nothing throws, no
row is missing, and no test fails unless somebody wrote the one where the projection covers only
part of the range. That test is
`ViewRoomAvailabilityTest.doesNotOfferARoomWhoseRowsCoverOnlyPartOfTheStay`.

It also means **the horizon is enforced in exactly one place**. No route validates it, no command
refuses it — a stay beyond the horizon has too few rows to count, and fails identically to one
that straddles the edge.

**Where the rule lives is a decision, not an accident.** The counting is in `hotel-core`, not in
a `HAVING count(*) = ?` clause in the adapter, so the arithmetic that is easiest to invert is
covered by a slice test that runs in milliseconds without Docker. The adapter narrows rows by
night range, room type and capacity; it never decides what the counts mean. The cost is that a
search reads one row per candidate room per night rather than one row per room, which is the
right trade at this size and worth revisiting if it stops being.

**Projections are idempotent by construction, and the two writes differ.** Seeding nights is
`ON CONFLICT DO NOTHING` — never `DO UPDATE` — because a redelivered `AvailabilityRolled` must
leave a night that `RoomBooked` has taken exactly as it found it. Marking a booking is an
`UPDATE`, so a night that was never seeded stays absent rather than becoming a half-populated
row; `RoomBooked` carries no room type or capacity, so there would be nothing to insert anyway.
The adapter opens its own connection rather than joining the unit of work that advances the
token, so a crash between the two re-applies the last batch on restart — which is precisely the
case that idempotence is for.

### Discharging INV-2 — commands are total

[INV-2](logical-spec.md#inv-2--commands-are-total) requires that every declared command field
carries a value, that the guard lives on the type rather than only at the edge, and that a
missing field is reported as a programming error rather than a refused rule. This binding
discharges all three with a compact constructor and `Require`:

```java
public record Register(String name, String email, String password) {

    public Register {
        name = Require.text(name, "name");
        email = Require.text(email, "email");
        password = Require.text(password, "password");
    }
    ...
}
```

Three Java-specific consequences worth stating:

- **`RegistrationRoutes.validate()` is not the gate, it is the good error.** It rejects a blank
  `name` with a 400 and should keep doing so, but it protects one caller on one transport. The
  constructor protects the type.
- **It matches the existing precedent.** `EmailAddress` refuses null-or-blank in its own compact
  constructor; a command is a value in exactly the same sense.
- **`IllegalArgumentException`, never `DomainRuleViolatedException`.** This is the INV-2/INV-5
  separation in Java terms: a null field is a 400 at the edge and a bug anywhere else, and must
  never surface as a 409 or 422. Where the model names a code for a missing field — the Booking
  Screen's `room-type-required` — the edge's 400 carries that code, but the domain still treats
  the field as a programming error, not a refusal.

**One rejection test per command field**, per
[TR-4](logical-spec.md#tr-4--fill-omitted-fields-with-synthetic-values-and-never-assert-on-them):

```java
@Test
void rejectsARegistrationWithNoEmail() {
    assertThatThrownBy(() -> new Register("Ada Lovelace", null, "correct horse battery staple"))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("email");
}
```

A command with *n* fields yields *n* such tests — uniform and mechanical, which is exactly what
a generator should own.

---

## 6. Integration with the outside world

`hotel-integration` is an anti-corruption layer in both directions. It holds three things:

- **The service adapters.** The model calls two services, the Payment Gateway and the Email
  Gateway. Each is a port in `hotel-core/services` and an adapter here, registered as an Axon
  component that the slice's configuration resolves. There are no real services yet, so the
  adapters are in-process simulators. `SimulatedPaymentGateway` decides from the card token, which
  the UI's simulated card fields mint from a test card number: `…0002` is declined at booking, and
  `…9995` is declined at settlement. `SimulatedEmailGateway` logs each email and honours the
  idempotency key. A real gateway is another adapter for the same port.
- **One inbound consumer.** `PositionUpdatedConsumer` reads `hotel.position-updated.v1`
  (contract `PositionUpdatedV1`, keyed by email) and hands each message to
  `PositionUpdatedTranslation`, which sends Hotel Proximity Translator. It creates the topic if
  it's missing, commits offsets by hand after each batch, and skips malformed messages and
  refusals. On any other failure it seeks back and retries after a pause. `hotel-app` starts it
  after the HTTP API and stops it first. Locally, post positions from the Redpanda Console.
- **The publisher.** It is live, but no event in the current model has been chosen for export.

Not publishing anything is a decision rather than an omission. Every event published becomes a contract other
systems depend on and is expensive to withdraw, so events go on a topic when something outside
genuinely needs them. Guest name and email are also personal data, which is worth putting on a
broker deliberately rather than by default.

When slices are added, the rules are:

- **Domain events are never published as-is.** They are translated into versioned contracts in
  `contracts/`, so the model stays free to change without breaking external consumers.
- **External messages become commands, never events.** Nothing from outside is written directly
  into the event store; the domain always gets to say no.
- **Topics are versioned in the name** (`hotel.something.v1`). A breaking change means a new
  topic alongside the old one.
- **Idempotency comes from the domain, not the transport.** Kafka is at-least-once, so
  duplicates are certain. A repeated command that trips its own DCB rule is already idempotent —
  no deduplication table required.

Commit `b190217` has both directions fully worked through, if a concrete example is easier to
copy than this description.

### Translation and Automation: what runs on time

Five slices are started by time rather than by a request, and all are run by `HotelSchedule` in
`hotel-app`. The domain decides what happens; `hotel-app` only decides when.

- **The weekly clock is the source of Week Elapsed** (`extend_booking_window`, a Translation). It
  ticks once at startup, so a new system has a booking window straight away, and then at the start
  of every Monday in the hotel's time zone (`HOTEL_TIMEZONE`, default UTC). A failed tick is retried
  after 30 seconds rather than next Monday. Each tick calls `WeekElapsedTranslation.on`, which
  derives the week's Monday and sends Extend Booking Window. A tick for a week already extended is
  ignored by the domain, so restarting mid-week is harmless. A real external clock would call the
  same method; nothing else changes. Week Elapsed itself is never stored: it is not one of the
  hotel's events.
- **The Availability Maintainer runs as a sweep** (`roll_availability`, an Automation), every
  `AUTOMATION_SWEEP_INTERVAL` (default `PT5S`) from startup. Each sweep reads the Booking Window
  and Availability Horizon read models and sends Roll Availability for every room behind the window.
  It is not triggered by the events that update those read models, because they update
  asynchronously: an event-triggered automation could look before they caught up and miss a room.
  A sweep acts on whatever they hold now, and the next sweep catches anything missed. Roll
  Availability does nothing for a room already seeded that far, so overlapping sweeps are harmless.
  A new room is bookable within one interval.
- **The Maintainer reads the two read models through their repository ports, not the query bus.**
  The model draws those read models into the automation, and the ports are that edge. It also
  keeps idle sweeps out of the traces (INV-10): the port's SQL has no parent span, so the agent
  extension drops it. A sweep that rolls something starts a **Roll Availability** trace for each
  room it rolls.
- **The other three automations are sweeps on the same interval and thread**, each with a static
  `due(...)` that a unit test can call: the **Check-out Automation** reads the Guest Roster and
  sends Check Out Departed Guest for every guest who is away after checkout (11:00 in the hotel's
  zone, the 10:00 checkout plus an hour's grace), the **Folio Settler** sends Settle Folio for every
  folio that is Checked out, and the **Folio Mailer** emails every Settled folio and records it
  with Record Folio Sent. Each command decides again from the events, so a sweep that reads a
  stale read model does nothing wrong; it repeats a no-op. One sweep failing doesn't stop the
  others.

---

## 7. Observability

```mermaid
flowchart LR
    agent["OTel java agent<br/><small>Jetty · JDBC · Kafka · gRPC</small>"]
    sf["OpenTelemetrySpanFactory<br/><small>command · query · event store · processors</small>"]
    g["Global OpenTelemetry"]
    d["Aspire Dashboard<br/><small>:18888</small>"]
    as[("Axon Server")]

    agent --> g
    sf --> g
    g -->|OTLP :4317| d
    as -->|OTLP| d
```

One user action produces spans from both sources, joined into a single trace. Two mechanisms
keep it intact across process and thread boundaries:

- **Message metadata** carries the W3C `traceparent`, so a command dispatched elsewhere resumes
  the caller's trace.
- **`ProcessingContext`** carries the active `SpanScope`, so child spans nest correctly even
  when work moves to another thread. Thread-local context alone would silently reparent spans
  in Axon's async pipeline.

Registering *any* `SpanFactory` component is the entire opt-in — Axon's enhancers then wrap the
buses, event store and processors automatically. See
[ADR-0008](adr/0008-opentelemetry-aspire-dashboard.md).

**Discharging [INV-7](logical-spec.md#inv-7--model-elements-are-observable-under-their-model-names).**
`OpenTelemetrySpanFactory` attaches both halves of the model↔code mapping to every command and
event span:

| Attribute | Carries |
|---|---|
| `axon.message.type` | The model's element name — `hotel.Registered` — pinned by `@Event` per INV-1 |
| `axon.message.payload_type` | This binding's Java class, `com.hotel.core.events.Registered` |
| `axon.message.id` | The message identifier |

The first is the stable join key: it is the same string the model uses, the store stores, and a
reconciliation query would group by. A different binding satisfies INV-7 with different
attribute names — what must not vary is the value.

**Discharging [INV-10](logical-spec.md#inv-10--each-execution-of-a-slice-is-one-trace).** Each
slice's configuration declares a `ModelSlice`: its model id and name, the commands and queries it
handles, and the event processors that run its handlers. `HotelDomainConfiguration.slices()`
lists them, and `OpenTelemetrySpanFactory` uses that list to find each trace's root:

| Slice started by | Root span | Renamed to the slice when |
|---|---|---|
| An HTTP request that dispatches a command or query | the agent's server span | Axon dispatches a message the slice handles |
| Nothing active, e.g. a future automation | the dispatch span itself | it is created |
| An event reaching a projection | Axon's `StreamingEventProcessor.batch` span | Axon attaches the processor's name |

The root is named for the slice (`Book Room`, `View Room Availability`) and carries
`model.slice.id` and `model.slice.name`. Each `EventProcessor.process` span links to the span
that published its event, so a projection's trace leads back to the command that caused it
without being nested in it.

Two things this binding needs that are easy to lose:

- **Only the outermost dispatch renames the root.** Axon dispatches twice for one command
  (`CommandBus.dispatch`, then `CommandBusConnector.dispatch` beneath it). The factory marks
  every context it creates, and a dispatch whose parent carries that mark is left alone.
  Otherwise the bus's own span would be renamed.
- **Dropping traces no slice started happens in the agent, not the application.** The agent owns
  the SDK, so `modules/hotel-otel-extension` is an agent extension that wraps its sampler.
  `hotel-app:run` loads it with `-Dotel.javaagent.extensions`. The extension drops a *root*
  span that is an outgoing call, and a health check. Root outgoing calls are made outside any
  slice: token polling and extension, connection housekeeping, startup SQL, the event store's
  control traffic. The same call made inside a slice has a parent, so it is kept. An event
  processor's token commit after a batch runs outside the batch span, so it is dropped with the
  rest of the housekeeping.

---

## 8. Data ownership — the asymmetry that matters

This is [INV-6](logical-spec.md#inv-6--events-are-the-system-of-record-everything-else-is-derived)
in concrete stores: the event history is authoritative, everything else is rebuildable.

| Store | Holds | If you delete it |
|---|---|---|
| **Axon Server** | Events | **The source of truth is gone.** Unrecoverable. |
| **PostgreSQL** | Tracking tokens and read models | Rebuilt by replaying the event store. |
| **Redpanda** | Integration messages in flight | Republished by resetting the outbound token. |

Postgres is a cache with SQL access. Axon Server is the system of record. Back them up
accordingly.

Each read model is owned by one slice and created by its own migration. `V5__nightly_rate.sql`
adds the nightly rate to the first three tables, and `held_by` to `room_availability`, so that a
check-out frees only the nights its own booking held.

| Table | Slice | Migration | Grain |
|---|---|---|---|
| `room_availability` | `view_room_availability` | `V1__room_availability.sql` | one row per room per night |
| `room_inventory` | `view_room_inventory` | `V2__room_inventory.sql` | one row per room |
| `booking_window` | `track_booking_window` | `V3__booking_window.sql` | a single row |
| `availability_horizon` | `track_availability_horizon` | `V4__availability_horizon.sql` | one row per room |
| `booking_lookup` | `view_booking_lookup` | `V6__booking_lookup.sql` | one row per booking |
| `cleaning_schedule` | `view_cleaning_schedule` | `V7__cleaning_schedule.sql` | one row per booking |
| `guest_roster` | `track_guest_presence` | `V8__guest_roster.sql` | one row per checked-in booking |
| `folio` | `track_folio` | `V9__folio.sql` | one row per booking |
| `sales_settlement` | `view_sales_report` | `V10__sales_report.sql` | one row per settled booking; the report is summed from it |

Dropping any of them costs a replay and nothing else. Axon's tracking-token table sits beside it and is deliberately not under
Flyway's control — Axon owns that DDL and creates it at startup.

**A screen that writes and then reads has to allow for the lag.** The Room Management screen adds
a room and lists the inventory, and the inventory's projection runs a few milliseconds after the
append. So a re-read straight after a successful Add Room can miss the new room. A 201 means the
room exists, so the screen lists it at once and keeps listing it until a re-read of the inventory
includes it. It never shows a room the system has not accepted, and a re-read that arrives early
never makes one disappear.


---

## 9. Where to go next

- [Logical specification](logical-spec.md) — the requirements this binding discharges, and the
  ones any replacement would have to
- [Adding a slice](adding-a-slice.md) — the step-by-step recipe for implementing a feature
  from an event model.
- [ADR index](adr/) — why each technology and pattern was chosen.
