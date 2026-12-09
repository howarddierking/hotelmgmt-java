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

---

## Open, raised 2026-12-08 while implementing the remaining slices

### settle_folio — INV-11 is not discharged

Settle Folio calls Capture Hold and, when the stay cost more than the hold, Charge Card. Then it
appends Folio Settled. If the append fails, money has moved and no event records it. The model
gives neither call an idempotency key, and has no Refund or Void Capture call to undo it. The code
transcribes the model as it is and notes the gap in `SettleFolioCommandHandler`.
**Question:** should Capture Hold and Charge Card take an idempotency key, such as the booking id,
or should the model add a compensating call?

### Rounding of money is unstated

Book Room's hold is 75% of the total cost, and the Sales Report's average is total revenue
divided by the number of settled bookings. Neither says how to round to the cent. The code uses
half-up to two decimal places. **Question:** is half-up right, or should it be half-even?

### send_folio — the email's wording is unspecified

Send Email's subject and body aren't in the model. `FolioEmail` writes a plain summary: the nights
charged, the total, what was captured, charged and released. **Question:** does the model want
to specify the content, or is it a technical concern?

### check_out_automation — the email isn't checked against the booking

Check Out Departed Guest carries both `bookingId` and `email`. The boundary reads the booking's
Checked In by `bookingId` and the guest's presence by `email`, but no rule says the two must
belong together, and the emitted Checked Out takes the email from the command. The automation
always sends a matching pair, so this can't go wrong today. **Question:** should the slice refuse
a mismatched pair, as Check-in does?

### view_booking_lookup — anyone with a booking id learns the room

Booking Lookup answers with the room number for a booking id alone, with no email. A booking id
is a UUID, so it can't be guessed, but anyone who has one learns which room the guest is in.
**Question:** is that acceptable, or should the lookup require the email too?

### settle_folio — a failed settlement has no way forward

Folio Settlement Failed is recorded, and Track Folio shows the status, but no slice or screen
acts on it: no retry, and no staff screen lists it. **Question:** is that intended for now?

### book_room — two tests that book give no Authorize Hold response

"Allows a booking that arrives on another booking's checkout day" and "Allows a booking of another
room for overlapping dates" expect Room Booked, but give no `response["Authorize Hold"]`. Under
TR-6 an unanswered call fails the test. The transcriptions give a synthetic approval and say so.
**Question:** add the response to both tests?

### view_room_availability — an early checkout's Checked Out names no booking

In "Offers the nights an early checkout gave back", the Checked Out given has no `bookingId`. The
projection frees only the nights the checked-out booking held, so it can't free nights another
booking took since. That needs the booking id, so the transcription uses the Room Booked's.
**Question:** add `bookingId` to that Checked Out?

### One value, two names

The guest's departure date is `checkOut` on Room Booked and Checked In, and `guestCheckOut` in the
Cleaning Schedule. **Question:** is the difference intended?
