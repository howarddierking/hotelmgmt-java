import { useState } from 'react'
import { ApiError } from '../../api/client'
import { ANY_ROOM_TYPE, bookingApi, type AvailabilitySearch, type AvailableRoom } from './api'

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
    setBooking(room.roomNumber)
    setBookingError(null)
    setConfirmation(null)
    try {
      const result = await bookingApi.book({
        email: email.trim(),
        roomNumber: room.roomNumber,
        checkIn: searched.checkIn,
        checkOut: searched.checkOut,
      })
      setBooked((rooms) => [...rooms, room.roomNumber])
      setConfirmation(
        `Booked room ${room.roomNumber}, ${searched.checkIn} to ${searched.checkOut}. Booking ${result.bookingId}`,
      )
      void refreshResults(searched)
    } catch (e) {
      // A refused rule arrives as a 409 or 422 with the server's message: room-unavailable,
      // guest-not-registered, room-not-found or invalid-stay-dates.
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
  const canBook = email.trim() !== '' && booking === null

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
              <table>
                <thead>
                  <tr>
                    <th>Room</th>
                    <th>Type</th>
                    <th>Sleeps</th>
                    <th />
                  </tr>
                </thead>
                <tbody>
                  {shown.map((room) => (
                    <tr key={room.roomNumber}>
                      <td>{room.roomNumber}</td>
                      <td>{room.roomType}</td>
                      <td>{room.capacity}</td>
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
