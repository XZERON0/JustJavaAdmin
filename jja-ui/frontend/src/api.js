// API base: <current directory>/api  (UI at /admin/ -> API at /admin/api)
const BASE = import.meta.env.VITE_API_BASE
  ?? window.location.pathname.replace(/[^/]*$/, '') + 'api'

export class ApiError extends Error {
  constructor(status, message, fieldErrors = {}, retryAfter = null) {
    super(message)
    this.status = status
    this.fieldErrors = fieldErrors
    this.retryAfter = retryAfter
  }
}

// LOCAL mode: the CSRF token of the current JJA session (kept in memory only).
let jjaCsrf = null
export function setCsrfToken(token) { jjaCsrf = token || null }

// Called when a request that needs a session gets 401 (expired / signed out elsewhere).
let onUnauthorized = null
export function setUnauthorizedHandler(fn) { onUnauthorized = fn }

function csrfHeaders() {
  const h = {}
  // LOCAL mode
  if (jjaCsrf) h['X-JJA-CSRF'] = jjaCsrf
  // EXTERNAL mode with Spring Security's CookieCsrfTokenRepository.withHttpOnlyFalse()
  const m = document.cookie.match(/(?:^|;\s*)XSRF-TOKEN=([^;]+)/)
  if (m) h['X-XSRF-TOKEN'] = decodeURIComponent(m[1])
  return h
}

async function request(method, path, { query, body, auth = false } = {}) {
  const url = new URL(BASE + path, window.location.origin)
  for (const [k, v] of Object.entries(query || {})) {
    if (v !== undefined && v !== null && v !== '') url.searchParams.set(k, v)
  }
  let res
  try {
    res = await fetch(url, {
      method,
      credentials: 'same-origin',
      redirect: 'manual', // a login redirect of the host app must not be followed into HTML
      headers: {
        Accept: 'application/json',
        ...(body !== undefined ? { 'Content-Type': 'application/json' } : {}),
        ...(method !== 'GET' ? csrfHeaders() : {}),
      },
      body: body !== undefined ? JSON.stringify(body) : undefined,
    })
  } catch {
    throw new ApiError(0, 'Cannot reach the server')
  }

  // The host application's Spring Security answered before JJA did: it redirects to its
  // own login page, or returns an HTML error. Treat that as "not signed in".
  const type = res.headers.get('content-type') || ''
  if (res.type === 'opaqueredirect' || (res.status >= 300 && res.status < 400)
      || (res.ok && res.status !== 204 && type.includes('text/html'))) {
    if (!auth) onUnauthorized?.()
    throw new ApiError(401, 'You are not signed in')
  }

  if (res.status === 204) return null
  const text = await res.text()
  let data = null
  try { data = text ? JSON.parse(text) : null } catch { /* not JSON */ }
  if (!res.ok) {
    const fallback = res.status === 401 ? 'You are not signed in'
      : res.status === 403 ? 'You do not have access to this'
      : res.status === 429 ? 'Too many attempts. Try again later.'
      : `Request failed (${res.status})`
    if (res.status === 401 && !auth) onUnauthorized?.()
    throw new ApiError(res.status, data?.message || fallback, data?.fieldErrors || {},
      Number(res.headers.get('retry-after')) || null)
  }
  return data
}

export const api = {
  authStatus: () => request('GET', '/auth/status', { auth: true }),
  login: (username, password) => request('POST', '/auth/login', { body: { username, password }, auth: true }),
  logout: () => request('POST', '/auth/logout', { auth: true }),
  changePassword: (currentPassword, newPassword) =>
    request('POST', '/auth/change-password', { body: { currentPassword, newPassword }, auth: true }),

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
