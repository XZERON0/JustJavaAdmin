<script setup>
import { computed } from 'vue'
import RelationSelect from './RelationSelect.vue'

const props = defineProps({
  field: { type: Object, required: true },
  modelValue: { default: null },
  error: String,
  disabled: Boolean,
})
const emit = defineEmits(['update:modelValue'])

const id = computed(() => `f-${props.field.name}`)
const off = computed(() => props.disabled || props.field.readOnly)
const type = computed(() => props.field.fieldType)
const rel = computed(() => props.field.relationship)

function set(v) { emit('update:modelValue', v) }
function setNumber(e) {
  const raw = e.target.value
  set(raw === '' ? null : Number(raw))
}
</script>

<template>
  <div class="field" :class="{ 'has-error': error }">
    <label v-if="type !== 'boolean'" :for="id">
      {{ field.label }}<span v-if="!field.nullable && !field.readOnly" class="req" title="Required">*</span>
    </label>

    <label v-else class="label" :for="id" style="display:flex;gap:8px;align-items:center;font-weight:600">
      <input :id="id" type="checkbox" :checked="!!modelValue" :disabled="off" @change="set($event.target.checked)" />
      {{ field.label }}
    </label>

    <input v-if="type === 'string'" :id="id" type="text" :value="modelValue ?? ''" :maxlength="field.length || undefined"
      :disabled="off" @input="set($event.target.value)" />

    <textarea v-else-if="type === 'text'" :id="id" :value="modelValue ?? ''" :disabled="off" @input="set($event.target.value)" />

    <input v-else-if="type === 'integer'" :id="id" type="number" step="1" :value="modelValue ?? ''" :disabled="off" @input="setNumber" />
    <input v-else-if="type === 'number'" :id="id" type="number" step="any" :value="modelValue ?? ''" :disabled="off" @input="setNumber" />

    <input v-else-if="type === 'date'" :id="id" type="date" :value="modelValue ?? ''" :disabled="off" @input="set($event.target.value)" />
    <input v-else-if="type === 'time'" :id="id" type="time" step="1" :value="modelValue ?? ''" :disabled="off" @input="set($event.target.value)" />
    <input v-else-if="type === 'datetime'" :id="id" type="datetime-local" step="1" :value="modelValue ?? ''" :disabled="off" @input="set($event.target.value)" />

    <select v-else-if="type === 'enum'" :id="id" :value="modelValue ?? ''" :disabled="off" @change="set($event.target.value || null)">
      <option v-if="field.nullable || !modelValue" value="">—</option>
      <option v-for="v in field.enumValues" :key="v" :value="v">{{ v }}</option>
    </select>

    <RelationSelect v-else-if="type === 'relationship' && rel?.targetPath" :input-id="id"
      :model-value="modelValue" :target="rel.targetPath" :multiple="field.collection" :disabled="off"
      @update:model-value="set" />

    <template v-else-if="type === 'boolean'" />

    <input v-else :id="id" type="text" disabled
      :value="Array.isArray(modelValue) ? modelValue.map((v) => v?.label ?? v).join(', ') : (modelValue?.label ?? modelValue ?? '')" />

    <span v-if="field.readOnly && field.generated" class="hint">Generated automatically</span>
    <span v-else-if="field.readOnly && type === 'relationship' && !rel?.targetPath" class="hint">{{ rel.targetEntity }} is not part of the admin</span>
    <span v-if="error" class="err" role="alert">{{ error }}</span>
  </div>
</template>
