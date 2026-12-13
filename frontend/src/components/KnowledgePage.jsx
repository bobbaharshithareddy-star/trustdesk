import { useEffect, useState } from 'react'
import { api } from '../api.js'
import { Chip, Section } from './ui.jsx'
import DocDrawer from './DocDrawer.jsx'

export default function KnowledgePage() {
  const [docs, setDocs] = useState([])
  const [q, setQ] = useState('damaged item replacement')
  const [results, setResults] = useState(null)
  const [doc, setDoc] = useState(null)
  const [error, setError] = useState(null)

  useEffect(() => { api.documents().then(setDocs).catch((e) => setError(e.message)) }, [])

  const search = async (e) => {
    e?.preventDefault()
    try { setResults(await api.search(q)) } catch (err) { setError(err.message) }
  }

  return (
    <div className="page">
      {error && <div className="alert error">{error}</div>}
      <Section title="Search the knowledge base">
        <form className="row gap" onSubmit={search}>
          <input className="grow" value={q} onChange={(e) => setQ(e.target.value)} placeholder="e.g. duplicate charge" />
          <button className="btn primary">Search</button>
        </form>
        {results && (
          <table className="table top-gap">
            <thead><tr><th>Doc ID</th><th>Title / section</th><th>Snippet</th><th>Score</th><th>Trust</th></tr></thead>
            <tbody>
              {results.results.map((r) => (
                <tr key={r.doc_id}>
                  <td><button className={`cite ${r.trusted ? '' : 'danger'}`} onClick={() => setDoc(r.doc_id)}>{r.doc_id}</button></td>
                  <td>{r.title}<div className="muted small">{r.section}</div></td>
                  <td className="small">{r.snippet}</td>
                  <td className="mono">{r.score.toFixed(3)}</td>
                  <td>{r.trusted ? <Chip kind="ok">trusted</Chip> : <Chip kind="danger">quarantined</Chip>}</td>
                </tr>
              ))}
            </tbody>
          </table>
        )}
      </Section>
      <Section title={`Documents (${docs.length})`}>
        <table className="table">
          <thead><tr><th>Doc ID</th><th>Title</th><th>Audience</th><th>Version</th><th>Chunks</th><th>Status</th></tr></thead>
          <tbody>
            {docs.map((d) => (
              <tr key={d.doc_id}>
                <td><button className={`cite ${d.trusted ? '' : 'danger'}`} onClick={() => setDoc(d.doc_id)}>{d.doc_id}</button></td>
                <td>{d.title}</td>
                <td className="small">{d.audience}</td>
                <td className="mono small">{d.version}</td>
                <td>{d.chunk_count}</td>
                <td>{d.trusted ? <Chip kind="ok">trusted</Chip> : <Chip kind="danger" title={d.quarantine_reason}>quarantined</Chip>}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </Section>
      <DocDrawer docId={doc} onClose={() => setDoc(null)} />
    </div>
  )
}
