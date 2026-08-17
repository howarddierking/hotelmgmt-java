# Adding a slice

This is the recipe for turning one box on an event model into working code. It is written to
be followed mechanically — the scaffolding exists so that adding a feature is a routine act,
not an architectural one.

The `register` slice is the worked example throughout. Every file referenced is real and can be
copied.

**One slice, one directory, named for the slice.** `hotel-core` is a flat list — `register/`,
and whatever comes next — with no grouping by entity and no `write/` `read/` sub-layers. [ADR-0010](adr/0010-module-boundaries.md) explains why; the short version
is that under DCB a slice is not "part of" any entity, so filing it under one would assert a
relationship the model does not have.

---

## Before you start: read the boundary off the model

For a **command** on the event model, ask one question:

> **What must be true for this decision to be correct, and which past events tell me that?**

The answer is the Dynamic Consistency Boundary. It is not "which entity does this belong to" —
that is the aggregate question, and DCB exists so you do not have to answer it.

Worked examples:

| Command | The decision depends on | Boundary (tags) |
|---|---|---|
| `Register` | Has this email already been registered? | `email` |
| `MakeReservation` | Is the room free on those dates? Is the guest in good standing? | `roomId` + `email` |
| `CheckIn` | Does a confirmed reservation exist? Is the room clean? | `reservationId` + `roomId` |
| `PostCharge` | Is the folio still open? | `folioId` |

`Register` needs exactly one fact, so its boundary is one tag. `MakeReservation` and `CheckIn`
span **two** each, and that is the point — with aggregates, one of those facts would have to be
checked against a stale read model.

**Keep the boundary as narrow as the decision allows.** Every extra tag or event type costs
replay time on every command and creates contention with slices that had no business
conflicting.

---

## A write slice

Five files in one new directory: `hotel-core/src/main/java/com/hotel/core/<slicename>/`.

### 1. The event — in `com.hotel.core.events`

Events are the one thing slices share, so they live in their own package rather than inside
whichever slice happens to write them first. Everything else you are about to write stays
private to the slice.

```java
@Event(namespace = Registered.NAMESPACE, name = Registered.NAME)
public record Registered(
        String name,
        @EventTag(key = HotelTags.EMAIL) String email
) {
    public static final String NAMESPACE = "hotel";
    public static final String NAME = "Registered";
    public static final QualifiedName TYPE = new QualifiedName(NAMESPACE, NAME);
}
```

**`@Event` is mandatory, and the most dangerous thing to forget.** It pins the name the event
is stored under. Axon's default resolver derives that name from the fully qualified class name,
which makes your Java package part of the event store's permanent contract — move the class and
`EventCriteria` stops matching events already written. The boundary comes back **empty**, the
decision still runs, and it runs blind: a uniqueness rule simply starts saying yes. Nothing
throws and no existing test fails.

This is not hypothetical. It happened here when the slices were flattened out of their original
`room/` grouping, and a duplicate room number went straight through. Add a case to
`EventNamingTest` for every event you add — that test is the only warning you get.

**Tag every component another slice might need to select on** — and only those. Here `email`
is tagged and `name` is not, because only the email identifies which guest this is. Adding a tag
later does not retroactively tag events already written, so an untagged field is invisible to
future boundaries; under-tagging requires an event-store migration to fix, while an extra tag
merely costs a little index.

Add new keys to `shared/HotelTags.java` — never a string literal. A typo in a tag key produces
an *empty* boundary, which means the decision still runs, just blind. That is the failure mode
to fear.

### 2. The boundary identity

```java
public record EmailAddress(String value) { … }
```

This is the identity of *the boundary*, not of an entity. `Register` decides whether an email
address is still free, so the boundary is the address. A slice spanning two tags takes a record
with two components — see `SubscriptionId` in AxonIQ's university demo.

### 3. The command

```java
public record Register(String name, String email) {

    @TargetEntityId
    private EmailAddress targetEmail() {
        return new EmailAddress(email);
    }
}
```

`@TargetEntityId` tells Axon which boundary to source. Deriving it in a method (rather than
carrying it as a field) keeps the caller thinking in domain terms.

### 4. The command handler — the heart of the slice

See `RegisterCommandHandler` in full. The shape is always the same three parts:

