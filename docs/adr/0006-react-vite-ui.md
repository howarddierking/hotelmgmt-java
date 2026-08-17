# ADR-0006: React + TypeScript + Vite for the UI

**Status:** Accepted · **Date:** 2026-08-15

## Context

The system needs a web UI for front-desk work. It must be genuinely separable from the
backend — a hotel this shape will eventually want a second client (housekeeping tablet, kiosk,
mobile), and the API has to be the contract, not an implementation detail of one UI.

## Decision

Build the UI as a **React 19 + TypeScript** single-page application under `ui/`, built by
**Vite**, deliberately outside the Gradle build.

The separation is structural, not aspirational:

- `ui/` has no Gradle project, no shared build, and no generated bindings.
- It reaches the backend only through `fetch` calls in `src/api/`.
- Its types are hand-written mirrors of the `hotel-api` DTOs. That duplication is the price of
  independence, and it is a price worth paying: a generated client would couple the UI's build
  to the backend's, which is exactly what this decision is avoiding.

Structure is by feature (`src/features/registration/`), named to match the backend slice, so a
change stays in one directory on both sides.

**Package manager: bun.** This machine has bun but no Node.js, and Vite runs under bun without
modification. Nothing in the project depends on bun specifically — `npm install && npm run dev`
works identically for anyone with Node installed.

## Consequences

- Two build systems and two dependency ecosystems. Accepted deliberately; they are two
  deployable artifacts with genuinely different lifecycles.
- DTO changes must be applied in two places. A contract test or generated OpenAPI client is
  the answer if that becomes a real source of bugs rather than a theoretical one.
- The UI must handle eventual consistency honestly once read models exist. A write returns once
  the event is appended, but a projection catches up asynchronously; `RegistrationPage` notes
  where that will show. Today the app is write-only, so the question has not yet arisen.
- In development, Vite proxies `/api` to `localhost:7070`, so the browser sees one origin; the
  API's CORS configuration covers the case where it does not.

## Alternatives considered

- **Server-rendered templates (Thymeleaf, JTE).** Fewer moving parts, but binds the UI's
  lifecycle to the JVM application's and closes off additional clients.
- **Next.js.** Server-side rendering and routing this application does not need, plus a Node
  runtime to deploy and operate.
- **Building the UI through Gradle** (`node-gradle` plugin). One command to build everything,
  at the cost of the separation this ADR exists to preserve.
