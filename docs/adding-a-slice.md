# Adding a slice

This is the recipe for turning one box on an event model into working code. It is written to
be followed mechanically — the scaffolding exists so that adding a feature is a routine act,
not an architectural one.

The **rooms** capability is the worked example throughout. Every file referenced is real and
can be copied.

---

## Before you start: read the boundary off the model

For a **command** on the event model, ask one question:

> **What must be true for this decision to be correct, and which past events tell me that?**

The answer is the Dynamic Consistency Boundary. It is not "which entity does this belong to" —
that is the aggregate question, and DCB exists so you do not have to answer it.

Worked examples:

| Command | The decision depends on | Boundary (tags) |
|---|---|---|
| `RegisterRoom` | Has this room number already been claimed? | `roomNumber` |
| `MakeReservation` | Is the room free on those dates? Is the guest in good standing? | `roomId` + `guestId` |
| `CheckIn` | Does a confirmed reservation exist? Is the room clean? | `reservationId` + `roomId` |
| `PostCharge` | Is the folio still open? | `folioId` |

Note that `MakeReservation` and `CheckIn` span **two** tags each. That is the point — with
aggregates, one of those facts would have to be checked against a stale read model.

**Keep the boundary as narrow as the decision allows.** Every extra tag or event type costs
replay time on every command and creates contention with slices that had no business
conflicting.

---

## A write slice

Five files in `hotel-core/src/main/java/com/hotel/core/<capability>/write/<feature>/`.

### 1. The event — in `<capability>/events/`

Events live in the capability package, not the slice, because they are the contract *between*
slices.

```java
public record RoomRegistered(
        @EventTag(key = HotelTags.ROOM_ID)     RoomId roomId,
        @EventTag(key = HotelTags.ROOM_NUMBER) String roomNumber,
        RoomType roomType,
        int capacity
) {}
```

**Tag every component another slice might need to select on.** Adding a tag later does not
retroactively tag events already written, so an untagged field is invisible to future
boundaries. Over-tagging is cheap; under-tagging requires an event-store migration.

Add new keys to `shared/HotelTags.java` — never a string literal. A typo in a tag key produces
an *empty* boundary, which means the decision still runs, just blind. That is the failure mode
to fear.

### 2. The boundary identity

```java
public record RoomNumber(String value) { … }
```

This is the identity of *the boundary*, not of an entity. `RegisterRoom` decides whether a
room number is free, so the boundary is the room number. A slice spanning two tags takes a
record with two components — see `SubscriptionId` in AxonIQ's university demo.

### 3. The command

```java
public record RegisterRoom(RoomId roomId, String roomNumber, RoomType roomType, int capacity) {

    @TargetEntityId
    private RoomNumber targetRoomNumber() {
        return new RoomNumber(roomNumber);
    }
}
```

`@TargetEntityId` tells Axon which boundary to source. Deriving it in a method (rather than
carrying it as a field) keeps the caller thinking in domain terms.

### 4. The command handler — the heart of the slice

See `RegisterRoomCommandHandler` in full. The shape is always the same three parts:

```java
class RegisterRoomCommandHandler {

    // (1) thin: source, decide, append. No logic here.
    @CommandHandler
    void handle(RegisterRoom command, @InjectEntity @Nullable State state, EventAppender events) {
        events.append(decide(command, state));
    }

    // (2) pure: the business rules. No framework types — trivially unit-testable.
    private List<RoomRegistered> decide(RegisterRoom command, @Nullable State state) {
        if (state != null && state.registered) {
            throw new RoomNumberAlreadyRegistered(command.roomNumber());
        }
        return List.of(new RoomRegistered(…));
    }

    // (3) the boundary: what it depends on, and how events fold into it.
    @EventSourcedEntity
    static final class State {
        private boolean registered;

        @EntityCreator private State() {}

        @EventSourcingHandler private void evolve(RoomRegistered event) { registered = true; }

        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(RoomNumber roomNumber) {
            return EventCriteria
                    .havingTags(Tag.of(HotelTags.ROOM_NUMBER, roomNumber.value()))
                    .andBeingOneOfTypes(RoomRegistered.class.getName());
        }
    }
}
```

Rejections are thrown as subclasses of `DomainRuleViolatedException`, each with a stable
`code`. Give every rule its own exception and its own code — the code is what clients branch
on, and it is also what survives the trip back across the command bus (see below).

Four things that will bite you if you skip them:

- **`@Nullable` on the injected entity is required** whenever the boundary may be empty.
  Without it, Axon throws `EntityNotFoundException` for a boundary with no events — which for
  a creation slice is the normal case, not an error. (Axon reads this annotation reflectively,
  which is why JSpecify is a runtime dependency, not `compileOnly`.)
- **Domain exceptions must extend `DomainRuleViolatedException`, not `RuntimeException`.**
  Commands are routed through Axon Server, so the exception the API catches has had its Java
  type erased in transit. `DomainRuleViolatedException` carries the rule identity in Axon's
  serialisable `details` payload, which is what survives — that is the only reason a rejected
  rule comes back as a 409 rather than a 500.
