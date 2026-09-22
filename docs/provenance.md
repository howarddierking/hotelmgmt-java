# Provenance

[`provenance.json`](../provenance.json) records what produced this repository and at what
versions. This document explains what it is for.

It exists because the artifacts here belong to **three different tiers with three different
lifetimes**, and today they all sit in one repository. Recording which is which now is what makes
separating them later a move rather than an archaeology exercise.

---

## The three tiers

| Tier | Holds | Lifetime |
|---|---|---|
| **Method** | The chart type, the authoring skills, [the logical spec](logical-spec.md) | Universal. Nothing in it knows about this application. |
| **Binding pack** | The model→Java mapping, the ADRs that justify the stack | Reusable by any application on this stack. |
| **Application** | The model, the code, this app's binding document and its own ADRs | This repository. The only tier allowed to drift. |

Only the method tier is currently distributed — as an npm package and a Claude Code plugin. The
binding pack is **not extracted**, deliberately: with one application there is nothing to
generalise from, and a pack derived from a single instance encodes that instance's accidents as
rules.

What `provenance.json` does in the meantime is record the *classification* — which documents and
decisions are pack candidates, which are application-local — so extraction is a file move
plus a pin, not a re-derivation.

---

## The promotion rule

Improvements flow **up deliberately, and never down automatically.**

When this application learns something about the stack, ask one question:

> **Would this be true of the next application on this binding?**

- **Yes** → it belongs to the pack. Promote it, and record the promotion.
- **Only here** → it stays, and becomes an ADR in `adr/`.

The reverse direction is not symmetric, and that asymmetry is the point. A pack update reaching
an application is a pull request somebody reads — the pack cannot know what this application
deviated on, and pretending otherwise is how generated projects become un-updatable.

---

## Keeping it honest

`provenance.json` is hand-maintained today. It should be updated when:

- the skills or chart type are upgraded — change the version *and* the commit;
- a requirement is added to or removed from `logical-spec.md` — the `requirements` list is what
  a binding is checked against, and a stale list makes the rebind checklist wrong;
- a document or ADR changes tier — that is a promotion, and it is the whole reason this file
  exists;
- the model moves into this repository — which clears the `deviation` recorded under `model`.

Two skews are recorded rather than hidden, because both would otherwise be discovered at the
worst moment:

- **The plugin and the npm package version independently** from the same repository (0.1.0
  against 0.7.0). Pin the commit, not the version, until they are unified.
- **The model is not in this repository yet.** It should be, beside the code it generates; its
  current home in the tooling repository is incidental.

---

## What this becomes

When generation emits a per-slice manifest, `provenance.json` is where the manifest's
model-facing core points for its method and binding versions — so a regenerated slice records
not just *what* it was generated from but *by what*, and a rebind can be checked against the
requirement ids listed here.
