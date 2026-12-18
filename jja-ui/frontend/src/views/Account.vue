<script setup>
import { ref } from 'vue'
import { api } from '../api'
import { state, afterPasswordChange, toast } from '../store'

const current = ref('')
const next = ref('')
const again = ref('')
const busy = ref(false)
const error = ref(null)
const errors = ref({})

async function submit() {
  error.value = null
  errors.value = {}
  if (next.value !== again.value) {
    errors.value = { again: 'Passwords do not match' }
    return
  }
  busy.value = true
  try {
    await api.changePassword(current.value, next.value)
    toast('Password changed')
    await afterPasswordChange() // every session of this user ended: back to the login screen
  } catch (e) {
    errors.value = e.fieldErrors || {}
    error.value = e.message
  } finally {
    busy.value = false
    current.value = ''
    next.value = ''
    again.value = ''
  }
}
</script>

<template>
  <div class="page-head">
    <div>
      <div class="crumbs"><router-link to="/">Dashboard</router-link> / Account</div>
      <h1>Account</h1>
    </div>
  </div>

  <div class="panel">
    <form class="form" @submit.prevent="submit">
      <div class="dim">Signed in as <strong>{{ state.auth.user }}</strong> ({{ state.auth.role }}).
        After changing the password you will have to sign in again.</div>
      <div v-if="error" class="banner" role="alert">{{ error }}</div>

      <div class="field">
        <label for="pw-cur">Current password</label>
        <input id="pw-cur" v-model="current" type="password" autocomplete="current-password" required />
        <span v-if="errors.currentPassword" class="err" role="alert">{{ errors.currentPassword }}</span>
      </div>
      <div class="field">
        <label for="pw-new">New password</label>
        <input id="pw-new" v-model="next" type="password" autocomplete="new-password" minlength="10" required />
        <span class="hint">At least 10 characters.</span>
        <span v-if="errors.newPassword" class="err" role="alert">{{ errors.newPassword }}</span>
      </div>
      <div class="field">
        <label for="pw-again">Repeat new password</label>
        <input id="pw-again" v-model="again" type="password" autocomplete="new-password" required />
        <span v-if="errors.again" class="err" role="alert">{{ errors.again }}</span>
      </div>

      <div class="form-foot">
        <button class="btn primary" type="submit" :disabled="busy">Change password</button>
        <router-link class="btn" to="/">Cancel</router-link>
      </div>
    </form>
  </div>
</template>
