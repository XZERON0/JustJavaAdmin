import { reactive } from 'vue'
import { api, setCsrfToken, setUnauthorizedHandler } from './api'

export const state = reactive({
  info: { title: 'Just Java Admin', user: null },
  models: [],
  ready: false,
  error: null,
  metas: {},
  toasts: [],
  // Same UI, three different sign-in flows:
  //   external - the host application signs the user in (nothing to do here)
  //   local    - JJA's own login screen
  //   disabled - no sign-in at all
  auth: { mode: null, loginRequired: false, authenticated: false, user: null, role: null, notice: null },
})

function applyStatus(st) {
  state.auth.mode = st.mode
  state.auth.loginRequired = !!st.loginRequired
  state.auth.authenticated = !!st.authenticated
  state.auth.user = st.user || null
  state.auth.role = st.role || null
  setCsrfToken(st.csrfToken)
}

export const needsLogin = () => state.auth.loginRequired && !state.auth.authenticated

function dropSession(notice) {
  setCsrfToken(null)
  state.auth.authenticated = false
  state.auth.user = null
  state.auth.role = null
  state.auth.notice = notice || null
  state.models = []
  state.metas = {}
  state.info = { ...state.info, user: null }
}

// A request got 401. In LOCAL mode that means the session ended: back to the login screen.
// In EXTERNAL mode only the host application can sign the user in, so show the banner instead.
setUnauthorizedHandler(() => {
  if (state.auth.mode === 'local' && state.auth.authenticated) {
    dropSession('Your session has expired. Please sign in again.')
  }
})

async function loadData() {
  const [info, models] = await Promise.all([api.info(), api.models()])
  state.info = info
  state.models = models
  document.title = info.title
  state.error = null
}

export async function boot() {
  state.error = null
  try {
    // Public endpoint: tells which sign-in flow applies before anything protected is called.
    try {
      applyStatus(await api.authStatus())
    } catch (e) {
      // Older backend without /auth/status, or the host app blocks it: fall back to the plain flow.
      if (e.status === 404 || e.status === 401 || e.status === 403) {
        state.auth.mode = state.auth.mode || 'external'
      } else {
        throw e
      }
    }
    if (needsLogin()) return
    await loadData()
  } catch (e) {
    state.error = e
  } finally {
    state.ready = true
  }
}

export async function login(username, password) {
  applyStatus(await api.login(username, password))
  state.auth.notice = null
  state.ready = false
  await boot()
}

export async function logout() {
  try { await api.logout() } catch { /* the session is gone either way */ }
  dropSession(null)
  applyStatus(await api.authStatus())
}

export async function afterPasswordChange() {
  dropSession('Password changed. Please sign in again.')
  try { applyStatus(await api.authStatus()) } catch { /* keep the local state */ }
}

export async function getMeta(model) {
  if (!state.metas[model]) {
    const meta = await api.meta(model)
    // read-only administrators: hide the write actions (the server enforces it anyway)
    state.metas[model] = state.auth.role === 'VIEWER'
      ? { ...meta, allowCreate: false, allowUpdate: false, allowDelete: false }
      : meta
  }
  return state.metas[model]
}

let toastId = 0
export function toast(text, kind = 'ok') {
  const id = ++toastId
  state.toasts.push({ id, text, kind })
  setTimeout(() => {
    const i = state.toasts.findIndex((t) => t.id === id)
    if (i >= 0) state.toasts.splice(i, 1)
  }, 4000)
}
