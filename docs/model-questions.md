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

### 1. A search for zero nights matches every room · **guarded in code**

The qualifying rule is a count: a room qualifies when its available nights in
`[checkIn, checkOut)` equal the nights requested. With `checkIn == checkOut` that reads
`0 == 0`, and **every room in the hotel qualifies** — including rooms with no availability rows
at all.

The model states no relationship between `checkIn` and `checkOut` on the Booking Screen.

*Currently:* `FindAvailableRooms` refuses `checkOut <= checkIn` with an
`IllegalArgumentException`, and `RoomRoutes` refuses it earlier with a 400 and a message. That
is a guard, not an answer — the model should say what a stay is.

### 2. Is `roomType` required, or may a guest search across all types? · **deviation**

The Booking Screen declares `roomType`, and
[TR-5](logical-spec.md#tr-5--the-model-is-the-source-of-truth-for-shape-tests-never-are) makes
the declaration the shape, so a faithful transcription requires it on every search.

*Currently:* the implementation treats a blank `roomType` as "any type". This is a **deliberate
extension beyond the model**, taken knowingly for the search experience, and it is the one place
in this slice where the code says something the model does not. If the model does not want it,
removing it is a one-line change in `FindAvailableRooms` and a required field in the UI.

### 3. Is `throughNight` inclusive? · **assumed**

`Availability Rolled` declares `fromNight` and `throughNight`. No test in the model pins whether
the last night is seeded: the horizon cases fail by too few rows either way.

*Currently:* inclusive — the projection seeds `[fromNight, throughNight]`. Taken from the word
"through". A stay ending exactly on the horizon is the case that would tell the difference, and
the model has no such test.

### 4. What trims the past, and when? · **inferred from prose**

The slice description says `Availability Rolled` "seeds the nights for a room across the booking
window and trims nights that have fallen into the past". No test covers the trim, and no field
of the event names what to remove.

*Currently:* the projection deletes that room's rows before `fromNight` on every roll, taking
`fromNight` as the new start of the world. This is inferred from one clause of prose and is the
weakest-supported behaviour in the slice.

### 5. Nothing writes the events this slice reads · **expected, not a defect**

`Availability Rolled` and `Room Booked` are declared in `com.hotel.core.events` and folded by
this slice's projection, but `roll_availability` and `book_room` are not implemented — so the
read model is empty in a running system and the Booking Screen finds nothing.

Recorded here only so that "the search returns no rooms" is not mistaken for a bug. Their field
lists are transcribed from the model, which declares them identically in this slice and in the
slices that will emit them.