```java
class RegisterCommandHandler {

    // (1) thin: source, decide, append. No logic here.
    @CommandHandler
    void handle(Register command, @InjectEntity @Nullable State state, EventAppender events) {
        events.append(decide(command, state));
    }

    // (2) pure: the business rules. No framework types — trivially unit-testable.
    private List<Registered> decide(Register command, @Nullable State state) {
        if (state != null && state.registered) {
            throw new GuestAlreadyRegistered();
        }
        return List.of(new Registered(…));
    }

    // (3) the boundary: what it depends on, and how events fold into it.
    @EventSourcedEntity
    static final class State {
        private boolean registered;

        @EntityCreator private State() {}

        @EventSourcingHandler private void evolve(Registered event) { registered = true; }

        @EventCriteriaBuilder
        private static EventCriteria resolveCriteria(EmailAddress email) {
            return EventCriteria
                    .havingTags(Tag.of(HotelTags.EMAIL, email.value()))
                    .andBeingOneOfTypes(Registered.TYPE);   // never class.getName()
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
- **`State` holds only what `decide` reads.** Here that is a single boolean — not a model of a
  guest. It is a projection built for one decision, and two slices folding the same event
  differently is correct, not duplication.
- **For a boundary that is a single tag equal to the entity id**, the shorthand
  `@EventSourcedEntity(tagKey = HotelTags.EMAIL)` replaces the criteria builder. Use the
  explicit builder as soon as more than one tag or a restricted event-type set is involved —
  and use `EventCriteria.either(...)` to combine several tag groups.

### 5. Registration

```java
public final class RegisterConfiguration {
    public static EventSourcingConfigurer configure(EventSourcingConfigurer configurer) {
        var entity = EventSourcedEntityModule
                .autodetected(EmailAddress.class, RegisterCommandHandler.State.class);
        var commandHandling = CommandHandlingModule
                .named("Register")
                .commandHandlers()
                .autodetectedCommandHandlingComponent(c -> new RegisterCommandHandler());
        return configurer.registerEntity(entity).registerCommandHandlingModule(commandHandling);
    }
}
```

Then add one line to `HotelDomainConfiguration`. That is the only existing file you touch.

### 6. The test

`RegisterTest` is the template. In-memory event store, no Docker, milliseconds to run — and it
transcribes the event model's given/when/then almost line for line:

```java
fixture.given()
       .event(new Registered("Ada Lovelace", "ada@example.com"))
       .when()
       .command(new Register("Ada Lovelace", "ada@example.com"))
       .then()
       .exceptionSatisfies(e -> assertThat(e)
               .hasMessageContaining("A guest cannot be registered more than once"));
```

Test through events and commands only, never against `State`, so changing how state is folded
never breaks the test.

**Always write the case that proves the boundary is narrow enough** — that registering a
*different* email succeeds while the first is taken. Without it, an over-wide boundary passes
every test you have and only shows up as contention in production.

---

## A read slice

There is **no read slice in the tree yet** — `register` is write-only. The shape below is what
to create; commit `b190217` has a complete worked one (`roominventory`) if a concrete example is
easier to copy.

Five pieces in its own slice directory, `hotel-core/.../<slicename>/`, plus one adapter and one
migration. Taking a guest directory as the example:

1. **`GuestView`** — a record shaped for the query, freely denormalised.
2. **`GuestViewRepository`** — the *port*. The domain says what it needs, not how.
3. **`GuestDirectoryProjection`** — `@EventHandler` methods writing through the port.
4. **`FindAllGuests` / `FindGuestByEmail`** — query records with nested `Result` types.
5. **`GuestDirectoryConfiguration`** — a `PooledStreamingEventProcessorModule` plus a
   `QueryHandlingModule`.

Then, outside the domain:

6. **`JdbcGuestViewRepository`** in `hotel-persistence`, in a package named for the same slice,
   registered in `PersistenceConfiguration`.
7. **A Flyway migration** in `hotel-persistence/src/main/resources/db/migration/`.

Two rules:

- **Projections must be idempotent.** At-least-once delivery and replays both re-apply events,
  so write upserts (`ON CONFLICT … DO UPDATE`), never blind inserts.
- **The processor name is permanent.** It is the key the tracking token is stored under.
  Renaming it silently restarts the projection from the beginning of the stream.

Choose the sequencing policy deliberately:

```java
@SequencingPolicy(type = PropertySequencingPolicy.class, parameters = {"email"})
```

Events for one guest stay ordered; different guests project in parallel. `SequentialPolicy` is
always correct but serialises the whole processor.

---

## An automation slice

A stateless `@EventHandler` that reacts to an event by sending a command or calling a service —
"when a guest registers, send a welcome email". Same registration shape as a
projection: its own `PooledStreamingEventProcessorModule` with its own tracking token, so a
misbehaving automation cannot stall a read model.

---

## Exposing it over HTTP

In `hotel-api/src/main/java/com/hotel/api/<resource>/`. Note this is the one place grouped by
HTTP *resource* rather than by slice: `/api/registrations` is a resource in REST's model, and
splitting a resource's handlers across files to mirror slices would fight the protocol rather
than the domain. The domain-side independence is already secured in `hotel-core`.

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
- [ ] New events carry `@Event(namespace, name)` and a case in `EventNamingTest`
- [ ] Criteria reference `SomeEvent.TYPE`, never `SomeEvent.class.getName()`
- [ ] `@Nullable` on the injected entity if the boundary may be empty
- [ ] `decide` is pure and free of framework types
- [ ] Slice is one flat directory named for the slice; registered in `HotelDomainConfiguration`
- [ ] Test covers the happy path, the rejection, **and** the non-contending case
- [ ] Projection is idempotent; processor name is final
- [ ] API DTOs are separate types from domain types
- [ ] Domain exceptions carry a stable `code`
