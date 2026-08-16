import { useCallback, useEffect, useState } from 'react'
import { ApiError } from '../../api/client'
import { ROOM_TYPES, roomsApi, type Room, type RoomType } from './api'

/**
 * Reference feature — the UI half of the "register room" slice.
 *
 * <p>Worth noting for every feature added after this one: writes and reads take different
 * paths. Registering a room returns as soon as the event is appended, but the list is served
 * by a projection that catches up asynchronously. Re-reading immediately after a write is
 * therefore not guaranteed to show it. Here the window is milliseconds and refetching is
 * honest and good enough; a UI that cannot tolerate any lag should render the write's own
 * result optimistically rather than pretend the read model is synchronous.
 */
export function RoomsPage() {
  const [rooms, setRooms] = useState<Room[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const [roomNumber, setRoomNumber] = useState('')
  const [roomType, setRoomType] = useState<RoomType>('DOUBLE')
  const [capacity, setCapacity] = useState(2)
  const [submitting, setSubmitting] = useState(false)

  const refresh = useCallback(async () => {
    try {
      setRooms(await roomsApi.list())
      setError(null)
    } catch (e) {
      setError(e instanceof Error ? e.message : 'Failed to load rooms')
    } finally {
      setLoading(false)
    }
  }, [])

  useEffect(() => {
    void refresh()
  }, [refresh])

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault()
    setSubmitting(true)
    setError(null)
    try {
      await roomsApi.register({ roomNumber, roomType, capacity })
      setRoomNumber('')
      await refresh()
    } catch (e) {
      // A rejected domain rule arrives as a 409 with a stable `code`. Showing the server's
      // message keeps the rule in one place instead of duplicating it in the UI.
      setError(e instanceof ApiError ? e.message : 'Failed to register room')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main className="page">
      <header>
        <h1>Rooms</h1>
        <p className="subtitle">Room inventory, projected from the event store.</p>
      </header>

      <section className="card">
        <h2>Register a room</h2>
        <form onSubmit={onSubmit} className="form">
          <label>
            Room number
            <input
              value={roomNumber}
              onChange={(e) => setRoomNumber(e.target.value)}
              placeholder="101"
              required
            />
          </label>
          <label>
            Type
            <select value={roomType} onChange={(e) => setRoomType(e.target.value as RoomType)}>
              {ROOM_TYPES.map((type) => (
                <option key={type} value={type}>
                  {type}
                </option>
              ))}
            </select>
          </label>
          <label>
            Capacity
            <input
              type="number"
              min={1}
              value={capacity}
              onChange={(e) => setCapacity(Number(e.target.value))}
              required
            />
          </label>
          <button type="submit" disabled={submitting || roomNumber.trim() === ''}>
            {submitting ? 'Registering…' : 'Register'}
          </button>
        </form>
        {error && <p className="error">{error}</p>}
      </section>

      <section className="card">
        <h2>Inventory</h2>
        {loading ? (
          <p className="muted">Loading…</p>
        ) : rooms.length === 0 ? (
          <p className="muted">No rooms registered yet.</p>
        ) : (
          <table>
            <thead>
              <tr>
                <th>Number</th>
                <th>Type</th>
                <th>Capacity</th>
              </tr>
            </thead>
            <tbody>
              {rooms.map((room) => (
                <tr key={room.roomId}>
                  <td>{room.roomNumber}</td>
                  <td>{room.roomType}</td>
                  <td>{room.capacity}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </main>
  )
}
