# ADR-0005: Javalin for the HTTP API

**Status:** Accepted · **Date:** 2026-08-15

## Context

The UI needs an HTTP API. The API's job is narrow: parse a request, translate it into a
command or query, dispatch it through Axon's gateways, translate the result back. It holds no
business logic and no persistence.

## Decision

Use **Javalin 7** (`io.javalin:javalin:7.2.3`, Jetty 12 underneath) in the `hotel-api` module.

Javalin fits the shape of the work. It is a library, not a container: the application starts
it rather than being started by it, which keeps the composition root in
`HotelApplication` where the wiring is explicit and readable. It contributes no dependency
injection, no component scanning and no lifecycle of its own to reconcile with Axon's — which
matters, because Axon 5's configuration model is already a complete component registry, and a
second one would mean deciding which framework owns each object.

Notable choices within it:

- **Javalin does not leak into `hotel-api`'s public surface.** `HotelApi` exposes `start()`
  and `close()`; the `Javalin` type appears nowhere in its signatures, so replacing the HTTP
  server would not ripple into the composition root.
- **Jackson 3** (group `tools.jackson`, not the 2.x line) is configured explicitly via
  `JavalinJackson3`. Axon 5.3's default `Converter` is Jackson 3, and Javalin supports both
  majors; picking the same one keeps a single JSON stack in the process rather than letting
  event payloads and API payloads drift apart under two independent configurations.
- **Errors are RFC 9457 problem documents.** One error shape for the whole API, carrying a
  stable `code` field the UI can branch on.
- **Domain rejections survive the command bus.** Commands are routed through Axon Server, so a
  handler's exception reaches the API with its Java type erased — a naive
  `catch (DomainRuleViolatedException)` never matches and every refused business rule becomes a
  500. The rule identity travels instead in Axon's serialisable exception `details` payload
  (`RuleViolation`), which `HotelApi` reads back to produce a **409** (or, for a rule the request
  alone breaks, a **422**) with a clean message. This
  was found by running it, not by reading about it; see
  [ADR-0002](0002-dynamic-consistency-boundaries.md) for why rejection is the normal path.

## Consequences

- Routing is plain code, so an endpoint's behaviour is read rather than inferred from
  annotations — at the cost of no generated OpenAPI document. If a published API contract is
  needed later, Javalin's OpenAPI plugin can be added.
- Security (authentication, authorisation, rate limiting) is not addressed here and must be
  designed before any deployment beyond a developer's machine.
- Javalin 7 runs handlers on Jetty's virtual-thread-capable pool, so blocking on
  `sendAndWait` in a handler is acceptable; that would be a poor decision on a
  thread-per-request server with a small pool.

## Alternatives considered

- **Spring Boot with `axoniq-spring-boot-starter`.** The best-supported Axon path and the one
  most examples assume. Rejected because it inverts control of the whole application to
  autoconfigure the very wiring this project is meant to make explicit — and its starter
  carries the AxonIQ Terms of Service as well.
- **Helidon / Micronaut / Quarkus.** Capable, but each brings a build-time or DI model heavier
  than a translation layer needs.
