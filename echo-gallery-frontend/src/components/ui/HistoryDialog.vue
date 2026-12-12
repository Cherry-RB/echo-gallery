<script setup lang="ts">
import AppDialog from '../AppDialog.vue'
import ExpandableText from '../ExpandableText.vue'
withDefaults(defineProps<{
  modelValue: boolean
  title: string
  description: string
  width?: string
}>(), {
  width: 'min(760px, calc(100vw - 32px))',
})
const emit = defineEmits<{ 'update:modelValue': [boolean] }>()
</script>
<template>
  <AppDialog :model-value="modelValue" :title="title" :width="width" scroll-body @update:model-value="emit('update:modelValue', $event)">
    <header class="history-toolbar"><div class="app-dialog-intro history-description"><ExpandableText :content="description" :lines="3" /></div><div v-if="$slots.actions" class="history-actions"><slot name="actions" /></div></header>
    <slot />
    <template #footer><slot name="footer"><el-button @click="emit('update:modelValue', false)">關閉</el-button></slot></template>
  </AppDialog>
</template>
<style scoped>
.history-toolbar { display: flex; align-items: flex-start; justify-content: space-between; flex-wrap: wrap; gap: var(--space-sm); min-width: 0; margin-bottom: var(--space-md); }
.history-description { flex: 1 1 240px; min-width: 0; margin: 0; overflow-wrap: anywhere; }
.history-description :deep(.expandable-text) { min-width: 0; }
.history-actions { display: flex; align-items: center; flex: 0 1 auto; flex-wrap: wrap; min-width: 0; }
</style>
