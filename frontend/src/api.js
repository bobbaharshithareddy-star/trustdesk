// Thin fetch wrapper: adds the bearer token and turns API errors into readable exceptions.
const TOKEN_KEY = 'trustdesk.token'
const USER_KEY = 'trustdesk.user'

export function getSession() {
  try {
    const token = localStorage.getItem(TOKEN_KEY)
    const user = JSON.parse(localStorage.getItem(USER_KEY) || 'null')
    return token && user ? { token, user } : null
  } catch {
    return null
  }
}

export function saveSession(token, user) {
  try {
    localStorage.setItem(TOKEN_KEY, token)
    localStorage.setItem(USER_KEY, JSON.stringify(user))
  } catch { /* storage unavailable: session lives in memory only */ }
}

export function clearSession() {
  try {
    localStorage.removeItem(TOKEN_KEY)
    localStorage.removeItem(USER_KEY)
  } catch { /* ignore */ }
}

export class ApiError extends Error {
  constructor(status, body) {
    const err = body?.error || {}
    super(err.message || `HTTP ${status}`)
    this.status = status
    this.code = err.code
    this.details = err.details || []
  }
}

async function request(method, path, body, extraHeaders = {}) {
  const session = getSession()
  const headers = { ...extraHeaders }
  if (body !== undefined) headers['Content-Type'] = 'application/json'
  if (session) headers.Authorization = `Bearer ${session.token}`
  const res = await fetch(path, { method, headers, body: body === undefined ? undefined : JSON.stringify(body) })
  const text = await res.text()
  let data = null
  try { data = text ? JSON.parse(text) : null } catch { data = text }
  if (res.status === 401 && path !== '/api/auth/login') {
    clearSession()
    window.dispatchEvent(new Event('trustdesk:logout'))
  }
  if (!res.ok) throw new ApiError(res.status, data)
  return data
}

export const api = {
  login: (username, password) => request('POST', '/api/auth/login', { username, password }),
  tickets: () => request('GET', '/api/tickets'),
  ticket: (id) => request('GET', `/api/tickets/${id}`),
  triage: (id) => request('POST', `/api/tickets/${id}/triage`),
  draft: (id) => request('POST', `/api/tickets/${id}/draft`),
  traces: (id) => request('GET', `/api/tickets/${id}/traces`),
  requestAction: (id, tool_name, payload) =>
    request('POST', `/api/tickets/${id}/actions?source=ai_recommendation`, { tool_name, payload }),
  approve: (actionId, reason) => request('POST', `/api/actions/${actionId}/approve`, { reason }),
  reject: (actionId, reason) => request('POST', `/api/actions/${actionId}/reject`, { reason }),
  reviewDraft: (draftId, decision, reason) => request('POST', `/api/drafts/${draftId}/review`, { decision, reason }),
  documents: () => request('GET', '/api/kb/documents'),
  document: (id) => request('GET', `/api/kb/documents/${id}`),
  search: (q) => request('GET', `/api/kb/search?q=${encodeURIComponent(q)}&k=5`),
  runEvals: () => request('POST', '/api/evals/run', {}),
  evalRuns: () => request('GET', '/api/evals'),
  evalRun: (id) => request('GET', `/api/evals/${id}`),
  evalMarkdown: async (id) => {
    const session = getSession()
    const res = await fetch(`/api/evals/${id}/report.md`, { headers: { Authorization: `Bearer ${session?.token}` } })
    if (!res.ok) throw new Error(`HTTP ${res.status}`)
    return res.text()
  },
}
