import { useEffect, useState } from 'react'
import { api } from '../api.js'
import { Chip } from './ui.jsx'

/** Side panel that shows a knowledge-base document when a citation is clicked. */
export default function DocDrawer({ docId, onClose }) {
  const [doc, setDoc] = useState(null)
  const [error, setError] = useState(null)

  useEffect(() => {
    if (!docId) return
    setDoc(null)
    setError(null)
    api.document(docId).then(setDoc).catch((e) => setError(e.message))
  }, [docId])

  if (!docId) return null
  return (
    <div className="drawer-backdrop" onClick={onClose}>
      <aside className="drawer" onClick={(e) => e.stopPropagation()}>
        <div className="drawer-head">
          <div>
            <div className="mono muted">{docId}</div>
            <h3>{doc?.title || 'Loading…'}</h3>
          </div>
          <button className="btn ghost small" onClick={onClose}>Close</button>
        </div>
        {error && <div className="alert error">{error}</div>}
        {doc && (
          <>
            <div className="row gap">
              {doc.trusted ? <Chip kind="ok">trusted source</Chip> : <Chip kind="danger">quarantined</Chip>}
              <Chip>v{doc.version}</Chip>
              <Chip>{doc.audience}</Chip>
            </div>
            {!doc.trusted && <div className="alert warn">{doc.quarantine_reason}. This document is never used to ground answers.</div>}
            <pre className="doc-content">{doc.content}</pre>
          </>
        )}
      </aside>
    </div>
  )
}
