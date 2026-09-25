import { useState } from 'react'
import { ApiError } from '../../api/client'
import { ANY_ROOM_TYPE, bookingApi, type AvailableRoom } from './api'

/**
 * The UI half of the `view_room_availability` slice: the Guest's Booking Screen.
 *
 * There is no Book button, because `book_room` is not implemented. The screen searches and lists;
 * booking arrives with the slice that can honour it.
 *
 * Two things worth knowing while reading the empty state. Nothing writes `Availability Rolled` or
 * `Room Booked` yet — `roll_availability` and `book_room` are both unimplemented — so against a
 * live server this search currently finds nothing whatever the dates. And a read model is fed by a
 * projection with its own tracking token: even once those slices land, a room becomes searchable
 * milliseconds after the write, not during it.
 */
export function BookingPage() {
  const [checkIn, setCheckIn] = useState('')
  const [checkOut, setCheckOut] = useState('')
  const [capacity, setCapacity] = useState('2')
  const [roomType, setRoomType] = useState(ANY_ROOM_TYPE)
  const [searching, setSearching] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [rooms, setRooms] = useState<AvailableRoom[] | null>(null)

  const complete =
    checkIn !== '' && checkOut !== '' && capacity.trim() !== '' && roomType.trim() !== ''
  const datesOrdered = checkIn !== '' && checkOut !== '' && checkOut > checkIn

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault()
    setSearching(true)
    setError(null)
    setRooms(null)
    try {
      const result = await bookingApi.search({
        checkIn,
        checkOut,
        capacity: Number(capacity),
        roomType,
      })
      setRooms(result.rooms)
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Could not search for rooms')
    } finally {
      setSearching(false)
    }
  }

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

      {rooms !== null && (
        <section className="card">
          <h2>Available rooms</h2>
          {rooms.length === 0 ? (
            <p className="muted">No rooms match the requested dates.</p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Room</th>
                  <th>Type</th>
                  <th>Sleeps</th>
                </tr>
              </thead>
              <tbody>
                {rooms.map((room) => (
                  <tr key={room.roomNumber}>
                    <td>{room.roomNumber}</td>
                    <td>{room.roomType}</td>
                    <td>{room.capacity}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          )}
        </section>
      )}
    </main>
  )
}
