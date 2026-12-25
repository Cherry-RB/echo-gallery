<script lang="ts">
export const WORK_FORM_WIDTH = 'min(620px, calc(100vw - 32px))'
</script>

<script setup lang="ts">
import type { DomainOption, WorkInfo, WorkMode } from '../../types/work'
const form = defineModel<WorkInfo>({ required: true })
defineProps<{ domains?: DomainOption[]; originalMode?: WorkMode; originalDomainId?: number | null }>()
</script>
<template>
  <el-form-item class="work-info-field" label="作品名稱" required>
    <el-input v-model="form.title" maxlength="255" />
    <p class="app-field-counter">總字數：{{ form.title.length }} / 255</p>
  </el-form-item>
  <el-form-item class="work-info-field" label="主要稿件來源" required>
    <el-radio-group v-model="form.editorMode"><el-radio value="INTERNAL">站內已寫稿件</el-radio><el-radio value="EXTERNAL">外部文件</el-radio></el-radio-group>
    <p v-if="originalMode && form.editorMode !== originalMode" class="app-field-help">切換後站內文字與網址都會保留；兩者不會同步。</p>
  </el-form-item>
  <el-form-item v-if="form.editorMode === 'EXTERNAL'" class="work-info-field" label="外部文件網址（選填）">
    <el-input v-model="form.externalUrl" maxlength="2048" placeholder="https://" />
    <p class="app-field-help">可稍後補上；有網址後即可開啟原始文件。</p>
  </el-form-item>
  <el-form-item class="work-info-field" label="簡短說明（選填）">
    <el-input v-model="form.description" type="textarea" :rows="3" maxlength="50000" />
    <p class="app-field-counter">總字數：{{ form.description?.length ?? 0 }} / 50,000</p>
  </el-form-item>
  <el-form-item class="work-info-field" label="所屬領域（選填）">
    <el-select v-model="form.domainId" clearable placeholder="不指定領域"><el-option v-for="e in domains" :key="e.id" :value="e.id" :label="e.title + (e.archived ? '（已封存）' : '')" :disabled="e.archived && e.id !== originalDomainId" /></el-select>
    <p class="app-field-help">作品可以獨立存在，也能引用不同議題的素材。</p>
  </el-form-item>
</template>

<style scoped>
.work-info-field { margin-bottom: var(--space-md); }
.work-info-field :deep(.el-form-item__label) { margin-bottom: var(--space-xs); padding-bottom: 0; }
.work-info-field .app-field-counter, .work-info-field .app-field-help { margin-top: var(--space-2xs); }
</style>
