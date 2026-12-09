import { useEffect, useState } from 'react'
import { ApiError } from '../../api/client'
import { checkInApi, type CheckInResponse } from './api'

const BOOKING_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

/**
 * The UI half of the `view_booking_lookup` and `check_in` slices: the Guest's Check-in Screen.
 *
 * The guest types only their booking id and the email they booked with; the email is their proof
 * the booking is theirs. The screen fills in the room number from Booking Lookup as soon as the
 * booking id is complete, as the model says, and sends it with Check-in, which confirms it against
 * the booking. A refusal (booking-not-found, already-checked-in, too-early-to-check-in, stay-ended,
 * room-not-ready) arrives as a 409 with the server's message.
 */
export function CheckInPage() {
  const [bookingId, setBookingId] = useState('')
  const [email, setEmail] = useState('')
  const [roomNumber, setRoomNumber] = useState<number | null>(null)
  const [lookupMessage, setLookupMessage] = useState<string | null>(null)
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [checkedIn, setCheckedIn] = useState<CheckInResponse | null>(null)

  const id = bookingId.trim()

  useEffect(() => {
    setRoomNumber(null)
    setLookupMessage(null)
    if (!BOOKING_ID.test(id)) {
      return
    }
    let current = true
    checkInApi
      .roomOf(id)
      .then((result) => current && setRoomNumber(result.roomNumber))
      .catch((e) => {
        if (!current) {
          return
        }
        // Booking Lookup is a read model: a booking made a moment ago may not be in it yet.
        setLookupMessage(
          e instanceof ApiError && e.problem.status === 404
            ? 'We can’t find that booking yet. Check the id, or try again in a moment.'
            : 'Could not look up the booking',
        )
      })
    return () => {
      current = false
    }
  }, [id])

  const complete = id !== '' && email.trim() !== '' && roomNumber !== null

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault()
    if (roomNumber === null) {
      return
    }
    setSubmitting(true)
    setError(null)
    setCheckedIn(null)
    try {
      const result = await checkInApi.checkIn({ bookingId: id, email: email.trim(), roomNumber })
      setCheckedIn(result)
      setBookingId('')
      setEmail('')
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Could not check in')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main className="page">
      <header>
        <h1>Check-in Screen</h1>
        <p className="subtitle">Check in for your stay.</p>
      </header>

      <section className="card">
        <form onSubmit={onSubmit} className="form">
          <label>
            Booking id
            <input
              value={bookingId}
              onChange={(e) => setBookingId(e.target.value)}
              placeholder="From your booking confirmation"
              required
            />
          </label>
          <label>
            Email
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="The email you booked with"
              required
            />
          </label>
          <label>
            Room
            <input value={roomNumber ?? ''} readOnly placeholder="Filled in from your booking" />
          </label>
          <button type="submit" disabled={submitting || !complete}>
            {submitting ? 'Checking in…' : 'Check in'}
          </button>
        </form>
        {lookupMessage && <p className="muted">{lookupMessage}</p>}
        {error && <p className="error">{error}</p>}
        {checkedIn && (
          <p className="success">
            Welcome, {checkedIn.guestName}. You&rsquo;re in room {checkedIn.roomNumber}.
          </p>
        )}
      </section>
    </main>
  )
}
