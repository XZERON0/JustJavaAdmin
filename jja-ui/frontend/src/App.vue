<script setup>
import { onMounted, ref, watch } from 'vue'
import { useRoute } from 'vue-router'
import { state, boot } from './store'

const route = useRoute()
const open = ref(false)
watch(() => route.fullPath, () => (open.value = false))
onMounted(boot)
</script>

<template>
  <div class="shell">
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
      <div v-if="state.info.user" class="side-foot">Signed in as {{ state.info.user }}</div>
    </aside>

    <main class="main">
      <button class="btn menu-btn" @click="open = !open" :aria-expanded="open">Menu</button>
      <div v-if="state.error" class="banner" role="alert">
        {{ state.error.message }}
        <template v-if="state.error.status === 401"> — sign in to your application first, then reload.</template>
      </div>
      <router-view v-if="state.ready" :key="route.path" />
    </main>

    <div class="toasts" aria-live="polite">
      <div v-for="t in state.toasts" :key="t.id" class="toast" :class="{ err: t.kind === 'err' }">{{ t.text }}</div>
    </div>
  </div>
</template>
