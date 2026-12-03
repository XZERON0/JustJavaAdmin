// API base: <current directory>/api  (UI at /admin/ -> API at /admin/api)
const BASE = import.meta.env.VITE_API_BASE
  ?? window.location.pathname.replace(/[^/]*$/, '') + 'api'

export class ApiError extends Error {
  constructor(status, message, fieldErrors = {}) {
    super(message)
    this.status = status
    this.fieldErrors = fieldErrors
  }
}

function csrfHeader() {
  // Works with Spring Security's CookieCsrfTokenRepository.withHttpOnlyFalse()
  const m = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/)
  return m ? { 'X-XSRF-TOKEN': decodeURIComponent(m[1]) } : {}
}

async function request(method, path, { query, body } = {}) {
  const url = new URL(BASE + path, window.location.origin)
  for (const [k, v] of Object.entries(query || {})) {
    if (v !== undefined && v !== null && v !== '') url.searchParams.set(k, v)
  }
  let res
  try {
    res = await fetch(url, {
      method,
      credentials: 'same-origin',
      headers: {
        Accept: 'application/json',
        ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
        ...(method !== 'GET' ? csrfHeader() : {}),
      },
      body: body !== undefined ? JSON.stringify(body) : undefined,
    })
  } catch {
    throw new ApiError(0, 'Cannot reach the server')
  }
  if (res.status === 204) return null
  const text = await res.text()
  let data = null
  try { data = text ? JSON.parse(text) : null } catch { /* not JSON */ }
  if (!res.ok) {
    const fallback = res.status === 401 ? 'You are not signed in'
      : res.status === 403 ? 'You do not have access to this'
      : `Request failed (${res.status})`
    throw new ApiError(res.status, data?.message || fallback, data?.fieldErrors || {})
  }
  return data
}

export const api = {
  info: () => request('GET', '/info'),
  models: () => request('GET', '/models'),
  meta: (model) => request('GET', `/models/${model}/meta`),
  list: (model, query) => request('GET', `/models/${model}/records`, { query }),
  get: (model, id) => request('GET', `/models/${model}/records/${encodeURIComponent(id)}`),
  create: (model, body) => request('POST', `/models/${model}/records`, { body }),
  update: (model, id, body) => request('PUT', `/models/${model}/records/${encodeURIComponent(id)}`, { body }),
  remove: (model, id) => request('DELETE', `/models/${model}/records/${encodeURIComponent(id)}`),
  options: (model, q) => request('GET', `/models/${model}/options`, { query: { q, limit: 20 } }),
}
