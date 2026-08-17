# ADR-0008: OpenTelemetry, visualised with the Aspire Dashboard

**Status:** Accepted · **Date:** 2026-08-15

## Context

An event-sourced, CQRS system is harder to observe than a layered CRUD one, and for a specific
reason: **a single user action is not a single call stack**. Registering a guest becomes an HTTP
request, a command dispatch, a consistency-boundary read and an append to Axon Server — and once
read models and integration slices exist, a projection write and a Kafka publish happening
asynchronously, on other threads, with no caller waiting.

When something fails to appear in the UI, the question "where did it go?" spans all of that. A
log file per component cannot answer it.

## Decision

Instrument everything with **OpenTelemetry**, and view it locally in the **Aspire Dashboard**.

### Two sources of telemetry, one trace

1. **The OpenTelemetry java agent** (`opentelemetry-javaagent`, resolved by Gradle and attached
   by the `run` task) auto-instruments Jetty, JDBC, the Kafka clients and gRPC. Zero code.
2. **A custom `SpanFactory`** (`com.hotel.app.observability.OpenTelemetrySpanFactory`) supplies
   Axon's own spans: command dispatch and handling, query dispatch and handling, event store
   appends, and event-processor batches.

Both use the same global `OpenTelemetry` instance, so Axon's spans and the agent's spans land
in one trace.

Axon 5 ships the tracing decorators but only a logging `SpanFactory`; the OpenTelemetry bridge
AxonIQ publishes (`axoniq-tracing-micrometer`) is commercially licensed. Writing ~200 lines
against the Apache-2.0 OpenTelemetry API keeps the observability stack permissively licensed
and, more usefully, under our control. **Registering any `SpanFactory` component is the entire
opt-in** — Axon's configuration enhancers then wrap the buses, event store and processors
automatically.

### Keeping traces intact across async hops

Two mechanisms, both necessary:

- **Message metadata** carries the W3C `traceparent`, so a command dispatched to another node
  resumes the caller's trace on arrival.
- **`ProcessingContext`** carries the active `SpanScope`, so a child span nests under the right
  parent even when the work has moved to another thread. Relying on OpenTelemetry's
  thread-local `Context.current()` alone would silently reparent or orphan spans in Axon's
  async pipeline — the kind of bug that makes a trace view quietly wrong rather than obviously
  broken.

### Why the Aspire Dashboard

A standalone OTLP receiver and viewer for traces, metrics **and** logs in one UI, in one
container, with no configuration file and no storage layer to operate. Despite the name it has
no .NET dependency — it accepts telemetry from anything that speaks OTLP. For local
development that combination is hard to beat: Jaeger covers traces only, and
Prometheus + Grafana + Loki + Tempo is four services and a stack of config to answer a question
that takes one screen here.

Axon Server exports its own telemetry to the same dashboard, so event-store latency appears
alongside application spans.

## Consequences

- Applications are started with `-javaagent`. The Gradle `run` task handles it; any other
  launch path must too, or Axon's spans will still be produced but the HTTP, JDBC and Kafka
  spans will be missing. Opt out for debugging with `-PnoOtelAgent`.
- The dashboard runs unsecured (`DOTNET_DASHBOARD_UNSECURED_ALLOW_ANONYMOUS`) and keeps
  telemetry **in memory only**. It is a development tool; it is not a production backend.
- Because the collector is OTLP, moving to a production backend (Grafana Cloud, Honeycomb,
  Datadog, a self-hosted collector) is an endpoint change, not a re-instrumentation.
- Log lines carry `trace_id` via the agent's MDC instrumentation, so a log can be traced back
  to the span that wrote it.

## Alternatives considered

- **`axoniq-tracing-micrometer`.** The officially supported bridge; rejected on licensing.
- **Jaeger.** Traces only, which leaves metrics and logs unaddressed.
- **Prometheus + Grafana + Loki + Tempo.** The realistic production shape, and considerably
  more than a local stack needs.
