# ADR-0011: Gradle with a version catalog

**Status:** Accepted · **Date:** 2026-08-15

## Context

The project is a multi-module JVM build with a strict dependency graph
([ADR-0010](0010-module-boundaries.md)) and a dependency set spanning two differently licensed
groups ([ADR-0004](0004-axon-server-event-store.md)). AxonIQ's own samples use Maven.

## Decision

Use **Gradle** with the Kotlin DSL and a **version catalog** (`gradle/libs.versions.toml`).

Gradle over Maven for three reasons specific to this project:

1. **`java-library` enforces the module boundaries.** The `api` / `implementation` distinction
   makes ADR-0010's rules a build failure rather than a code-review comment. Maven's flat
   `compile` scope cannot express "depends on, but does not re-export".
2. **The version catalog centralises the licensing split.** Every dependency coordinate is in
   one file, so the commercially licensed `io.axoniq.framework` artifacts are visible in one
   place rather than scattered across five POMs.
3. It is what is installed here, and the Gradle wrapper (9.6.1) is committed so the build is
   reproducible regardless.

Cross-cutting configuration — toolchain, compiler flags, test setup, common dependencies —
lives once in the root `subprojects { }` block; module build files contain only what is
specific to that module.

## Consequences

- AxonIQ's documentation and samples show Maven coordinates. Translating `groupId:artifactId`
  to a catalog entry is mechanical, but it is a small, permanent tax on following upstream
  examples.
- `./gradlew` requires downloading the Gradle distribution on first use.
- The `run` task carries the OpenTelemetry agent and local environment defaults
  ([ADR-0008](0008-opentelemetry-aspire-dashboard.md)), so `./gradlew :hotel-app:run` is a
  correctly instrumented launch rather than a bare `java -jar`.
- The UI is deliberately **not** part of this build; see
  [ADR-0006](0006-react-vite-ui.md).

## Alternatives considered

- **Maven.** Matches upstream samples verbatim and is what most Axon users will recognise.
  Rejected on the `api`/`implementation` point — that distinction is doing real architectural
  work here.
