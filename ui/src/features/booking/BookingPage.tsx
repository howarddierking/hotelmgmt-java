import { useState } from 'react'
import { ApiError } from '../../api/client'
import { money } from '../../api/money'
import { ANY_ROOM_TYPE, bookingApi, type AvailabilitySearch, type AvailableRoom } from './api'
import { TEST_CARDS, tokenizeCard } from './simulatedCardFields'

/**
 * The UI half of the `view_room_availability` and `book_room` slices: the Guest's Booking Screen.
 *
 * A booking is for the dates of the search that produced the results, not whatever the form holds
 * now, so editing the form after searching can't book different dates from the ones shown.
 *
 * Availability is a read model, updated a few milliseconds after Room Booked is stored, so
 * re-running the search straight after a booking can still list the room just booked. A 201
 * means the booking exists, so the screen drops that room from the results at once. It keeps it
 * hidden for that search even if a re-search arrives before the projection catches up.
 *
 * Each room shows its nightly rate. The guest pays by card: the card fields tokenize the card in the
 * browser (simulated here, see simulatedCardFields.ts), and only the token goes with the booking.
 * The server prices the stay and holds 75% of it on the card; the screen never works out a price.
 */
export function BookingPage() {
  const [checkIn, setCheckIn] = useState('')
  const [checkOut, setCheckOut] = useState('')
  const [capacity, setCapacity] = useState('2')
  const [roomType, setRoomType] = useState(ANY_ROOM_TYPE)
  const [searching, setSearching] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [rooms, setRooms] = useState<AvailableRoom[] | null>(null)
  const [searched, setSearched] = useState<AvailabilitySearch | null>(null)
  const [email, setEmail] = useState('')
  const [booking, setBooking] = useState<number | null>(null)
  const [booked, setBooked] = useState<number[]>([])
  const [bookingError, setBookingError] = useState<string | null>(null)
  const [confirmation, setConfirmation] = useState<string | null>(null)
  const [cardNumber, setCardNumber] = useState('')
  const [expiry, setExpiry] = useState('')
  const [cvc, setCvc] = useState('')

  const complete =
    checkIn !== '' && checkOut !== '' && capacity.trim() !== '' && roomType.trim() !== ''
  const datesOrdered = checkIn !== '' && checkOut !== '' && checkOut > checkIn

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault()
    const search = { checkIn, checkOut, capacity: Number(capacity), roomType }
    setSearching(true)
    setError(null)
    setRooms(null)
    setSearched(null)
    setBooked([])
    setBookingError(null)
    setConfirmation(null)
    try {
      const result = await bookingApi.search(search)
      setRooms(result.rooms)
      setSearched(search)
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Could not search for rooms')
    } finally {
      setSearching(false)
    }
  }

  async function onBook(room: AvailableRoom) {
    if (searched === null) {
      return
    }
    setBookingError(null)
    setConfirmation(null)
    let cardToken: string
    try {
      const [month, year] = expiry.split('/').map((part) => Number(part.trim()))
      cardToken = tokenizeCard({
        cardNumber,
        expiryMonth: month,
        expiryYear: year < 100 ? 2000 + year : year,
        cvc: cvc.trim(),
      })
    } catch (e) {
      setBookingError(e instanceof Error ? e.message : 'Check the card details')
      return
    }
    setBooking(room.roomNumber)
    try {
      const result = await bookingApi.book({
        email: email.trim(),
        roomNumber: room.roomNumber,
        checkIn: searched.checkIn,
        checkOut: searched.checkOut,
        cardToken,
      })
      setBooked((rooms) => [...rooms, room.roomNumber])
      setConfirmation(
        `Booked room ${room.roomNumber}, ${searched.checkIn} to ${searched.checkOut}. Booking ${result.bookingId}`,
      )
      void refreshResults(searched)
    } catch (e) {
      // A refused rule arrives with the server's message: a 409 or 422 for room-unavailable,
      // guest-not-registered, room-not-found, invalid-stay-dates, stay-in-past or
      // booking-window-exceeded, and a 402 for card-declined.
      setBookingError(e instanceof ApiError ? e.message : 'Could not book the room')
    } finally {
      setBooking(null)
    }
  }

  async function refreshResults(search: AvailabilitySearch) {
    try {
      const result = await bookingApi.search(search)
      setRooms(result.rooms)
    } catch {
      // The booking succeeded; a failed refresh only leaves the previous list in place.
    }
  }

  const shown = rooms?.filter((room) => !booked.includes(room.roomNumber)) ?? null
  const canBook =
    email.trim() !== '' && cardNumber.trim() !== '' && expiry.trim() !== '' && cvc.trim() !== '' && booking === null

  return (
    <main className="page">
      <header>
        <h1>Booking Screen</h1>
        <p className="subtitle">Find a room for your stay.</p>
      </header>

      <section className="card">
        <form onSubmit={onSubmit} className="form">
          <label>
            Check in
            <input type="date" value={checkIn} onChange={(e) => setCheckIn(e.target.value)} required />
          </label>
          <label>
            Check out
            <input type="date" value={checkOut} onChange={(e) => setCheckOut(e.target.value)} required />
          </label>
          <label>
            Guests
            <input
              type="number"
              min="1"
              value={capacity}
              onChange={(e) => setCapacity(e.target.value)}
              required
            />
          </label>
          <label>
            {/*
              Required, and never blank: "Any" is an explicit choice, not what an empty field means.
              It starts selected because it is the likeliest search, not because it is a default the
              server fills in.
            */}
            Room type
            <input
              list="room-type-choices"
              value={roomType}
              onChange={(e) => setRoomType(e.target.value)}
              placeholder="A room type, or Any"
              required
            />
            <datalist id="room-type-choices">
              <option value={ANY_ROOM_TYPE} />
            </datalist>
          </label>
          <button type="submit" disabled={searching || !complete || !datesOrdered}>
            {searching ? 'Searching…' : 'Search'}
          </button>
        </form>
        {complete && !datesOrdered && (
          <p className="error">Check out must be after check in.</p>
        )}
        {error && <p className="error">{error}</p>}
      </section>

      {shown !== null && searched !== null && (
        <section className="card">
          <h2>Available rooms</h2>
          <p className="muted">
            {searched.checkIn} to {searched.checkOut}
          </p>
          {confirmation && <p className="success">{confirmation}</p>}
          {bookingError && <p className="error">{bookingError}</p>}
          {shown.length === 0 ? (
            <p className="muted">No rooms match the requested dates.</p>
          ) : (
            <>
              <label>
                Your email
                <input
                  type="email"
                  value={email}
                  onChange={(e) => setEmail(e.target.value)}
                  placeholder="The email you registered with"
                  required
                />
              </label>
              <fieldset className="card-fields">
                <legend>Card (simulated payment gateway)</legend>
                <label>
                  Card number
                  <input
                    inputMode="numeric"
                    autoComplete="off"
                    value={cardNumber}
                    onChange={(e) => setCardNumber(e.target.value)}
                    placeholder="4242 4242 4242 4242"
                  />
                </label>
                <label>
                  Expiry
                  <input
                    autoComplete="off"
                    value={expiry}
                    onChange={(e) => setExpiry(e.target.value)}
                    placeholder="MM/YY"
                  />
                </label>
                <label>
                  CVC
                  <input
                    inputMode="numeric"
                    autoComplete="off"
                    value={cvc}
                    onChange={(e) => setCvc(e.target.value)}
                    placeholder="123"
                  />
                </label>
                <p className="muted">
                  Test cards:{' '}
                  {TEST_CARDS.map((card) => `${card.number} (${card.outcome.toLowerCase()})`).join(', ')}.
                </p>
              </fieldset>
              <table>
                <thead>
                  <tr>
                    <th>Room</th>
                    <th>Type</th>
                    <th>Sleeps</th>
                    <th>Per night</th>
                    <th />
                  </tr>
                </thead>
                <tbody>
                  {shown.map((room) => (
                    <tr key={room.roomNumber}>
                      <td>{room.roomNumber}</td>
                      <td>{room.roomType}</td>
                      <td>{room.capacity}</td>
                      <td>{money(room.nightlyRate)}</td>
                      <td>
                        <button type="button" disabled={!canBook} onClick={() => void onBook(room)}>
                          {booking === room.roomNumber ? 'Booking…' : 'Book'}
                        </button>
                      </td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </>
          )}
        </section>
      )}
    </main>
  )
}
