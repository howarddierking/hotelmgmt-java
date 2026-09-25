# Questions raised against the model

[TR-1](logical-spec.md#tr-1--implement-the-model-as-written) says that where a slice
specification looks incomplete, the transcription raises the question against the model rather
than resolving it in code. This file is where those questions wait.

It is neither a logical requirement nor a binding decision — it is a list of decisions the
model's author has not made yet, kept in the repository because the model currently lives
somewhere else (see the `model.deviation` note in [`provenance.json`](../provenance.json)).

An entry leaves this file when the model answers it. If an entry is answered by changing the
code instead, the model and the code have diverged, which is the thing this file exists to
prevent.

---

## view_room_availability

### Nothing writes the events this slice reads · **expected, not a defect**

`Availability Rolled` and `Room Booked` are declared in `com.hotel.core.events` and folded by
this slice's projection, but `roll_availability` and `book_room` are not implemented — so the
read model is empty in a running system and the Booking Screen finds nothing.

Recorded here only so that "the search returns no rooms" is not mistaken for a bug. Their field
lists are transcribed from the model, which declares them identically in this slice and in the
slices that will emit them.

### Answered 2026-09-24

The model's author answered these, and the model now carries each rule and its tests
(mermaid-event-model `fd2bae2`).

- **A stay is at least one night:** a search with `checkOut` on or before `checkIn` is refused
  as `invalid-stay-dates`, and it does not return an empty result.
- **`roomType` is required, and `Any` is an explicit choice:** a blank value is invalid, not a
  request for Any. `Add Room` refuses `Any` in any casing (`room-type-reserved`). This replaces the
  earlier deviation, where the code treated a blank as "any type".
- **`throughNight` is inclusive:** the projection seeds `[fromNight, throughNight]`.
- **A roll trims nights before `fromNight`:** `fromNight` is the new start of that room's
  calendar.
