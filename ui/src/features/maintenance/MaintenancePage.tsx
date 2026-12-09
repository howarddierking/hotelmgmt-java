import { useCallback, useEffect, useState } from 'react'
import { api, ApiError } from '../../api/client'

interface CleaningJob {
  bookingId: string
  roomNumber: number
  guestCheckOut: string
  cleaningStatus: string
}

/**
 * The UI half of the `view_cleaning_schedule` and `ready_room` slices: the Manager's Maintenance UI.
 *
 * It lists the Cleaning Schedule, one job per booking by checkout date, and lets the Manager mark a
 * room clean by giving their name. Ready Room decides whether the room has anything to clean
 * (room-already-clean, room-not-found come back as a 409).
 *
 * The schedule is a read model, updated a moment after Room Readied is stored, so the screen
 * re-reads it after marking a room clean and shows that the room was readied until it catches up.
 */
export function MaintenancePage() {
  const [jobs, setJobs] = useState<CleaningJob[] | null>(null)
  const [loadError, setLoadError] = useState<string | null>(null)
  const [cleanedBy, setCleanedBy] = useState('')
  const [readying, setReadying] = useState<number | null>(null)
  const [readied, setReadied] = useState<number[]>([])
  const [error, setError] = useState<string | null>(null)

  const load = useCallback(async () => {
    try {
      const result = await api.get<{ jobs: CleaningJob[] }>('/api/cleaning-schedule')
      setJobs(result.jobs)
      setLoadError(null)
    } catch {
      setLoadError('Could not load the cleaning schedule')
    }
  }, [])

  useEffect(() => {
    void load()
  }, [load])

  async function onReady(roomNumber: number) {
    setReadying(roomNumber)
    setError(null)
    try {
      await api.post<void>(`/api/rooms/${roomNumber}/readied`, { cleanedBy: cleanedBy.trim() })
      setReadied((rooms) => [...rooms, roomNumber])
      void load()
    } catch (e) {
      setError(e instanceof ApiError ? e.message : 'Could not mark the room clean')
    } finally {
      setReadying(null)
    }
  }

  function status(job: CleaningJob) {
    return job.cleaningStatus === 'Needs cleaning' && readied.includes(job.roomNumber) ? 'Clean' : job.cleaningStatus
  }

  return (
    <main className="page">
      <header>
        <h1>Maintenance UI</h1>
        <p className="subtitle">The cleaning schedule, and marking rooms clean.</p>
      </header>

      <section className="card">
        <label>
          Cleaned by
          <input value={cleanedBy} onChange={(e) => setCleanedBy(e.target.value)} placeholder="Your name" />
        </label>
        {error && <p className="error">{error}</p>}
        {loadError && <p className="error">{loadError}</p>}
        {jobs !== null &&
          (jobs.length === 0 ? (
            <p className="muted">Nothing is scheduled.</p>
          ) : (
            <table>
              <thead>
                <tr>
                  <th>Room</th>
                  <th>Guest checks out</th>
                  <th>Status</th>
                  <th />
                </tr>
              </thead>
              <tbody>
                {jobs.map((job) => (
                  <tr key={job.bookingId}>
                    <td>{job.roomNumber}</td>
                    <td>{job.guestCheckOut}</td>
                    <td>{status(job)}</td>
                    <td>
                      {status(job) === 'Needs cleaning' && (
                        <button
                          type="button"
                          disabled={cleanedBy.trim() === '' || readying !== null}
                          onClick={() => void onReady(job.roomNumber)}
                        >
                          {readying === job.roomNumber ? 'Saving…' : 'Mark clean'}
                        </button>
                      )}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          ))}
        <button type="button" className="secondary" onClick={() => void load()}>
          Refresh
        </button>
      </section>
    </main>
  )
}
