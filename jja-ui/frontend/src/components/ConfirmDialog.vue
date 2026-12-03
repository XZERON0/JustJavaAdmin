<script setup>
import { onMounted, onBeforeUnmount, ref } from 'vue'

defineProps({ title: String, message: String, confirmLabel: { type: String, default: 'Delete' }, busy: Boolean })
const emit = defineEmits(['confirm', 'cancel'])
const cancelBtn = ref(null)

function onKey(e) { if (e.key === 'Escape') emit('cancel') }
onMounted(() => { cancelBtn.value?.focus(); window.addEventListener('keydown', onKey) })
onBeforeUnmount(() => window.removeEventListener('keydown', onKey))
</script>

<template>
  <div class="scrim" @mousedown.self="emit('cancel')">
    <div class="panel dialog" role="alertdialog" aria-modal="true" :aria-label="title">
      <h2>{{ title }}</h2>
      <p>{{ message }}</p>
      <div class="actions" style="justify-content: flex-end">
        <button ref="cancelBtn" class="btn" @click="emit('cancel')">Cancel</button>
        <button class="btn danger solid" :disabled="busy" @click="emit('confirm')">{{ confirmLabel }}</button>
      </div>
    </div>
  </div>
</template>