- **`State` holds only what `decide` reads.** It is a projection built for one decision, not a
  model of the room. Two slices folding the same event differently is correct, not duplication.
- **For a boundary that is a single tag equal to the entity id**, the shorthand
  `@EventSourcedEntity(tagKey = HotelTags.ROOM_ID)` replaces the criteria builder. Use the
  explicit builder as soon as more than one tag or a restricted event-type set is involved —
  and use `EventCriteria.either(...)` to combine several tag groups.

### 5. Registration

```java
public final class RegisterRoomConfiguration {
    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var entity = EventSourcedEntityModule
                .autodetected(RoomNumber.class, RegisterRoomCommandHandler.State.class);
        var commandHandling = CommandHandlingModule
                .named("RegisterRoom")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new RegisterRoomCommandHandler());
        return configurer.registerEntity(entity).registerCommandHandlingModule(commandHandling);
    }
}
```

Then add one line to `<Capability>ModuleConfiguration` — and, for a brand-new capability, one
line to `HotelDomainConfiguration`.

### 6. The test

`RegisterRoomTest` is the template. In-memory event store, no Docker, milliseconds to run:

```java
fixture.given()
       .event(new RoomRegistered(RoomId.random(), "101", RoomType.KING, 2))
       .when()
       .command(new RegisterRoom(RoomId.random(), "101", RoomType.SUITE, 4))
       .then()
       .exceptionSatisfies(e -> assertThat(e).hasMessageContaining("already registered"));
```

Test through events and commands only, never against `State`. And **always write the negative
case that proves the boundary is narrow enough** — that registering room `102` succeeds while
`101` is taken. Without it, an over-wide boundary passes every test and only shows up as
contention in production.

---

## A read slice

Five pieces in `hotel-core/.../read/<feature>/`, plus one adapter and one migration.

1. **`RoomView`** — a record shaped for the query, freely denormalised.
2. **`RoomViewRepository`** — the *port*. The domain says what it needs, not how.
3. **`RoomsProjection`** — `@EventHandler` methods writing through the port.
4. **`FindAllRooms` / `FindRoomById`** — query records with nested `Result` types.
5. **`RoomsReadConfiguration`** — a `PooledStreamingEventProcessorModule` plus a
   `QueryHandlingModule`.

Then, outside the domain:

6. **`JdbcRoomViewRepository`** in `hotel-persistence`, registered in
   `PersistenceConfiguration`.
7. **A Flyway migration** in `hotel-persistence/src/main/resources/db/migration/`.

Two rules:

- **Projections must be idempotent.** At-least-once delivery and replays both re-apply events,
  so write upserts (`ON CONFLICT … DO UPDATE`), never blind inserts.
- **The processor name is permanent.** It is the key the tracking token is stored under.
  Renaming it silently restarts the projection from the beginning of the stream.

Choose the sequencing policy deliberately:

```java
@SequencingPolicy(type = PropertySequencingPolicy.class, parameters = {"roomId"})
```

Events for one room stay ordered; different rooms project in parallel. `SequentialPolicy` is
always correct but serialises the whole processor.

---

## An automation slice

A stateless `@EventHandler` that reacts to an event by sending a command or calling a service —
"when a guest checks in, schedule a housekeeping visit". Same registration shape as a
projection: its own `PooledStreamingEventProcessorModule` with its own tracking token, so a
misbehaving automation cannot stall a read model.

---

## Exposing it over HTTP

In `hotel-api/src/main/java/com/hotel/api/<capability>/`:

1. **DTOs** — separate records from the domain's commands and queries. The wire contract and
   the model must be free to evolve independently.
2. **Routes** — validate, translate, dispatch via `CommandGateway`/`QueryGateway`, translate
   back. Any business rule appearing here is a rule the domain has lost.
3. One line in `HotelApi.registerRoutes`.

Error mapping is already handled centrally: `BadRequestException` → **400**,
`DomainRuleViolatedException` → **409** with its stable `code`, anything else → **500**. Give
every domain exception a `code` the UI can branch on, and never make the UI parse a message.

---

## Publishing an integration event

Only when something outside genuinely needs it — every exported event becomes a contract that
is expensive to withdraw.

1. A **versioned contract record** in `hotel-integration/contracts/`, distinct from the domain
   event even when the fields currently match.
2. A translator method on the outbound event handler.
3. A topic constant in `IntegrationTopics`, versioned by name.

For inbound: translate to a **command**, never to an event, and make the command safe to
replay — Kafka will deliver duplicates.

---

## Checklist

- [ ] Boundary is as narrow as the decision allows
- [ ] Every selectable field is `@EventTag`-ed; keys come from `HotelTags`
- [ ] `@Nullable` on the injected entity if the boundary may be empty
- [ ] `decide` is pure and free of framework types
- [ ] Slice registered in its capability's module configuration
- [ ] Test covers the happy path, the rejection, **and** the non-contending case
- [ ] Projection is idempotent; processor name is final
- [ ] API DTOs are separate types from domain types
- [ ] Domain exceptions carry a stable `code`
