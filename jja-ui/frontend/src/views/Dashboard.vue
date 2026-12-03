<script setup>
import { onMounted, reactive } from 'vue'
import { state } from '../store'
import { api } from '../api'

const counts = reactive({})

onMounted(() => {
  for (const m of state.models) {
    api.list(m.path, { size: 1 })
      .then((p) => (counts[m.path] = p.totalElements))
      .catch(() => (counts[m.path] = null))
  }
})
</script>

<template>
  <div class="page-head">
    <div>
      <h1>{{ state.info.title }}</h1>
    </div>
  </div>

  <div v-if="state.models.length" class="tiles">
    <router-link v-for="m in state.models" :key="m.path" :to="`/m/${m.path}`" class="panel tile">
      <span class="sub">{{ m.name }}</span>
      <span v-if="m.path in counts" class="count">{{ counts[m.path] ?? '—' }}</span>
      <span v-else class="skeleton" style="width: 60px; height: 32px"></span>
      <span class="sub">records</span>
    </router-link>
  </div>
  <div v-else class="panel empty">
    <strong>No models yet</strong>
    Add a JPA @Entity to your application and restart — it shows up here automatically.
  </div>
</template>
