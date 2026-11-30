<script setup lang="ts">
import { ref } from 'vue'
import { Check } from '@element-plus/icons-vue'
import NourishmentFeelingBadge from './NourishmentFeelingBadge.vue'
import type { NourishmentFeelingColor } from '../../types/experimentTask'

export type FeelingDraft = { name: string; description: string; colorKey: NourishmentFeelingColor }
const form = defineModel<FeelingDraft>({ required: true })
defineProps<{ editing?: boolean; busy?: boolean }>()
const emit = defineEmits<{ submit: [] }>()
const nameInput = ref<{ focus: () => void }>()
defineExpose({ focus: () => nameInput.value?.focus() })
const suggestions = ['好奇', '掌握', '成就', '滿足', '紓壓', '平靜', '活力', '連結']
const colors: Array<{ value: NourishmentFeelingColor; label: string; swatch: string }> = [
  { value: 'LEAF', label: '葉綠', swatch: '#5f8a68' }, { value: 'LAKE', label: '湖藍', swatch: '#4e82a4' },
  { value: 'AMBER', label: '琥珀', swatch: '#aa7b32' }, { value: 'LAVENDER', label: '薰衣草', swatch: '#7c6da5' },
  { value: 'CORAL', label: '珊瑚', swatch: '#aa675c' }, { value: 'MIST', label: '霧灰', swatch: '#78828c' },
]
</script>

<template>
  <el-form class="feeling-form" label-position="top" :disabled="busy" @submit.prevent="emit('submit')">
    <el-form-item label="感受名稱" required>
      <el-input ref="nameInput" v-model="form.name" maxlength="100" aria-label="感受名稱" />
      <div v-if="!editing" class="suggestions" aria-label="填入建議名稱">
        <el-button v-for="name in suggestions" :key="name" size="small" :disabled="busy" @click="form.name = name">{{ name }}</el-button>
      </div>
    </el-form-item>
    <el-form-item label="你會怎麼認出它？（選填）">
      <el-input v-model="form.description" type="textarea" :rows="3" maxlength="1000" placeholder="例如：能慢慢做一件事，心裡不急著催自己。" />
    </el-form-item>
    <el-form-item label="識別色" class="color-field">
      <div class="color-row">
        <div class="color-picker" role="group" aria-label="選擇識別色">
          <button v-for="color in colors" :key="color.value" type="button" class="color-option" :class="{ selected: form.colorKey === color.value }" :style="{ '--swatch': color.swatch }" :aria-label="color.label" :title="color.label" :aria-pressed="form.colorKey === color.value" :disabled="busy" @click="form.colorKey = color.value">
            <span class="swatch"><el-icon v-if="form.colorKey === color.value"><Check /></el-icon></span>
          </button>
        </div>
        <NourishmentFeelingBadge :name="form.name.trim() || '感受預覽'" :color="form.colorKey" />
      </div>
    </el-form-item>
  </el-form>
</template>

<style scoped>
.feeling-form :deep(.el-form-item__content) { display: flex; flex-direction: column; align-items: stretch; min-width: 0; }
.suggestions { display: flex; flex-wrap: wrap; gap: var(--space-xs); margin-top: var(--space-xs); }
.suggestions :deep(.el-button + .el-button) { margin-left: 0; }
.color-row { display: flex; align-items: center; flex-wrap: wrap; gap: var(--space-sm) var(--space-md); }
.color-picker { display: flex; flex-wrap: wrap; gap: var(--space-2xs); }
.color-option { display: grid; place-items: center; width: 40px; height: 40px; padding: 4px; border: 1px solid transparent; border-radius: var(--radius-sm); background: transparent; cursor: pointer; }
.swatch { display: grid; place-items: center; width: 24px; height: 24px; border-radius: 50%; background: var(--swatch); color: white; }
.color-option.selected { border-color: var(--swatch); }
.color-option:hover:not(:disabled) { background: var(--el-fill-color-light); }
.color-option:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
.color-option:disabled { opacity: .6; cursor: default; }
.color-field { margin-bottom: var(--space-xs); }
@media (max-width: 760px) { .color-option { width: 44px; height: 44px; } }
</style>
