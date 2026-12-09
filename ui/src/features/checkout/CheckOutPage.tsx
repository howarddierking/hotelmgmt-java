import { useState } from 'react'
import { api, ApiError } from '../../api/client'

/**
 * The UI half of the `check_out` slice: the Guest's Check-out Screen.
 *
 * The guest gives the same proof as at check-in: their booking id and the email they booked with.
 * They may check out at any time during the stay; leaving early gives back the nights they don't
 * use, and they are charged only for the nights they stayed. A refusal (booking-not-found,
 * not-checked-in, already-checked-out) arrives as a 409 with the server's message.
 */
export function CheckOutPage() {
  const [bookingId, setBookingId] = useState('')
  const [email, setEmail] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [done, setDone] = useState(false)

  const complete = bookingId.trim() !== '' && email.trim() !== ''

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault()
    setSubmitting(true)
    setError(null)
    setDone(false)
    try {
      await api.post<void>('/api/check-outs', { bookingId: bookingId.trim(), email: email.trim() })
      setDone(true)
      setBookingId('')
      setEmail('')
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Could not check out')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main className="page">
      <header>
        <h1>Check-out Screen</h1>
        <p className="subtitle">Check out of your stay.</p>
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
            {submitting ? 'Checking out…' : 'Check out'}
          </button>
        </form>
        {error && <p className="error">{error}</p>}
        {done && (
          <p className="success">
            You&rsquo;re checked out. Your folio will be emailed to you once payment is settled.
          </p>
        )}
      </section>
    </main>
  )
}
