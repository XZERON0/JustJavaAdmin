<script setup>
import { computed, ref, watch } from 'vue'
import { api } from '../api'

// modelValue: {id,label} | null           (single)
//             [{id,label}, ...]           (multiple)
const props = defineProps({
  modelValue: { default: null },
  target: { type: String, required: true },
  multiple: Boolean,
  disabled: Boolean,
  inputId: String,
})
const emit = defineEmits(['update:modelValue'])

const query = ref('')
const options = ref([])
const open = ref(false)
const loading = ref(false)
const active = ref(0)
let timer = null
let seq = 0

const selected = computed(() => (props.multiple ? props.modelValue || [] : props.modelValue ? [props.modelValue] : []))
const visible = computed(() => options.value.filter((o) => !props.multiple || !selected.value.some((s) => String(s.id) === String(o.id))))

async function load() {
  const mine = ++seq
  loading.value = true
  try {
    const result = await api.options(props.target, query.value.trim())
    if (mine === seq) { options.value = result; active.value = 0 }
  } catch {
    if (mine === seq) options.value = []
  } finally {
    if (mine === seq) loading.value = false
  }
}

watch(query, () => { clearTimeout(timer); timer = setTimeout(load, 200) })

function show() { if (props.disabled) return; open.value = true; load() }
function hide() { setTimeout(() => (open.value = false), 120) }

function pick(o) {
  if (!o) return
  if (props.multiple) emit('update:modelValue', [...selected.value, o])
  else emit('update:modelValue', o)
  query.value = ''
  open.value = false
}
function remove(o) { emit('update:modelValue', selected.value.filter((s) => String(s.id) !== String(o.id))) }
function clear() { emit('update:modelValue', null) }

function onKey(e) {
  if (e.key === 'ArrowDown') { e.preventDefault(); open.value = true; active.value = Math.min(active.value + 1, visible.value.length - 1) }
  else if (e.key === 'ArrowUp') { e.preventDefault(); active.value = Math.max(active.value - 1, 0) }
  else if (e.key === 'Enter' && open.value) { e.preventDefault(); pick(visible.value[active.value]) }
  else if (e.key === 'Escape') open.value = false
}
</script>

<template>
  <div class="rel">
    <div v-if="multiple && selected.length" class="rel-chips">
      <span v-for="s in selected" :key="s.id" class="chip">
        {{ s.label }}
        <button type="button" :disabled="disabled" :aria-label="`Remove ${s.label}`" @click="remove(s)">×</button>
      </span>
    </div>
    <div v-if="!multiple && selected.length" class="rel-single">
      <span class="chip">{{ selected[0].label }}</span>
      <button v-if="!disabled" type="button" class="rel-clear" aria-label="Clear" @click="clear">×</button>
    </div>
    <input
      v-if="!disabled && (multiple || !selected.length)"
      :id="inputId" type="search" v-model="query" role="combobox" autocomplete="off"
      :aria-expanded="open" placeholder="Type to search…"
      @focus="show" @blur="hide" @keydown="onKey"
    />
    <ul v-if="open" class="rel-list" role="listbox">
      <li v-for="(o, i) in visible" :key="o.id" role="option" :aria-selected="i === active" @mousedown.prevent="pick(o)">
        <span>{{ o.label }}</span><small>#{{ o.id }}</small>
      </li>
      <li v-if="!visible.length" class="none">{{ loading ? 'Searching…' : 'Nothing found' }}</li>
    </ul>
  </div>
</template>
