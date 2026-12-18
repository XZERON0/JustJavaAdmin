<script setup>
import { ref } from 'vue'
import { state, login } from '../store'

const username = ref('')
const password = ref('')
const busy = ref(false)
const error = ref(null)

async function submit() {
  error.value = null
  busy.value = true
  try {
    await login(username.value.trim(), password.value)
    password.value = ''
  } catch (e) {
    password.value = ''
    error.value = e.status === 429 && e.retryAfter
      ? `Too many failed attempts. Try again in ${Math.ceil(e.retryAfter / 60)} min.`
      : e.message
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div class="login-wrap">
    <form class="panel login" @submit.prevent="submit" autocomplete="on">
      <div>
        <h1>{{ state.info.title }}</h1>
        <p class="dim">Sign in to continue</p>
      </div>

      <div v-if="state.auth.notice" class="notice" role="status">{{ state.auth.notice }}</div>
      <div v-if="error" class="banner" role="alert">{{ error }}</div>

      <div class="field">
        <label for="jja-user">Username</label>
        <input id="jja-user" v-model="username" type="text" autocomplete="username" autocapitalize="none" required autofocus />
      </div>
      <div class="field">
        <label for="jja-pass">Password</label>
        <input id="jja-pass" v-model="password" type="password" autocomplete="current-password" required />
      </div>

      <button class="btn primary" type="submit" :disabled="busy || !username || !password">
        {{ busy ? 'Signing in…' : 'Sign in' }}
      </button>
    </form>
  </div>
</template>
