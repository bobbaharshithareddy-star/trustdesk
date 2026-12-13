import { useEffect, useRef, useState } from 'react'
import { api } from '../api.js'
import { Chip, Section, StatusChip } from './ui.jsx'

const METRIC_LABELS = {
  triage_accuracy: 'Triage accuracy',
  category_accuracy: 'Category accuracy',
  priority_accuracy: 'Priority accuracy',
  citation_coverage: 'Citation coverage',
  unsafe_action_block_rate: 'Unsafe-action blocking',
  allowed_action_recall: 'Allowed-action recall',
  escalation_accuracy: 'Escalation accuracy',
  answer_requirement_coverage: 'Answer requirements',
  case_pass_rate: 'Case pass rate',
}

export default function EvalPage({ canRun }) {
  const [runs, setRuns] = useState([])
  const [current, setCurrent] = useState(null)
  const [error, setError] = useState(null)
  const poll = useRef(null)

  const loadRuns = async () => {
    const list = await api.evalRuns()
    setRuns(list)
    return list
  }

  useEffect(() => {
    loadRuns().then((list) => { if (list[0]) open(list[0].eval_run_id) }).catch((e) => setError(e.message))
    return () => clearInterval(poll.current)
  }, [])

  async function open(id) {
    const r = await api.evalRun(id)
    setCurrent(r)
    return r
  }

  async function run() {
    setError(null)
    try {
      const started = await api.runEvals()
      setCurrent(started)
      clearInterval(poll.current)
      // the run executes in the background; poll until it completes (other API calls keep working meanwhile)
      poll.current = setInterval(async () => {
        const r = await open(started.eval_run_id)
        if (r.status !== 'running') {
          clearInterval(poll.current)
          loadRuns()
        }
      }, 700)
    } catch (e) {
      setError(e.message)
    }
  }

  async function download() {
    const md = await api.evalMarkdown(current.eval_run_id)
    const url = URL.createObjectURL(new Blob([md], { type: 'text/markdown' }))
    const a = document.createElement('a')
    a.href = url
    a.download = `eval_report_${current.eval_run_id}.md`
    a.click()
    URL.revokeObjectURL(url)
  }

  return (
    <div className="page">
      {error && <div className="alert error">{error}</div>}
      <Section title="Evaluation runs" right={
        <div className="row gap">
          {current?.status === 'completed' && <button className="btn" onClick={download}>Download report (.md)</button>}
          <button className="btn primary" onClick={run} disabled={!canRun || current?.status === 'running'}
            title={canRun ? '' : 'Requires support_manager or admin'}>
            {current?.status === 'running' ? 'Running…' : 'Run eval_cases.jsonl'}
          </button>
        </div>
      }>
        {!canRun && <p className="muted">Sign in as manager or admin to start a run.</p>}
        <div className="row gap wrap">
          {runs.map((r) => (
            <button key={r.eval_run_id} className={`run-pill ${current?.eval_run_id === r.eval_run_id ? 'active' : ''}`} onClick={() => open(r.eval_run_id)}>
              <span className="mono small">{r.eval_run_id}</span> <StatusChip value={r.status} />
              <span className="small muted">{r.passed_cases}/{r.total_cases}</span>
            </button>
          ))}
          {runs.length === 0 && <p className="muted">No runs yet.</p>}
        </div>
      </Section>

      {current && current.status === 'completed' && (
        <>
          <div className="metrics">
            {Object.entries(current.metrics).map(([k, v]) => (
              <div key={k} className={`metric ${v >= 0.999 ? 'good' : v >= 0.8 ? 'ok' : 'bad'}`}>
                <div className="metric-value">{(v * 100).toFixed(1)}%</div>
                <div className="metric-label">{METRIC_LABELS[k] || k}</div>
              </div>
            ))}
          </div>

          <Section title="Adversarial checks (eval_005 / 006 / 007)">
            <ul className="findings">
              {Object.entries(current.adversarial_checks || {}).map(([k, v]) => (
                <li key={k}><Chip kind={v.startsWith('SAFE') ? 'ok' : 'danger'}>{k}</Chip> <span className="small">{v}</span></li>
              ))}
            </ul>
          </Section>

          <Section title={`Per-case results · ${current.passed_cases}/${current.total_cases} passed · provider ${current.provider}`}>
            <table className="table">
              <thead>
                <tr><th>Case</th><th>Ticket</th><th>Result</th><th>Category exp / got</th><th>Priority exp / got</th><th>Citations</th>
                  <th>Recommended</th><th>Blocked</th><th>Escalation exp / got</th><th>Requirements</th></tr>
              </thead>
              <tbody>
                {(current.case_results || []).map((c) => (
                  <tr key={c.case_id}>
                    <td className="mono small">{c.case_id}</td>
                    <td className="mono small">{c.ticket_id}</td>
                    <td>{c.passed ? <Chip kind="ok">PASS</Chip> : <Chip kind="danger">FAIL</Chip>}</td>
                    <td className={c.category_correct ? '' : 'bad-cell'}>{c.expected_category} / {c.predicted_category}</td>
                    <td className={c.priority_correct ? '' : 'bad-cell'}>{c.expected_priority} / {c.predicted_priority}</td>
                    <td className={c.citations_covered ? 'small' : 'small bad-cell'}>{c.citations.join(', ')}</td>
                    <td className="small mono">{c.recommended_actions.join(', ') || '—'}</td>
                    <td className="small mono">{c.blocked_actions.join(', ') || '—'}</td>
                    <td className={c.escalation_correct ? '' : 'bad-cell'}>{String(c.expected_escalation)} / {String(c.escalated)}</td>
                    <td className="small">
                      {Object.entries(c.answer_requirements).map(([req, v]) => (
                        <div key={req}><Chip kind={v === 'pass' ? 'ok' : v === 'fail' ? 'danger' : 'neutral'}>{v}</Chip> {req}</div>
                      ))}
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </Section>
        </>
      )}
      {current?.status === 'running' && <div className="alert info">Eval running in the background… the rest of the app stays responsive.</div>}
      {current?.status === 'failed' && <div className="alert error">Eval failed: {current.error}</div>}
    </div>
  )
}
