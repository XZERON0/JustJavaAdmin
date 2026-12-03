<script setup>
import { computed, onMounted, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api } from '../api'
import { getMeta, toast } from '../store'
import FieldValue from '../components/FieldValue.vue'
import ConfirmDialog from '../components/ConfirmDialog.vue'

const props = defineProps({ model: String, id: String })
const router = useRouter()

const meta = ref(null)
const record = ref(null)
const error = ref(null)
const confirming = ref(false)
const busy = ref(false)

const fields = computed(() => (meta.value?.fields || []).filter((f) => f.fieldType !== 'object' || record.value?.[f.name]))

onMounted(async () => {
  try {
    meta.value = await getMeta(props.model)
    record.value = await api.get(props.model, props.id)
    document.title = record.value._label
  } catch (e) {
    error.value = e
  }
})

async function remove() {
  busy.value = true
  try {
    await api.remove(props.model, props.id)
    toast(`${meta.value.name} deleted`)
    router.replace(`/m/${props.model}`)
  } catch (e) {
    toast(e.message, 'err')
    confirming.value = false
  } finally {
    busy.value = false
  }
}
</script>

<template>
  <div v-if="error" class="banner" role="alert">
    {{ error.message }}
    <router-link :to="`/m/${model}`">Back to list</router-link>
  </div>

  <template v-if="meta && record">
    <div class="crumbs">
      <router-link to="/">Dashboard</router-link> /
      <router-link :to="`/m/${model}`">{{ meta.name }}</router-link>
    </div>
    <div class="page-head">
      <h1>{{ record._label }}</h1>
      <div class="actions">
        <router-link v-if="meta.allowUpdate" class="btn primary" :to="`/m/${model}/${encodeURIComponent(id)}/edit`">Edit</router-link>
        <button v-if="meta.allowDelete" class="btn danger" @click="confirming = true">Delete</button>
      </div>
    </div>

    <div class="panel">
      <dl class="detail">
        <div v-for="f in fields" :key="f.name">
          <dt>{{ f.label }}</dt>
          <dd><FieldValue :field="f" :value="record[f.name]" full /></dd>
        </div>
      </dl>
    </div>

    <ConfirmDialog v-if="confirming" title="Delete this record?" :busy="busy"
      :message="`${record._label} will be removed permanently.`" @confirm="remove" @cancel="confirming = false" />
  </template>
</template>
