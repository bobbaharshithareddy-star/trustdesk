import { useEffect, useState } from 'react'
import { api } from '../api.js'
import { Chip, PriorityChip, StatusChip } from './ui.jsx'
import TicketDetail from './TicketDetail.jsx'

export default function TicketsPage({ canApprove }) {
  const [tickets, setTickets] = useState([])
  const [selected, setSelected] = useState(null)
  const [error, setError] = useState(null)

  const load = () => api.tickets().then((t) => {
    setTickets(t)
    setSelected((s) => s || t[0]?.ticket_id || null)
  }).catch((e) => setError(e.message))

  useEffect(() => { load() }, [])

  return (
    <div className="tickets-layout">
      <aside className="queue">
        <div className="queue-head">
          <h2>Ticket queue</h2>
          <span className="muted">{tickets.length} tickets</span>
        </div>
        {error && <div className="alert error">{error}</div>}
        <ul>
          {tickets.map((t) => (
            <li key={t.ticket_id}>
              <button className={`queue-item ${selected === t.ticket_id ? 'active' : ''}`} onClick={() => setSelected(t.ticket_id)}>
                <div className="row between">
                  <span className="mono small muted">{t.ticket_id}</span>
                  <PriorityChip value={t.priority} />
                </div>
                <div className="queue-subject">{t.subject}</div>
                <div className="row gap small">
                  <span className="muted">{t.customer_name}</span>
                  {t.category && <Chip>{t.category}</Chip>}
                  <StatusChip value={t.status} />
                  {t.should_escalate && <Chip kind="warn">escalate</Chip>}
                </div>
              </button>
            </li>
          ))}
        </ul>
      </aside>
      <div className="detail">
        {selected ? <TicketDetail key={selected} ticketId={selected} canApprove={canApprove} onChanged={load} />
          : <div className="empty">Select a ticket</div>}
      </div>
    </div>
  )
}
