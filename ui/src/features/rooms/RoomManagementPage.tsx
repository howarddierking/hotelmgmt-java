import { useState } from 'react'
import { ApiError } from '../../api/client'
import { roomsApi } from './api'

/**
 * The UI half of the `add_room` slice: the Manager's Room Management form.
 *
 * <p>There is no room list, because there is no read model yet — the model has slices that
 * project room availability and cleaning schedules, but none of them is implemented. When one
 * is, note that a write returns as soon as the event is durable while the projection catches
 * up asynchronously.
 */
export function RoomManagementPage() {
  const [roomNumber, setRoomNumber] = useState('')
  const [floor, setFloor] = useState('')
  const [roomType, setRoomType] = useState('double')
  const [capacity, setCapacity] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [added, setAdded] = useState<number | null>(null)

  const complete =
    roomNumber.trim() !== '' &&
    floor.trim() !== '' &&
    roomType.trim() !== '' &&
    capacity.trim() !== ''

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault()
    setSubmitting(true)
    setError(null)
    setAdded(null)
    try {
      const result = await roomsApi.add({
        roomNumber: Number(roomNumber),
        floor: Number(floor),
        roomType,
        capacity: Number(capacity),
      })
      setAdded(result.roomNumber)
      setRoomNumber('')
      setFloor('')
      setCapacity('')
    } catch (e) {
      // A refused domain rule arrives as a 409 or 422 carrying a stable `code`. Showing the
      // server's message keeps the rule in one place instead of restating it in the UI.
      setError(e instanceof ApiError ? e.message : 'Could not add the room')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main className="page">
      <header>
        <h1>Room Management</h1>
        <p className="subtitle">Add a room to the hotel&rsquo;s inventory.</p>
      </header>

      <section className="card">
        <form onSubmit={onSubmit} className="form">
          <label>
            Room number
            <input
              type="number"
              value={roomNumber}
              onChange={(e) => setRoomNumber(e.target.value)}
              placeholder="101"
              required
            />
          </label>
          <label>
            Floor
            <input
              type="number"
              value={floor}
              onChange={(e) => setFloor(e.target.value)}
              placeholder="1"
              required
            />
          </label>
          <label>
            Room type
            <input
              value={roomType}
              onChange={(e) => setRoomType(e.target.value)}
              placeholder="double"
              required
            />
          </label>
          <label>
            Capacity
            <input
              type="number"
              value={capacity}
              onChange={(e) => setCapacity(e.target.value)}
              placeholder="2"
              required
            />
          </label>
          <button type="submit" disabled={submitting || !complete}>
            {submitting ? 'Adding…' : 'Add room'}
          </button>
        </form>
        {error && <p className="error">{error}</p>}
        {added !== null && <p className="success">Added room {added}</p>}
      </section>
    </main>
  )
}
