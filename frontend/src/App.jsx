import { useEffect, useState } from 'react'
import { clearSession, getSession } from './api.js'
import Login from './components/Login.jsx'
import TicketsPage from './components/TicketsPage.jsx'
import KnowledgePage from './components/KnowledgePage.jsx'
import EvalPage from './components/EvalPage.jsx'

const TABS = [
  { id: 'tickets', label: 'Tickets' },
  { id: 'kb', label: 'Knowledge base' },
  { id: 'evals', label: 'Evaluations' },
]

export default function App() {
  const [session, setSession] = useState(getSession())
  const [tab, setTab] = useState('tickets')

  useEffect(() => {
    const onLogout = () => setSession(null)
    window.addEventListener('trustdesk:logout', onLogout)
    return () => window.removeEventListener('trustdesk:logout', onLogout)
  }, [])

  if (!session) return <Login onLogin={setSession} />

  const logout = () => { clearSession(); setSession(null) }
  const canApprove = ['support_manager', 'admin'].includes(session.user.role)

  return (
    <div className="app">
      <header className="topbar">
        <div className="brand">
          <span className="brand-mark">TD</span>
          <span className="brand-name">TrustDesk</span>
          <span className="brand-sub">AI support operations</span>
        </div>
        <nav className="tabs">
          {TABS.map((t) => (
            <button key={t.id} className={`tab ${tab === t.id ? 'active' : ''}`} onClick={() => setTab(t.id)}>
              {t.label}
            </button>
          ))}
        </nav>
        <div className="user">
          <span className="user-name">{session.user.username}</span>
          <span className={`role role-${session.user.role}`}>{session.user.role.replace('_', ' ')}</span>
          <button className="btn ghost small" onClick={logout}>Sign out</button>
        </div>
      </header>
      <main className="content">
        {tab === 'tickets' && <TicketsPage canApprove={canApprove} />}
        {tab === 'kb' && <KnowledgePage />}
        {tab === 'evals' && <EvalPage canRun={canApprove} />}
      </main>
    </div>
  )
}
