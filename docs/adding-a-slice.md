# Adding a slice

This is the recipe for turning one box on an event model into working code. It is written to
be followed mechanically — the scaffolding exists so that adding a feature is a routine act,
not an architectural one.

`register` is the worked example for a write slice and `view_room_availability` for a read one.
Every file referenced is real and can be copied.

This is the **Axon binding's** mapping document. It turns a slice specification into Java, and
it assumes the rules in [logical-spec.md](logical-spec.md) — in particular
[TR-1](logical-spec.md#tr-1--implement-the-model-as-written): implement the model as written,
and raise gaps against the model rather than resolving them in code. Gaps raised that way are
recorded in [model-questions.md](model-questions.md) until the model answers them.

**One slice, one directory, named for the slice.** `hotel-core` is a flat list — `register/`,
and whatever comes next — with no grouping by entity and no `write/` `read/` sub-layers. [ADR-0010](adr/0010-module-boundaries.md) explains why; the short version
is that under DCB a slice is not "part of" any entity, so filing it under one would assert a
relationship the model does not have.

---

## Before you start: read the boundary off the model

Per [TR-2](logical-spec.md#tr-2--read-the-boundary-off-the-model), ask one question of a
**command**:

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

**Keep the boundary as narrow as the decision allows**
([INV-3](logical-spec.md#inv-3--a-consistency-boundary-is-as-narrow-as-the-decision-requires)).
Every extra tag or event type costs replay time on every command and creates contention with
slices that had no business conflicting.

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

**`@Event` is mandatory, and the most dangerous thing to forget.** It is how this binding
discharges
[INV-1](logical-spec.md#inv-1--stored-event-names-are-permanent-and-language-independent):
Axon's default resolver derives the stored name from the fully qualified class name, which is
exactly the language-coupled contract INV-1 forbids. Move the class and `EventCriteria` stops
matching events already written — the boundary comes back **empty**, the decision still runs,
and it runs blind. Nothing throws and no existing test fails.

This is not hypothetical. It happened here when the slices were flattened out of their original
`room/` grouping, and a duplicate room number went straight through. Add a case to
`EventNamingTest` for every event you add — that test is the only warning you get.

**Tag every component another slice might need to select on** — and only those
([INV-4](logical-spec.md#inv-4--selectable-fields-are-tagged-and-tag-keys-are-declared-vocabulary)).
Here `email` is tagged and `name` is not, because only the email identifies which guest this is.

Add new keys to `shared/HotelTags.java` — never a string literal. That is this binding's
declared vocabulary, and INV-4 explains the failure mode it exists to prevent.

### 2. The boundary identity

```java
public record EmailAddress(String value) { … }
```

This is the identity of *the boundary*, not of an entity. `Register` decides whether an email
address is still free, so the boundary is the address. A slice spanning two tags takes a record
with two components — see `SubscriptionId` in AxonIQ's university demo.

### 3. The command

```java
public record Register(String name, String email, String password) {

    public Register {
        name = Require.text(name, "name");
        email = Require.text(email, "email");
        password = Require.text(password, "password");
    }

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
  rule comes back as a 409 or 422 rather than a 500. Pass the model's error code verbatim, and
  say what the refusal is decided from: `HISTORY` when the boundary's events refuse it,
  `REQUEST` when the command alone breaks the rule.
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
       .command(new Register("Ada Lovelace", "ada@example.com", "correct horse battery staple"))
       .then()
       .exceptionSatisfies(e -> assertThat(e)
               .hasMessageContaining("A guest cannot be registered more than once"));
```

**Model test field lists are partial**
([TR-3](logical-spec.md#tr-3--model-test-field-lists-are-partial)), so transcription fills the
rest ([TR-4](logical-spec.md#tr-4--fill-omitted-fields-with-synthetic-values-and-never-assert-on-them)).
The model declares `Register { name, email, password }` while its first test names only `name`
and `email`, so the generated call supplies the third:

```java
// model:  command["Register"] { name = "Ada Lovelace", email = "ada@example.com" }
.command(new Register("Ada Lovelace", "ada@example.com", "correct horse battery staple"))
//                                                        ^ filled in, not from the model
```

In this codebase that means one synthetic literal per field, reused across the test class, and
never asserted on — TR-4 has the reasoning. The same applies to the `given` and `then` event
blocks, and [TR-5](logical-spec.md#tr-5--the-model-is-the-source-of-truth-for-shape-tests-never-are)
settles any disagreement between a model's declarations and its tests.

Test through events and commands only, never against `State`, so changing how state is folded
never breaks the test.

**Always write the case that proves the boundary is narrow enough** — that registering a
*different* email succeeds while the first is taken. Without it, an over-wide boundary passes
every test you have and only shows up as contention in production.

---

## A read slice

`view_room_availability` is the worked example, and every file below is real. A read slice has no
command, no consistency boundary and nothing to refuse — it folds events into a shape somebody
asks questions of, and the interesting decisions are all about what happens when the fold is
re-run or the shape is incomplete.

Seven pieces: five in the slice directory, `hotel-core/.../<slicename>/`, plus one adapter and one
migration outside it.

### 1. The read model — the row, at the grain the query needs

```java
public record RoomAvailability(
        int roomNumber, LocalDate night, String roomType, int capacity, boolean isAvailable) {}
```

Shaped for how it is read, not how it is written, and freely denormalised: `roomType` and
`capacity` repeat on every night's row because the query filters on them.

**Get the grain from the model, not from intuition.** The model keys this read model on
`(roomNumber, night)` because availability is a property of a room *on a night*. One row per room
with a list of dates in it would answer the same questions and lose the ability to index them.

### 2. The port — what the domain needs from storage

```java
public interface RoomAvailabilityRepository {
    void seedNights(List<RoomAvailability> nights);
    void removeNightsBefore(int roomNumber, LocalDate night);
    void markUnavailable(int roomNumber, List<LocalDate> nights);
    List<RoomAvailability> nightsIn(LocalDate from, LocalDate until,
                                    @Nullable String roomType, int minimumCapacity);
}
```

The domain says *what*; `hotel-persistence` says *how*. Two implementations exist — a JDBC one
and an in-memory one used by the tests — and **the port's javadoc is the contract both
implement**, not either implementation. Say in it whether a range is half-open, whether a write
overwrites, and what happens to a row that is not there; anything left unsaid is somewhere the
two will quietly disagree, and the tests will be testing the wrong one.

### 3. The projection — `@EventHandler` methods writing through the port

```java
@SequencingPolicy(type = PropertySequencingPolicy.class, parameters = {"roomNumber"})
class RoomAvailabilityProjection {
    @EventHandler void on(AvailabilityRolled event) { … }
    @EventHandler void on(RoomBooked event) { … }
}
```

Events for one room stay ordered; different rooms project in parallel. `SequentialPolicy` is
always correct and serialises the whole processor.

**Idempotence is a design decision per event, not a blanket "use upsert".** The two writes in this
slice take deliberately different shapes:

- seeding nights is **insert-if-absent** (`ON CONFLICT DO NOTHING`). An upsert would be wrong: a
  redelivered `AvailabilityRolled` would flip a night that `RoomBooked` had taken back to
  available, and the room would be sold twice.
- marking a booking is an **update**. A night that was never seeded stays absent rather than
  becoming a half-populated row — and `RoomBooked` carries no room type or capacity, so there is
  nothing to insert even if that were wanted. The model's field list settles the question.

Write the redelivery test for each event, and write the one that redelivers the *older* event
after the newer one.

### 4. The query, and the rule it turns on

```java
public record FindAvailableRooms(String roomType, int capacity,
                                 LocalDate checkIn, LocalDate checkOut) {
    public record Result(List<AvailableRoom> rooms) {}
}
```

Every field is required, as on a command: `roomType` is a room type or `Any`, and a blank value
is a malformed search, not a request for Any. A rule the model refuses by name — here
`invalid-stay-dates` — is thrown from the query handler as a `DomainRuleViolatedException`, like a
command's, not guarded in the constructor.

**State the condition positively**
([INV-9](logical-spec.md#inv-9--absence-of-derived-data-is-not-permission)). A room qualifies when
the count of its available nights in `[checkIn, checkOut)` *equals* the nights requested — not
when no night says it is taken. The second phrasing reads identically to a human and matches every
room in the hotel for any range the projection has no rows for. Nothing throws.

**Keep the rule in `hotel-core`.** The counting is in the query handler, not in a
`HAVING count(*) = ?` in the adapter, so the arithmetic that is easiest to invert is covered by a
test that needs no database. The adapter narrows rows; it never decides what they mean.

A query is not a command, so [INV-2](logical-spec.md#inv-2--commands-are-total) does not reach it —
but the same reasoning does, and `FindAvailableRooms` guards its fields in its compact constructor
for the same reason a command does. An under-populated search is not a search.

### 5. Registration

```java
public static final String PROCESSOR_NAME = "Projection_RoomAvailability";
```

A `PooledStreamingEventProcessorModule` plus a `QueryHandlingModule`, both resolving the
repository from the component registry so the composition root chooses the adapter. Then one line
in `HotelDomainConfiguration`, same as a write slice.

**The processor name is permanent.** It is the key the tracking token is stored under; renaming it
does not migrate the token, it silently starts a new processor from the beginning of the stream.

### 6. The adapter — `hotel-persistence`, in a package named for the same slice

`JdbcRoomAvailabilityRepository`, bound in `PersistenceConfiguration`:

```java
.registerComponent(RoomAvailabilityRepository.class,
                   cfg -> new JdbcRoomAvailabilityRepository(dataSource))
```

It opens its own connection rather than joining the unit of work that advances the tracking token,
so a crash between the two re-applies the last batch of events on restart. That is exactly what
the idempotence in step 3 is for — and it is why that idempotence is a contract rather than a
nicety.

### 7. The migration

`hotel-persistence/src/main/resources/db/migration/V1__room_availability.sql`. The primary key is
load-bearing rather than hygienic: the query counts a room's available nights, so two rows for one
night would offer a stay the hotel cannot honour, and `ON CONFLICT DO NOTHING` needs a key to
conflict on.

### The test

`ViewRoomAvailabilityTest` is the template. A projection is a plain object holding a port and a
query handler is a plain object holding the same port, so there is **no `AxonTestFixture`** here —
feed one events, ask the other a question, assert on both the rows and the answer:

```java
projection.on(new AvailabilityRolled(101, "double", 2, from, through, rolledAt));

var result = queries.handle(new FindAvailableRooms("double", 2, checkIn, checkOut));

assertThat(result.rooms()).extracting(AvailableRoom::roomNumber).containsExactly(101);
```

The same transcription rules apply as for a write slice: model test field lists are partial
([TR-3](logical-spec.md#tr-3--model-test-field-lists-are-partial)) and the gaps get synthetic
values no assertion turns on
([TR-4](logical-spec.md#tr-4--fill-omitted-fields-with-synthetic-values-and-never-assert-on-them)).
One subtlety belongs to read slices specifically: when a case omits a field the query *filters* on,
use the **same** synthetic value on both sides of the case — otherwise the room is excluded by a
value the model never named, and the test passes for the wrong reason.

Two cases beyond the model's own, and both catch failures nothing else will:

- **the range the projection only partly covers** — the INV-9 case, and the only thing standing
  between the query and its inverted twin;
- **redelivery of each event**, including the older event arriving after the newer one.

## An automation slice

An automation is a **sweep**, not an event handler: a component with a `sweep()` method that
reads the read models the model draws into it, through their repository ports, and sends a
command for each row that is due. `HotelSchedule` runs it on an interval; add one line for it in
`HotelApplication`. Keep the "is it due?" logic in a static method that takes the rows and the
time, so it can be tested without a schedule. Then make the command decide again from the events,
so a sweep that acts on a stale read model does nothing wrong: Roll Availability, Check Out
Departed Guest and Settle Folio all treat "already done" as a no-op.

Why not an `@EventHandler`: the read models it reads are updated asynchronously, so a handler
triggered by the same events can look before they've caught up and miss work. A sweep catches
whatever the last one missed.

---

## Calling a service

When a slice calls a service the model declares (Payment Gateway, Email Gateway):

1. **A port in `hotel-core/services`**, one nested request record per call with its own nested
   `Reply`, named as the model names the call. An adapter in `hotel-integration` implements it and
   is registered as a component; the slice's configuration resolves it with
   `c.getComponent(Port.class)`.
2. **A refusal the service decides** is a `DomainRuleViolatedException` with `DecidedFrom.SERVICE`,
   which the API maps to 402.
3. **[INV-11](logical-spec.md#inv-11--an-external-effect-made-during-a-decision-does-not-outlive-a-failed-append).**
   If the call has an effect, either undo it when the append fails, or make it idempotent. To
   undo it, take a `ProcessingContext` parameter in the handler and register
   `context.onError(...)` once the effect has been made, as Book Room does for the hold. To make it
   idempotent, pass a key the gateway deduplicates on.
4. **Tests ([TR-6](logical-spec.md#tr-6--a-tests-service-response-is-the-services-reply-and-an-unanswered-call-fails)).**
   Use the stub in `src/test/.../services`: queue the model's `response[...]` with
   `respondTo…(...)` before the `when`. A call with no queued reply throws, which fails the test.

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

Error mapping is already handled centrally: `BadRequestException` → **400** (with the model's
code when it names one for the malformation), `DomainRuleViolatedException` → **409** when
decided from history, **422** when decided from the request, or **402** when a service refused it,
with its stable `code`, and anything else → **500**. Give every domain exception the model's `code`, and never make the UI
parse a message.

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

Each item names the requirement it discharges — see [logical-spec.md](logical-spec.md).

- [ ] Boundary is as narrow as the decision allows · INV-3
- [ ] Command fields are guarded in the compact constructor, one test per field · INV-2
- [ ] Fields a model test omits are filled with synthetic values, and no assertion turns on
      them · TR-4
- [ ] Every selectable field is `@EventTag`-ed; keys come from `HotelTags` · INV-4
- [ ] New events carry `@Event(namespace, name)` and a case in `EventNamingTest` · INV-1
- [ ] Anything the model left unplaced was raised against the model, not resolved here · TR-1
- [ ] Criteria reference `SomeEvent.TYPE`, never `SomeEvent.class.getName()`
- [ ] `@Nullable` on the injected entity if the boundary may be empty
- [ ] `decide` is pure and free of framework types
- [ ] Slice is one flat directory named for the slice; registered in `HotelDomainConfiguration`
- [ ] Test covers the happy path, the rejection, **and** the non-contending case
- [ ] A query over derived state states its condition positively, and a test covers a range the
      projection only partly covers · INV-9
- [ ] Projection is idempotent per event — insert-if-absent where a later fact must survive a
      redelivered earlier one; processor name is final
- [ ] API DTOs are separate types from domain types
- [ ] Domain exceptions carry a stable `code` · INV-5
- [ ] Projections and read models are rebuildable from the event store · INV-6
