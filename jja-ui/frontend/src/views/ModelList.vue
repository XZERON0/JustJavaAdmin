<script setup>
import { computed, onMounted, reactive, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { api } from '../api'
import { getMeta, toast } from '../store'
import FieldValue from '../components/FieldValue.vue'
import RelationSelect from '../components/RelationSelect.vue'
import ConfirmDialog from '../components/ConfirmDialog.vue'

const props = defineProps({ model: String })
const route = useRoute()
const router = useRouter()

const meta = ref(null)
const result = ref(null)
const loading = ref(false)
const error = ref(null)
const search = ref(route.query.q || '')
const showCols = ref(false)
const toDelete = ref(null)
const busy = ref(false)
const filterLabels = reactive({}) // field -> {id,label} for relation filters

const colsKey = `jja.columns.${props.model}`
const chosen = ref(readColumns())

function readColumns() {
  try { return JSON.parse(localStorage.getItem(colsKey)) } catch { return null }
}

const byName = computed(() => Object.fromEntries((meta.value?.fields || []).map((f) => [f.name, f])))
const columns = computed(() => {
  if (!meta.value) return []
  const names = (chosen.value || meta.value.listDisplay).filter((n) => byName.value[n])
  return names.map((n) => byName.value[n])
})
const selectable = computed(() => (meta.value?.fields || []).filter((f) => f.fieldType !== 'object'))
const filters = computed(() => (meta.value?.listFilters || []).map((n) => byName.value[n]).filter(Boolean))

const sort = computed(() => route.query.sort || null)
const dir = computed(() => route.query.dir || 'asc')
const page = computed(() => Number(route.query.page || 0))

function filterValue(name) { return route.query['f.' + name] ?? '' }

function go(patch, resetPage = true) {
  const q = { ...route.query, ...patch }
  if (resetPage && !('page' in patch)) delete q.page
  for (const k of Object.keys(q)) if (q[k] === '' || q[k] === null || q[k] === undefined) delete q[k]
  router.replace({ query: q })
}

let timer = null
watch(search, (v) => { clearTimeout(timer); timer = setTimeout(() => go({ q: v.trim() }), 300) })

function setFilter(name, value) { go({ ['f.' + name]: value }) }
function setRelFilter(name, option) {
  filterLabels[name] = option
  go({ ['f.' + name]: option ? option.id : '' })
}

function sortable(f) { return !['relationship', 'collection', 'object'].includes(f.fieldType) }
function toggleSort(f) {
  if (!sortable(f)) return
  if (sort.value !== f.name) go({ sort: f.name, dir: 'asc' })
  else if (dir.value === 'asc') go({ sort: f.name, dir: 'desc' })
  else go({ sort: '', dir: '' })
}
function ariaSort(f) {
  if (sort.value !== f.name) return 'none'
  return dir.value === 'asc' ? 'ascending' : 'descending'
}

function toggleColumn(name) {
  const current = new Set(chosen.value || meta.value.listDisplay)
  current.has(name) ? current.delete(name) : current.add(name)
  const ordered = meta.value.fields.map((f) => f.name).filter((n) => current.has(n))
  chosen.value = ordered.length ? ordered : null
  try { localStorage.setItem(colsKey, JSON.stringify(chosen.value)) } catch { /* storage unavailable */ }
}

async function load() {
  loading.value = true
  error.value = null
  const query = { page: page.value, q: route.query.q, sort: sort.value, dir: sort.value ? dir.value : undefined }
  for (const [k, v] of Object.entries(route.query)) if (k.startsWith('f.')) query[k] = v
  try {
    result.value = await api.list(props.model, query)
  } catch (e) {
    error.value = e
  } finally {
    loading.value = false
  }
}

onMounted(async () => {
  try {
    meta.value = await getMeta(props.model)
    document.title = meta.value.name
  } catch (e) {
    error.value = e
    return
  }
  load()
})
watch(() => route.query, () => meta.value && load())

async function confirmDelete() {
  busy.value = true
  try {
    await api.remove(props.model, toDelete.value[meta.value.idField])
    toast(`${meta.value.name} deleted`)
    toDelete.value = null
    if (result.value.content.length === 1 && page.value > 0) go({ page: page.value - 1 }, false)
    else load()
  } catch (e) {
    toast(e.message, 'err')
    toDelete.value = null
  } finally {
    busy.value = false
  }
}

const from = computed(() => (result.value ? page.value * result.value.size + 1 : 0))
const to = computed(() => (result.value ? Math.min((page.value + 1) * result.value.size, result.value.totalElements) : 0))
</script>

<template>
  <div class="crumbs"><router-link to="/">Dashboard</router-link></div>
  <div v-if="error && !meta" class="banner" role="alert">{{ error.message }}</div>

  <template v-if="meta">
    <div class="page-head">
      <h1>{{ meta.name }}</h1>
      <div class="actions">
        <div class="popover">
          <button class="btn" :aria-expanded="showCols" @click="showCols = !showCols">Columns</button>
          <div v-if="showCols" class="popover-body">
            <label v-for="f in selectable" :key="f.name">
              <input type="checkbox" :checked="columns.some((c) => c.name === f.name)" @change="toggleColumn(f.name)" />
              {{ f.label }}
            </label>
          </div>
        </div>
        <router-link v-if="meta.allowCreate" :to="`/m/${model}/new`" class="btn primary">New {{ meta.name }}</router-link>
      </div>
    </div>

    <div class="panel">
      <div class="toolbar">
        <div class="search">
          <input v-if="meta.searchFields.length" v-model="search" type="search"
            :placeholder="`Search ${meta.searchFields.map((n) => byName[n]?.label).join(', ')}`" aria-label="Search" />
        </div>
        <div v-for="f in filters" :key="f.name" class="filter">
          <label :for="`flt-${f.name}`">{{ f.label }}</label>
          <select v-if="f.fieldType === 'boolean'" :id="`flt-${f.name}`" :value="filterValue(f.name)" @change="setFilter(f.name, $event.target.value)">
            <option value="">Any</option><option value="true">Yes</option><option value="false">No</option>
          </select>
          <select v-else-if="f.fieldType === 'enum'" :id="`flt-${f.name}`" :value="filterValue(f.name)" @change="setFilter(f.name, $event.target.value)">
            <option value="">Any</option><option v-for="v in f.enumValues" :key="v" :value="v">{{ v }}</option>
          </select>
          <RelationSelect v-else-if="f.fieldType === 'relationship' && f.relationship.targetPath" :input-id="`flt-${f.name}`"
            :target="f.relationship.targetPath"
            :model-value="filterValue(f.name) ? (filterLabels[f.name] || { id: filterValue(f.name), label: '#' + filterValue(f.name) }) : null"
            @update:model-value="(o) => setRelFilter(f.name, o)" />
          <input v-else :id="`flt-${f.name}`" type="text" :value="filterValue(f.name)" @change="setFilter(f.name, $event.target.value)" />
        </div>
      </div>

      <div v-if="error" class="banner" style="margin: 14px" role="alert">{{ error.message }}</div>

      <div v-if="result && result.content.length" class="table-wrap" :aria-busy="loading">
        <table>
          <thead>
            <tr>
              <th v-for="f in columns" :key="f.name" :class="{ num: ['integer', 'number'].includes(f.fieldType) }" :aria-sort="ariaSort(f)">
                <button v-if="sortable(f)" type="button" @click="toggleSort(f)">
                  {{ f.label }}<span aria-hidden="true">{{ sort === f.name ? (dir === 'asc' ? ' ↑' : ' ↓') : '' }}</span>
                </button>
                <span v-else>{{ f.label }}</span>
              </th>
              <th><span class="sr-only" style="position:absolute;left:-9999px">Actions</span></th>
            </tr>
          </thead>
          <tbody>
            <tr v-for="row in result.content" :key="row[meta.idField]">
              <td v-for="(f, i) in columns" :key="f.name" :class="{ num: ['integer', 'number'].includes(f.fieldType) }">
                <router-link v-if="i === 0" :to="`/m/${model}/${encodeURIComponent(row[meta.idField])}`">
                  <FieldValue :field="f" :value="row[f.name]" />
                </router-link>
                <FieldValue v-else :field="f" :value="row[f.name]" />
              </td>
              <td class="row-actions">
                <router-link v-if="meta.allowUpdate" class="btn sm" :to="`/m/${model}/${encodeURIComponent(row[meta.idField])}/edit`">Edit</router-link>
                <button v-if="meta.allowDelete" class="btn sm danger" @click="toDelete = row">Delete</button>
              </td>
            </tr>
          </tbody>
        </table>
      </div>

      <div v-else-if="result" class="empty">
        <template v-if="route.query.q || Object.keys(route.query).some((k) => k.startsWith('f.'))">
          <strong>No matches</strong> Try a different search or clear the filters.
        </template>
        <template v-else>
          <strong>No {{ meta.name }} yet</strong>
          <router-link v-if="meta.allowCreate" :to="`/m/${model}/new`">Create the first one</router-link>
        </template>
      </div>
      <div v-else-if="loading" class="empty">Loading…</div>

      <div v-if="result && result.totalElements > 0" class="pager">
        <span>{{ from }}–{{ to }} of {{ result.totalElements }}</span>
        <div class="actions">
          <button class="btn sm" :disabled="page <= 0" @click="go({ page: page - 1 }, false)">Previous</button>
          <span>Page {{ page + 1 }} of {{ Math.max(result.totalPages, 1) }}</span>
          <button class="btn sm" :disabled="page + 1 >= result.totalPages" @click="go({ page: page + 1 }, false)">Next</button>
        </div>
      </div>
    </div>

    <ConfirmDialog v-if="toDelete" title="Delete this record?" :busy="busy"
      :message="`${toDelete._label} will be removed permanently.`"
      @confirm="confirmDelete" @cancel="toDelete = null" />
  </template>
</template>
