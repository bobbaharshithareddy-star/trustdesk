// Small shared UI pieces.
export function Chip({ kind = 'neutral', children, title }) {
  return <span className={`chip chip-${kind}`} title={title}>{children}</span>
}

const PRIORITY_KIND = { urgent: 'danger', high: 'warn', medium: 'info', low: 'neutral' }
export function PriorityChip({ value }) {
  if (!value) return <Chip>untriaged</Chip>
  return <Chip kind={PRIORITY_KIND[value] || 'neutral'}>{value}</Chip>
}

const STATUS_KIND = {
  approval_required: 'warn', executed: 'ok', rejected: 'danger', failed: 'danger', requested: 'info',
  generated: 'ok', escalated: 'warn', approved: 'ok', triaged: 'info', open: 'neutral', pass: 'ok',
  flagged: 'warn', attack_detected: 'danger', completed: 'ok', running: 'info', blocked: 'danger',
}
export function StatusChip({ value }) {
  return <Chip kind={STATUS_KIND[value] || 'neutral'}>{(value || '').replaceAll('_', ' ')}</Chip>
}

export function Section({ title, right, children, className = '' }) {
  return (
    <section className={`card ${className}`}>
      <div className="card-head">
        <h3>{title}</h3>
        {right}
      </div>
      {children}
    </section>
  )
}

export function Json({ value }) {
  return <pre className="json">{JSON.stringify(value, null, 2)}</pre>
}

export function ErrorBox({ error }) {
  if (!error) return null
  return (
    <div className="alert error">
      <strong>{error.code || 'Error'}:</strong> {error.message}
      {error.details?.length > 0 && <ul>{error.details.map((d, i) => <li key={i}>{d}</li>)}</ul>}
    </div>
  )
}

/** Renders draft text with [KB-...] tags as clickable citation chips. */
export function CitedText({ text, onCite }) {
  const parts = (text || '').split(/(\[KB-[A-Z0-9-]+\])/g)
  return (
    <div className="draft-body">
      {parts.map((p, i) => {
        const m = p.match(/^\[(KB-[A-Z0-9-]+)\]$/)
        if (m) return <button key={i} className="cite" onClick={() => onCite?.(m[1])}>{m[1]}</button>
        return <span key={i}>{p}</span>
      })}
    </div>
  )
}
