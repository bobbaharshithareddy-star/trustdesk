import { useState } from 'react'
import { api, saveSession } from '../api.js'

const DEMO_USERS = [
  { username: 'agent', password: 'agent123', label: 'Support agent', hint: 'triage, drafts, request actions' },
  { username: 'manager', password: 'manager123', label: 'Support manager', hint: 'approves sensitive actions, runs evals' },
  { username: 'admin', password: 'admin123', label: 'Admin', hint: 'everything, incl. KB ingestion' },
]

export default function Login({ onLogin }) {
  const [username, setUsername] = useState('manager')
  const [password, setPassword] = useState('manager123')
  const [error, setError] = useState(null)
  const [busy, setBusy] = useState(false)

  async function submit(u = username, p = password) {
    setBusy(true)
    setError(null)
    try {
      const res = await api.login(u, p)
      saveSession(res.token, res.user)
      onLogin({ token: res.token, user: res.user })
    } catch (e) {
      setError(e.message)
    } finally {
      setBusy(false)
    }
  }

  return (
    <div className="login-wrap">
      <div className="login-card">
        <div className="brand big">
          <span className="brand-mark">TD</span>
          <span className="brand-name">TrustDesk</span>
        </div>
        <p className="muted">Grounded answers, guarded actions, full audit trail.</p>
        <form onSubmit={(e) => { e.preventDefault(); submit() }}>
          <label>Username<input value={username} onChange={(e) => setUsername(e.target.value)} autoComplete="username" /></label>
          <label>Password<input type="password" value={password} onChange={(e) => setPassword(e.target.value)} autoComplete="current-password" /></label>
          {error && <div className="alert error">{error}</div>}
          <button className="btn primary full" disabled={busy}>{busy ? 'Signing in…' : 'Sign in'}</button>
        </form>
        <div className="demo-users">
          <div className="label">Demo accounts</div>
          {DEMO_USERS.map((u) => (
            <button key={u.username} className="demo-user" onClick={() => submit(u.username, u.password)} disabled={busy}>
              <strong>{u.label}</strong>
              <span>{u.username} / {u.password} · {u.hint}</span>
            </button>
          ))}
        </div>
      </div>
    </div>
  )
}
