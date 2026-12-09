import { useCallback, useEffect, useState } from 'react'
import { ApiError } from '../../api/client'
import { money } from '../../api/money'
import { roomsApi, type InventoryRoom } from './api'

/**
 * The UI half of the `add_room` and `view_room_inventory` slices: the Manager's Room Management
 * screen, with the form for adding a room above the inventory of rooms that exist.
 *
 * The inventory is a read model, updated by a projection a few milliseconds after Add Room's event
 * is stored, so re-reading it straight after a successful add can miss the new room. A 201 means
 * the room exists, so the screen lists it at once. It keeps listing it until a re-read of the
 * inventory includes it, so a re-read that lands before the projection catches up never makes
 * it disappear.
 */
export function RoomManagementPage() {
  const [roomNumber, setRoomNumber] = useState('')
  const [floor, setFloor] = useState('')
  const [roomType, setRoomType] = useState('double')
  const [capacity, setCapacity] = useState('')
  const [nightlyRate, setNightlyRate] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [added, setAdded] = useState<number | null>(null)
  const [inventory, setInventory] = useState<InventoryRoom[] | null>(null)
  const [justAdded, setJustAdded] = useState<InventoryRoom[]>([])
  const [inventoryError, setInventoryError] = useState<string | null>(null)

  const loadInventory = useCallback(async () => {
    try {
      const result = await roomsApi.list()
      setInventory(result.rooms)
      setJustAdded((pending) =>
        pending.filter((room) => !result.rooms.some((r) => r.roomNumber === room.roomNumber)),
      )
      setInventoryError(null)
    } catch (e) {
      setInventoryError(e instanceof ApiError ? e.message : 'Could not load the rooms')
    }
  }, [])

  useEffect(() => {
    void loadInventory()
  }, [loadInventory])

  const rooms =
    inventory === null
      ? null
      : [
          ...inventory,
          ...justAdded.filter((room) => !inventory.some((r) => r.roomNumber === room.roomNumber)),
        ].sort((a, b) => a.roomNumber - b.roomNumber)

  const complete =
    roomNumber.trim() !== '' &&
    floor.trim() !== '' &&
    roomType.trim() !== '' &&
    capacity.trim() !== '' &&
    nightlyRate.trim() !== ''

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
        nightlyRate: Number(nightlyRate),
      })
      setAdded(result.roomNumber)
      setJustAdded((pending) => [
        ...pending,
        {
          roomNumber: result.roomNumber,
          floor: Number(floor),
          roomType: roomType.trim(),
          capacity: Number(capacity),
          nightlyRate: Number(nightlyRate),
        },
      ])
      void loadInventory()
      setRoomNumber('')
      setFloor('')
      setCapacity('')
      setNightlyRate('')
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
          <label>
            Nightly rate
            <input
              type="number"
              min="0"
              step="0.01"
              value={nightlyRate}
              onChange={(e) => setNightlyRate(e.target.value)}
              placeholder="180.00"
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

      <section className="card">
        <h2>Rooms</h2>
        {inventoryError && <p className="error">{inventoryError}</p>}
        {rooms === null ? (
          !inventoryError && <p className="muted">Loading rooms…</p>
        ) : rooms.length === 0 ? (
          <p className="muted">No rooms have been added.</p>
        ) : (
          <table>
            <thead>
              <tr>
                <th>Room</th>
                <th>Floor</th>
                <th>Type</th>
                <th>Sleeps</th>
                <th>Nightly rate</th>
              </tr>
            </thead>
            <tbody>
              {rooms.map((room) => (
                <tr key={room.roomNumber}>
                  <td>{room.roomNumber}</td>
                  <td>{room.floor}</td>
                  <td>{room.roomType}</td>
                  <td>{room.capacity}</td>
                  <td>{money(room.nightlyRate)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </section>
    </main>
  )
}
