<script setup>
defineProps({ field: { type: Object, required: true }, value: { default: null }, full: Boolean })
</script>

<template>
  <span v-if="value === null || value === undefined || (Array.isArray(value) && !value.length)" class="dim">—</span>

  <span v-else-if="field.fieldType === 'boolean'" class="chip" :class="{ off: !value }">{{ value ? 'Yes' : 'No' }}</span>

  <template v-else-if="field.fieldType === 'relationship'">
    <template v-if="Array.isArray(value)">
      <template v-for="v in (full ? value : value.slice(0, 3))" :key="v.id">
        <router-link v-if="field.relationship.targetPath" class="chip" :to="`/m/${field.relationship.targetPath}/${encodeURIComponent(v.id)}`">{{ v.label }}</router-link>
        <span v-else class="chip">{{ v.label }}</span>
      </template>
      <span v-if="!full && value.length > 3" class="dim">+{{ value.length - 3 }}</span>
    </template>
    <router-link v-else-if="field.relationship.targetPath" :to="`/m/${field.relationship.targetPath}/${encodeURIComponent(value.id)}`">{{ value.label }}</router-link>
    <span v-else>{{ value.label }}</span>
  </template>

  <template v-else-if="Array.isArray(value)">
    <span v-for="(v, i) in value" :key="i" class="chip">{{ v }}</span>
  </template>

  <span v-else-if="field.fieldType === 'datetime'">{{ String(value).replace('T', ' ') }}</span>
  <span v-else-if="field.fieldType === 'text' && !full" class="cell-text" style="display:inline-block;vertical-align:bottom">{{ value }}</span>
  <span v-else>{{ value }}</span>
</template>
