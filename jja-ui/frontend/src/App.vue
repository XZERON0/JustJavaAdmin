<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { state, boot, logout, needsLogin } from './store'
import Login from './views/Login.vue'

const route = useRoute()
const router = useRouter()
const open = ref(false)
watch(() => route.fullPath, () => (open.value = false))
onMounted(boot)

async function signOut() {
  await logout()
  router.push('/')
}
</script>

<template>
  <Login v-if="state.ready && needsLogin()" />

  <div v-else class="shell">
    <aside class="side" :class="{ open }" aria-label="Models">
      <div class="brand">
        <strong>{{ state.info.title }}</strong>
        <span>Spring Boot data admin</span>
      </div>
      <nav class="nav">
        <router-link to="/">Dashboard</router-link>
        <div class="group">Models</div>
        <router-link v-for="m in state.models" :key="m.path" :to="`/m/${m.path}`"
          :class="{ 'router-link-active': route.params.model === m.path }">{{ m.name }}</router-link>
        <div v-if="state.ready && !state.models.length" class="group">No models found</div>
      </nav>
      <div v-if="state.auth.mode === 'disabled'" class="side-foot warn">Authorization is disabled</div>
      <div v-if="state.auth.user || state.info.user" class="side-foot">
        <div>Signed in as {{ state.auth.user || state.info.user }}</div>
        <div v-if="state.auth.mode === 'local'" class="foot-actions">
          <router-link to="/account">Account</router-link>
          <button class="link" @click="signOut">Sign out</button>
        </div>
      </div>
    </aside>

    <main class="main">
      <button class="btn menu-btn" @click="open = !open" :aria-expanded="open">Menu</button>
      <div v-if="state.error" class="banner" role="alert">
        {{ state.error.message }}
        <template v-if="state.error.status === 401"> — sign in to your application first, then reload.</template>
        <template v-else-if="state.error.status === 403"> — your account is not allowed to use the admin.</template>
      </div>
      <router-view v-if="state.ready" :key="route.path" />
    </main>

    <div class="toasts" aria-live="polite">
      <div v-for="t in state.toasts" :key="t.id" class="toast" :class="{ err: t.kind === 'err' }">{{ t.text }}</div>
    </div>
  </div>
</template>
