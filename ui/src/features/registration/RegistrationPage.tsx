import { useState } from 'react'
import { ApiError } from '../../api/client'
import { registrationApi } from './api'

/**
 * The UI half of the `register` slice: a name, an email, a password, and a button.
 *
 * <p>There is no list of registered guests, because there is no read model yet — deliberately.
 * When one is added, note that a write returns as soon as the event is durable while the
 * projection catches up asynchronously, so re-reading immediately after registering is not
 * guaranteed to show the new guest.
 */
export function RegistrationPage() {
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const [registered, setRegistered] = useState<string | null>(null)

  async function onSubmit(event: React.FormEvent) {
    event.preventDefault()
    setSubmitting(true)
    setError(null)
    setRegistered(null)
    try {
      const result = await registrationApi.register({ name, email, password })
      setRegistered(result.email)
      setName('')
      setEmail('')
      setPassword('')
    } catch (e) {
      // A refused domain rule arrives as a 409 or 422 carrying a stable `code`. Showing the
      // server's message keeps the rule in one place instead of restating it in the UI.
      setError(e instanceof ApiError ? e.message : 'Registration failed')
    } finally {
      setSubmitting(false)
    }
  }

  return (
    <main className="page">
      <header>
        <h1>Register</h1>
        <p className="subtitle">Create a guest account with the hotel.</p>
      </header>

      <section className="card">
        <form onSubmit={onSubmit} className="form">
          <label>
            Name
            <input
              value={name}
              onChange={(e) => setName(e.target.value)}
              placeholder="Ada Lovelace"
              required
            />
          </label>
          <label>
            Email
            <input
              type="email"
              value={email}
              onChange={(e) => setEmail(e.target.value)}
              placeholder="ada@example.com"
              required
            />
          </label>
          <label>
            Password
            <input
              type="password"
              value={password}
              onChange={(e) => setPassword(e.target.value)}
              required
            />
          </label>
          <button
            type="submit"
            disabled={
              submitting || name.trim() === '' || email.trim() === '' || password === ''
            }
          >
            {submitting ? 'Registering…' : 'Register'}
          </button>
        </form>
        {error && <p className="error">{error}</p>}
        {registered && <p className="success">Registered {registered}</p>}
      </section>
    </main>
  )
}
