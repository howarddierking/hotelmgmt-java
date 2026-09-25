# ADR-0009: Postgres for read models and tracking tokens

**Status:** Accepted · **Date:** 2026-08-15

## Context

Axon Server holds the events. It is not where queries should be served from: answering
"which rooms are free next weekend?" by replaying the event stream would be correct and
unusably slow. CQRS exists to separate those concerns, and the query side needs its own store.

Streaming event processors also need somewhere to keep **tracking tokens** — the record of how
far each processor has consumed. Axon's default is `InMemoryTokenStore`, which means every
restart replays the entire event stream from the beginning. Harmless in a demo; ruinous once
the stream is real.

## Decision

Use **PostgreSQL 18** for both, running locally from `local/docker-compose.yml`.

- **Read models**: plain JDBC through HikariCP, with schema managed by **Flyway** migrations in
  `hotel-persistence/src/main/resources/db/migration/`.
- **Tracking tokens**: Axon's `JdbcTokenStore` with `PostgresTokenTableFactory`, which is part
  of the Apache-2.0 `axon-messaging` module.

Two details worth stating explicitly:

**Axon owns its own schema.** The token table is created by
`JdbcTokenStore.createSchema(...)` at startup (the statement is `CREATE TABLE IF NOT EXISTS`),
*not* by a Flyway migration. Hand-writing that DDL would risk drifting from the SQL the
framework actually issues against it — including subtleties like identifier case folding. Flyway
manages only tables this project owns.

**Read models are ports, not dependencies.** `hotel-core` declares one repository interface per
read slice; the JDBC implementations live in `hotel-persistence` and are bound in the
composition root. The domain has no idea Postgres exists, which is why slice tests need no
database.

There are no read models yet — the `register` slice is write-only — so this database currently
holds only Axon's tracking-token table. The machinery is wired and waiting for the first one.

**We supply the JDBC transaction manager ourselves.** `JdbcTokenStore` refuses to run without a
`ConnectionExecutor` on the processing context, and Axon 5's Apache-2.0 core ships a
`TransactionManager` for JPA but none for JDBC. `JdbcTransactionManager` fills that gap in about
sixty lines. It opens the connection **lazily**: most units of work in this application — every
command, since the write side talks only to Axon Server — never touch Postgres, and acquiring a
pooled connection for each of them would spend the pool on work that does not need it.

No ORM. Projections write flat, denormalised rows shaped for a specific query — the mapping
problem an ORM solves does not arise, and its identity map and lazy loading would be actively
unhelpful in a write-once-read-many projection.

## Consequences

- **The Postgres volume is disposable; the Axon Server volume is not.** Everything in Postgres
  is derived state, rebuildable by resetting tokens and replaying. Deleting `axonserver-events`
  destroys the source of truth. This asymmetry is the most important operational fact about
  the system.
- **Projections must be idempotent.** At-least-once delivery and replay both re-apply events,
  so writes are upserts (`ON CONFLICT ... DO UPDATE`), never blind inserts.
- Adding a read model means a migration, a repository port, a JDBC adapter, and one
  registration line in `PersistenceConfiguration`.
- SQL is written by hand, which is more typing and considerably more predictable.

## Alternatives considered

- **In-memory read models.** What AxonIQ's own sample uses, and the fastest thing to stand up.
  Rejected because the restart behaviour it implies — full replay, every time — hides the exact
  operational characteristics this scaffolding exists to get right.
- **JPA/Hibernate.** Axon supports a JPA token store, but an ORM over projections adds a
  mapping layer with nothing to map.
- **A document store for projections.** Reasonable for deeply nested read models; Postgres
  covers that adequately with `jsonb` if it comes up, without a second database to operate.
