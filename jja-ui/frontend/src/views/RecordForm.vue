<script setup>
import { computed, onMounted, reactive, ref } from 'vue'
import { useRouter } from 'vue-router'
import { api, ApiError } from '../api'
import { getMeta, toast } from '../store'
import FieldInput from '../components/FieldInput.vue'

const props = defineProps({ model: String, id: String })
const router = useRouter()

const editing = computed(() => props.id !== undefined)
const meta = ref(null)
const form = reactive({})
const errors = ref({})
const message = ref(null)
const loadError = ref(null)
const saving = ref(false)

const fields = computed(() => {
  if (!meta.value) return []
  return meta.value.fields.filter((f) => {
    if (f.fieldType === 'object') return false
    if (editing.value) return true
    return !f.readOnly // nothing to type for read-only fields on a new record
  })
})

function disabled(f) {
  return editing.value && f.id // a primary key cannot be changed
}

function initial(f) {
  if (f.collection) return []
  if (f.fieldType === 'boolean') return false
  return null
}

onMounted(async () => {
  try {
    meta.value = await getMeta(props.model)
    document.title = (editing.value ? 'Edit ' : 'New ') + meta.value.name
    let record = {}
    if (editing.value) record = await api.get(props.model, props.id)
    for (const f of meta.value.fields) form[f.name] = record[f.name] ?? initial(f)
    if (editing.value) form._label = record._label
  } catch (e) {
    loadError.value = e
  }
})

function payload() {
  const body = {}
  for (const f of meta.value.fields) {
    if (f.readOnly || f.version || f.fieldType === 'object') continue
    if (f.id && (editing.value || f.generated)) continue
    const v = form[f.name]
    if (f.relationship) body[f.name] = f.collection ? (v || []).map((o) => o.id) : v ? v.id : null
    else body[f.name] = v
  }
  return body
}

async function submit() {
  saving.value = true
  errors.value = {}
  message.value = null
  try {
    const saved = editing.value
      ? await api.update(props.model, props.id, payload())
      : await api.create(props.model, payload())
    toast(`${meta.value.name} saved`)
    router.push(`/m/${props.model}/${encodeURIComponent(saved[meta.value.idField])}`)
  } catch (e) {
    if (e instanceof ApiError) {
      errors.value = e.fieldErrors
      message.value = Object.keys(e.fieldErrors).length ? 'Fix the highlighted fields and save again.' : e.message
    } else throw e
  } finally {
    saving.value = false
  }
}
</script>

<template>
  <div v-if="loadError" class="banner" role="alert">{{ loadError.message }}</div>

  <template v-if="meta">
    <div class="crumbs">
      <router-link to="/">Dashboard</router-link> /
      <router-link :to="`/m/${model}`">{{ meta.name }}</router-link>
      <template v-if="editing"> / <router-link :to="`/m/${model}/${encodeURIComponent(id)}`">{{ form._label }}</router-link></template>
    </div>
    <div class="page-head"><h1>{{ editing ? `Edit ${form._label}` : `New ${meta.name}` }}</h1></div>

    <form class="panel form" novalidate @submit.prevent="submit">
      <div v-if="message" class="banner" role="alert" style="margin: 0">{{ message }}</div>
      <FieldInput v-for="f in fields" :key="f.name" :field="f" :disabled="disabled(f)"
        v-model="form[f.name]" :error="errors[f.name]" />
      <div class="form-foot">
        <button class="btn primary" type="submit" :disabled="saving">{{ saving ? 'Saving…' : 'Save' }}</button>
        <router-link class="btn" :to="editing ? `/m/${model}/${encodeURIComponent(id)}` : `/m/${model}`">Cancel</router-link>
      </div>
    </form>
  </template>
</template>
