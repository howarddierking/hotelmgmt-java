# Architecture

An event-sourced hotel management system built on Axon Framework 5 with **Dynamic Consistency
Boundaries**. This document describes how the pieces fit together. The reasoning behind each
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
| `ui` | React SPA | Anything but the HTTP API |

---

## 3. Vertical slices inside the domain

`hotel-core` is a **flat list of slices**. One directory per slice, named for the slice:

```
com.hotel.core
├── events/                         facts — the one thing slices share
│   └── Registered.java             @Event pins the name it is stored under
├── shared/                         cross-cutting domain vocabulary
│   ├── HotelTags.java              every event tag key, in one place
│   ├── DomainRuleViolatedException base type for "the business said no"
│   └── RuleViolation.java          what survives the trip back across the command bus
├── register/                       ← a slice
│   ├── Register.java                  the command
│   ├── RegisterCommandHandler         handler + @EventSourcedEntity + criteria
│   ├── EmailAddress.java              the boundary's identity
│   ├── GuestAlreadyRegistered         the rule it can refuse with
│   └── RegisterConfiguration          registers itself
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
already say so.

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

### The rules that matter

- **Keep boundaries narrow.** Every extra tag or event type costs replay time on every command
  and creates contention with slices that had no business conflicting.
- **Tag keys live in `HotelTags`.** A mistyped key produces an *empty* boundary — the decision
  still runs, it just runs blind. This is the most dangerous failure mode in a DCB system.
- **`@Nullable` on the injected entity is load-bearing.** It tells Axon that an empty boundary
  is normal rather than an error. Without it, "no events yet" throws
  `EntityNotFoundException`.
- **Event names are pinned with `@Event`, and criteria reference `SomeEvent.TYPE`.** Axon's
  default resolver names events after their Java class, which makes the package part of the
  event store's contract: move the class and criteria silently stop matching what was already
  written. Every failure mode above shares a shape worth internalising — a broken boundary does
  not throw, it comes back **empty**, and an empty boundary is indistinguishable from "nothing
  has happened yet". `EventNamingTest` exists to catch this one.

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

**A read slice adds an asynchronous tail.** Its projection subscribes to the event stream on
its own tracking token and writes to PostgreSQL some milliseconds later; an integration slice
does the same onto Kafka. Neither exists yet — the `register` slice is write-only — but the
moment one is added, two consequences follow:

- **Reads become eventually consistent.** Re-reading immediately after a write is not
  guaranteed to show it. The UI has to be honest about that rather than paper over it.
- **A stalled projection stops read models updating but never blocks writes**, because it has
  its own token and its own processor.

**Two things are already true of the write path:**

- **If the append's condition fails**, Axon retries or surfaces a conflict. A refused domain
  rule surfaces as a `DomainRuleViolatedException`, which `hotel-api` maps to **409 Conflict**
  with a stable machine-readable `code` — `guest.already-registered` for the rule above.
- **The command bus is a process boundary, even locally.** Steps 2–4 go through Axon Server, so
  a handler's exception comes back with its Java type erased. The rule identity travels in
  Axon's serialisable exception `details` payload instead — which is why
  `DomainRuleViolatedException` extends a framework type rather than `RuntimeException`. Without
  that, every refused business rule would surface as a 500.

---

## 6. Integration with the outside world

`hotel-integration` is an anti-corruption layer in both directions. **Nothing is wired to it
today** — the publisher and its Kafka connection are live, but no event in the current model has
been chosen for export.

That is a decision rather than an omission. Every event published becomes a contract other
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

---

## 8. Data ownership — the asymmetry that matters

| Store | Holds | If you delete it |
|---|---|---|
| **Axon Server** | Events | **The source of truth is gone.** Unrecoverable. |
| **PostgreSQL** | Tracking tokens, and read models once slices add them | Rebuilt by replaying the event store. |
| **Redpanda** | Integration messages in flight | Republished by resetting the outbound token. |

Postgres is a cache with SQL access. Axon Server is the system of record. Back them up
accordingly.

There is one read model today: none. The `register` slice is write-only, so PostgreSQL currently
holds only Axon's tracking-token table.

---

## 9. Where to go next

- [Adding a slice](adding-a-slice.md) — the step-by-step recipe for implementing a feature
  from an event model.
- [ADR index](adr/) — why each technology and pattern was chosen.
