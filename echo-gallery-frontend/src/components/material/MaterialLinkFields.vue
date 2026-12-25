<script setup lang="ts">
import type { MaterialLink } from '../../types/material'
const props = defineProps<{ modelValue: MaterialLink; disabled?: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [value: MaterialLink] }>()
const update = (key: keyof MaterialLink, value: string) => emit('update:modelValue', { ...props.modelValue, [key]: value })
</script>

<template>
  <div class="material-fields">
    <label><span>網址 <span class="material-required" aria-hidden="true">*</span></span><el-input :model-value="modelValue.url" :disabled="disabled" maxlength="2048" placeholder="https://…" aria-label="素材網址" aria-required="true" @update:model-value="update('url', $event)" /></label>
    <label>名稱（選填）<el-input :model-value="modelValue.label ?? ''" :disabled="disabled" maxlength="255" aria-label="素材名稱" @update:model-value="update('label', $event)" /></label>
    <label>備註（選填）<el-input :model-value="modelValue.note ?? ''" :disabled="disabled" type="textarea" :autosize="{ minRows: 2, maxRows: 5 }" maxlength="2000" show-word-limit aria-label="素材備註" @update:model-value="update('note', $event)" /></label>
  </div>
</template>

<style scoped>
.material-fields { display: grid; gap: var(--space-sm); width: 100%; min-width: 0; }
.material-fields label { display: grid; gap: var(--space-xs); color: var(--el-text-color-regular); font-size: var(--type-body); }
.material-required { color: var(--el-color-danger); }
</style>
