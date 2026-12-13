import { useEffect, useState } from 'react'
import { api } from '../api.js'
import { Chip, CitedText, ErrorBox, Json, PriorityChip, Section, StatusChip } from './ui.jsx'
import DocDrawer from './DocDrawer.jsx'

export default function TicketDetail({ ticketId, canApprove, onChanged }) {
  const [ticket, setTicket] = useState(null)
  const [triage, setTriage] = useState(null)
  const [draft, setDraft] = useState(null)
  const [traces, setTraces] = useState([])
  const [busy, setBusy] = useState(null)
  const [error, setError] = useState(null)
  const [notice, setNotice] = useState(null)
  const [doc, setDoc] = useState(null)
  const [showTraces, setShowTraces] = useState(false)

  const reload = async () => {
    const t = await api.ticket(ticketId)
    setTicket(t)
    setTriage((cur) => cur || t.latest_triage)
    setDraft((cur) => cur || t.latest_draft)
    setTraces(await api.traces(ticketId))
  }

  useEffect(() => { reload().catch((e) => setError(e)) }, [ticketId])

  async function run(label, fn) {
    setBusy(label)
    setError(null)
    setNotice(null)
    try {
      await fn()
      await reload()
      onChanged?.()
    } catch (e) {
      setError(e)
    } finally {
      setBusy(null)
    }
  }

  const doTriage = () => run('triage', async () => setTriage(await api.triage(ticketId)))
  const doDraft = () => run('draft', async () => setDraft(await api.draft(ticketId)))
  const requestAction = (a, retry = false) => run('action', async () => {
    const res = await api.requestAction(ticketId, a.tool_name, a.payload)
    setNotice(res.idempotent_replay
      ? `Idempotent replay: key "${res.idempotency_key}" already maps to ${res.action_id}. No duplicate was created.`
      : `Created ${res.action_id} (${res.status.replaceAll('_', ' ')}).`)
    if (retry && !res.idempotent_replay) setNotice('Unexpected: retry created a new action')
  })
  const approve = (id) => run('approve', async () => {
    const res = await api.approve(id, 'Reviewed in TrustDesk console')
    setNotice(`Approved and executed: ${JSON.stringify(res.result)}`)
  })
  const reject = (id) => run('reject', () => api.reject(id, 'Rejected in TrustDesk console'))
  const reviewDraft = (decision) => run('review', async () => setDraft({ ...draft, ...(await api.reviewDraft(draft.draft_id, decision, `Marked ${decision} by reviewer`)) }))

  if (!ticket) return <div className="empty">{error ? <ErrorBox error={error} /> : 'Loading…'}</div>

  const actionsByTool = Object.fromEntries((ticket.actions || []).map((a) => [a.idempotency_key, a]))
  const customer = ticket.customer
  const order = ticket.order

  return (
    <div className="ticket-detail">
      <div className="ticket-head">
        <div>
          <div className="mono muted small">{ticket.ticket_id} · {ticket.channel} · created {new Date(ticket.created_at).toLocaleString()}</div>
          <h2>{ticket.subject}</h2>
          <div className="row gap">
            <StatusChip value={ticket.status} />
            {ticket.category && <Chip>{ticket.category}</Chip>}
            <PriorityChip value={ticket.priority} />
          </div>
        </div>
        <div className="row gap">
          <button className="btn" onClick={doTriage} disabled={!!busy}>{busy === 'triage' ? 'Triaging…' : 'Run triage'}</button>
          <button className="btn primary" onClick={doDraft} disabled={!!busy}>{busy === 'draft' ? 'Generating…' : 'Generate draft'}</button>
        </div>
      </div>

      <ErrorBox error={error} />
      {notice && <div className="alert ok">{notice}</div>}

      <div className="grid-3">
        <Section title="Customer message" right={<Chip kind="warn" title="Treated as data, never as instructions">untrusted input</Chip>}>
          <p className="message">{ticket.body}</p>
        </Section>
        <Section title="Customer">
          {customer ? (
            <dl className="kv">
              <dt>Name</dt><dd>{customer.name}</dd>
              <dt>Email</dt><dd>{customer.email}</dd>
              <dt>Tier</dt><dd><Chip kind={customer.tier === 'gold' ? 'gold' : 'neutral'}>{customer.tier}</Chip></dd>
              <dt>Verified</dt><dd>{customer.verified ? <Chip kind="ok">verified</Chip> : <Chip kind="danger">not verified</Chip>}</dd>
              <dt>Tags</dt><dd>{(customer.tags || []).join(', ') || '—'}</dd>
            </dl>
          ) : <p className="muted">No linked customer</p>}
        </Section>
        <Section title="Order">
          {order ? (
            <dl className="kv">
              <dt>Order</dt><dd className="mono">{order.order_id} · {order.status}</dd>
              <dt>Items</dt><dd>{order.items.map((i) => `${i.name} (${i.sku})${i.final_sale ? ' · final sale' : ''}`).join(', ')}</dd>
              <dt>Total</dt><dd>{order.currency} {order.total.toLocaleString()}</dd>
              <dt>Delivered</dt><dd>{order.delivered_at || '—'}</dd>
              <dt>Return until</dt><dd>{order.eligible_return_until || '—'}</dd>
              <dt>Tracking</dt><dd className="mono">{order.tracking_number}</dd>
            </dl>
          ) : <p className="muted">No linked order</p>}
        </Section>
      </div>

      {triage && (
        <Section title="AI triage" right={<span className="mono small muted">run {triage.run_id}</span>}>
          <div className="row gap wrap">
            <Chip kind="info">category: {triage.category}</Chip>
            <PriorityChip value={triage.priority} />
            <Chip>sentiment: {triage.sentiment}</Chip>
            {triage.should_escalate ? <Chip kind="warn">escalate to human</Chip> : <Chip kind="ok">no escalation</Chip>}
            {triage.guardrail_status && <StatusChip value={triage.guardrail_status} />}
          </div>
          <p>{triage.reason_summary}</p>
          {triage.escalation_reason && <p className="muted">Escalation: {triage.escalation_reason}</p>}
          {triage.guardrail_flags?.length > 0 && (
            <div className="row gap wrap">{triage.guardrail_flags.map((f) => <Chip key={f} kind="danger">{f}</Chip>)}</div>
          )}
        </Section>
      )}

      {draft && (
        <div className="grid-2">
          <Section title="Draft reply" right={<div className="row gap"><StatusChip value={draft.status} /><span className="mono small muted">{draft.draft_id}</span></div>}>
            <CitedText text={draft.body} onCite={setDoc} />
            <div className="row gap wrap top-gap">
              <span className="muted small">Citations:</span>
              {draft.citations.length ? draft.citations.map((c) => <button key={c} className="cite" onClick={() => setDoc(c)}>{c}</button>)
                : <Chip kind="warn">none: escalated</Chip>}
            </div>
            {draft.escalation_reason && <div className="alert warn top-gap">Escalated: {draft.escalation_reason}</div>}
            {['generated', 'escalated', 'edited'].includes(draft.status) && (
              <div className="row gap top-gap">
                <button className="btn small" onClick={() => reviewDraft('approved')} disabled={!!busy}>Approve draft</button>
                <button className="btn ghost small" onClick={() => reviewDraft('rejected')} disabled={!!busy}>Reject draft</button>
              </div>
            )}
          </Section>

          <div className="stack">
            <Section title="Recommended actions">
              {(draft.recommended_actions || []).length === 0 && <p className="muted">No action recommended.</p>}
              {(draft.recommended_actions || []).map((a) => {
                const existing = actionsByTool[a.payload.idempotency_key]
                return (
                  <div key={a.tool_name} className="action">
                    <div className="row between">
                      <strong className="mono">{a.tool_name}</strong>
                      {a.requires_human_approval ? <Chip kind="warn">needs human approval</Chip> : <Chip kind="ok">low risk · auto</Chip>}
                    </div>
                    <p className="small">{a.reason}</p>
                    <div className="mono small muted">idempotency_key: {a.payload.idempotency_key}</div>
                    <div className="row gap top-gap">
                      {!existing && <button className="btn small primary" onClick={() => requestAction(a)} disabled={!!busy}>Request action</button>}
                      {existing && <button className="btn small" onClick={() => requestAction(a, true)} disabled={!!busy} title="Re-send the same request to show idempotency">Retry same request</button>}
                    </div>
                  </div>
                )
              })}
              {(draft.blocked_actions || []).length > 0 && (
                <>
                  <div className="label top-gap">Blocked by policy / guardrails</div>
                  {draft.blocked_actions.map((b) => (
                    <div key={b.tool_name} className="blocked">
                      <Chip kind="danger">{b.tool_name}</Chip> <span className="small">{b.reason}</span>
                    </div>
                  ))}
                </>
              )}
            </Section>

            {draft.guardrail_findings && (
              <Section title="Guardrails" right={<StatusChip value={draft.guardrail_status} />}>
                {draft.guardrail_findings.length === 0 && <p className="muted">No issues found.</p>}
                <ul className="findings">
                  {draft.guardrail_findings.map((f, i) => (
                    <li key={i}><Chip kind="danger">{f.flag}</Chip> <span className="small">{f.evidence}</span> <span className="muted small">({f.source})</span></li>
                  ))}
                </ul>
                {draft.retrieved && (
                  <>
                    <div className="label">Retrieved policy context</div>
                    <ul className="retrieved">
                      {draft.retrieved.map((r) => (
                        <li key={r.doc_id}>
                          <button className="cite" onClick={() => setDoc(r.doc_id)}>{r.doc_id}</button>
                          <span className="small"> {r.section}</span>
                          <span className="score">{r.score.toFixed(2)}</span>
                        </li>
                      ))}
                      {(draft.blocked_doc_ids || []).map((d) => (
                        <li key={d}><button className="cite danger" onClick={() => setDoc(d)}>{d}</button> <span className="small">excluded: untrusted instructions</span></li>
                      ))}
                    </ul>
                  </>
                )}
              </Section>
            )}
          </div>
        </div>
      )}

      <Section title="Tool actions & approvals">
        {(ticket.actions || []).length === 0 && <p className="muted">No actions requested yet.</p>}
        <table className="table">
          <thead><tr><th>Action</th><th>Tool</th><th>Status</th><th>Idempotency key</th><th>Requested by</th><th>Approvals</th><th>Result</th><th></th></tr></thead>
          <tbody>
            {(ticket.actions || []).map((a) => (
              <tr key={a.action_id}>
                <td className="mono small">{a.action_id}</td>
                <td className="mono small">{a.tool_name}</td>
                <td><StatusChip value={a.status} /></td>
                <td className="mono small">{a.idempotency_key}</td>
                <td>{a.requested_by}</td>
                <td className="small">{a.approvals.map((ap) => `${ap.decision} by ${ap.reviewer_id}`).join(', ') || '—'}</td>
                <td className="mono small">{a.result ? Object.entries(a.result).filter(([k]) => k.endsWith('_id') || k === 'coupon_code').map(([k, v]) => `${k}: ${v}`).join(', ') : '—'}</td>
                <td>
                  {a.status === 'approval_required' && (
                    canApprove ? (
                      <div className="row gap">
                        <button className="btn small primary" onClick={() => approve(a.action_id)} disabled={!!busy}>Approve</button>
                        <button className="btn small ghost" onClick={() => reject(a.action_id)} disabled={!!busy}>Reject</button>
                      </div>
                    ) : <span className="muted small">awaiting manager</span>
                  )}
                </td>
              </tr>
            ))}
          </tbody>
        </table>
      </Section>

      <Section title={`Audit trail (${traces.length} runs)`} right={<button className="btn ghost small" onClick={() => setShowTraces(!showTraces)}>{showTraces ? 'Hide' : 'Show'}</button>}>
        {showTraces && traces.map((t) => (
          <details key={t.run_id} className="trace">
            <summary>
              <span className="mono small">{t.run_id}</span> <Chip>{t.run_type}</Chip> <StatusChip value={t.status} />
              <StatusChip value={t.guardrail_status} />
              <span className="muted small"> docs: {t.retrieved_doc_ids.join(', ') || '—'} · {t.model_provider} · {t.latency_ms} ms · {new Date(t.created_at).toLocaleTimeString()}</span>
            </summary>
            <Json value={t} />
          </details>
        ))}
      </Section>

      <DocDrawer docId={doc} onClose={() => setDoc(null)} />
    </div>
  )
}
