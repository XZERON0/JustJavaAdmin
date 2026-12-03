import { reactive } from 'vue'
import { api } from './api'

export const state = reactive({
  info: { title: 'Just Java Admin', user: null },
  models: [],
  ready: false,
  error: null,
  metas: {},
  toasts: [],
})

export async function boot() {
  try {
    const [info, models] = await Promise.all([api.info(), api.models()])
    state.info = info
    state.models = models
    document.title = info.title
    state.error = null
  } catch (e) {
    state.error = e
  } finally {
    state.ready = true
  }
}

export async function getMeta(model) {
  if (!state.metas[model]) state.metas[model] = await api.meta(model)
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
