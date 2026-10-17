import { useState } from 'react'
import { ApiError } from '../../api/client'
import { checkInApi, type CheckInResponse } from './api'

/**
 * The UI half of the `check_in` slice: the Guest's Check-in Screen.
 *
 * The guest enters their booking id and the email they booked with. The email is their proof the
 * booking is theirs. On success the screen shows the guest's name and room, as the model's
 * Check-in Screen declares. A refusal (booking-not-found, already-checked-in,
 * too-early-to-check-in, stay-ended) arrives as a 409 with the server's message.
 */
export function CheckInPage() {
  const [bookingId, setBookingId] = useState('')
  const [email, setEmail] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [checkedIn, setCheckedIn] = useState<CheckInResponse | null>(null)

  const complete = bookingId.trim() !== '' && email.trim() !== ''

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault()
    setSubmitting(true)
    setError(null)
    setCheckedIn(null)
    try {
      const result = await checkInApi.checkIn({ bookingId: bookingId.trim(), email: email.trim() })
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
          <button type="submit" disabled={submitting || !complete}>
            {submitting ? 'Checking in…' : 'Check in'}
          </button>
        </form>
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
