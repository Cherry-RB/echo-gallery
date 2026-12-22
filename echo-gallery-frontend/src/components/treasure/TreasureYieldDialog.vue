<script setup lang="ts">
import MaterialLinkFields from '../material/MaterialLinkFields.vue'
import { materialError, normalizeMaterial } from '../../types/material'
import { reactive, ref, watch } from 'vue'
import { useQueryClient } from '@tanstack/vue-query'
import { ElMessage } from 'element-plus'
import AppDialog from '../AppDialog.vue'
import FieldCounter from '../ui/FieldCounter.vue'
import { treasureApi } from '../../utils/api/treasureApi'
import { errorMessage, today } from '../../utils/treasure'
import type { TreasureYield, YieldRequest } from '../../types/treasure'

const props = defineProps<{ modelValue: boolean; treasureId: number; yield?: TreasureYield }>()
const emit = defineEmits<{ 'update:modelValue': [boolean]; saved: [] }>()
const form = reactive<YieldRequest>({ title: '', description: '', occurredOn: today(), material: null })
const saving = ref(false)
const error = ref('')
const queryClient = useQueryClient()

watch(() => props.modelValue, visible => {
  if (!visible) return
  Object.assign(form, {
    title: props.yield?.title ?? '',
    description: props.yield?.description ?? '',
    occurredOn: props.yield?.occurredOn ?? today(),
    material: props.yield?.material ? { ...props.yield.material } : null,
    expectedVersion: props.yield?.version,
  })
  error.value = ''
}, { immediate: true })

const disabledDate = (date: Date) => date > new Date(`${today()}T23:59:59+08:00`)
const save = async () => {
  if (saving.value) return
  if (!form.title.trim() || !form.occurredOn) { error.value = '請填寫收益名稱與發生日期。'; return }
  if (form.material) {
    const message = materialError(form.material)
    if (message) { error.value = message; return }
  }
  saving.value = true
  error.value = ''
  try {
    const data = { ...form, material: form.material ? normalizeMaterial(form.material) : null }
    if (props.yield) await treasureApi.updateYield(props.treasureId, props.yield.id, data)
    else await treasureApi.createYield(props.treasureId, data)
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['treasures'] }),
      queryClient.invalidateQueries({ queryKey: ['overview'] }),
    ])
    emit('saved')
    ElMessage.success(props.yield ? '收益紀錄已更新。' : '收益已記錄，這份成果又留下了新的痕跡。')
    emit('update:modelValue', false)
  } catch (e) { error.value = errorMessage(e) } finally { saving.value = false }
}
</script>

<template>
  <AppDialog :busy="saving" :draft="form" :model-value="modelValue" :title="yield ? '編輯收益' : '記錄收益'" width="min(620px, calc(100vw - 32px))" scroll-body :close-on-click-modal="!saving" :close-on-press-escape="!saving" @update:model-value="emit('update:modelValue', $event)">
    <el-form :disabled="saving" class="app-record-form" label-position="top" @submit.prevent="save">
      <p class="app-dialog-intro">記下這件展品已帶來的新作品、回應或機會，不限於金錢收入。整理、發表與分享的連續過程，可以記成同一筆。</p>
      <el-form-item label="收益名稱" required>
        <el-input v-model="form.title" maxlength="255" placeholder="例如：作品分享後，收到一位讀者的回饋" />
      </el-form-item>
      <el-form-item label="發生日期" required>
        <el-date-picker v-model="form.occurredOn" type="date" value-format="YYYY-MM-DD" :disabled-date="disabledDate" />
      </el-form-item>
      <el-form-item label="過程與帶來的價值（選填）">
        <el-input v-model="form.description" type="textarea" :rows="5" maxlength="50000" placeholder="做了哪些事？完成了什麼？帶來哪些理解、用途或回應？" />
        <FieldCounter :value="form.description" :limit="50000" />
        <p class="app-field-help">寫下做了什麼、如何分享，以及收到的回應；還沒有回應也可以記錄。</p>
      </el-form-item>
      <el-form-item label="素材連結（選填）">
        <MaterialLinkFields v-if="form.material" v-model="form.material" :disabled="saving" />
        <el-button v-if="!form.material" :disabled="saving" @click="form.material = { url: '', label: '', note: '' }">＋素材連結</el-button>
        <el-button v-else link type="danger" :disabled="saving" @click="form.material = null">移除素材</el-button>
      </el-form-item>
      <el-alert v-if="error" :title="error" type="error" :closable="false" />
    </el-form>
    <template #footer="{ requestClose }">
      <el-button :disabled="saving" @click="requestClose">取消</el-button>
      <el-button type="primary" :loading="saving" @click="save">儲存紀錄</el-button>
    </template>
  </AppDialog>
</template>

<style scoped>
.related-card-control { display: grid; gap: var(--space-sm); width: 100%; min-width: 0; }
.related-card-actions { display: flex; flex-wrap: wrap; gap: var(--space-xs); }
.related-card-actions :deep(.el-button) { margin-left: 0; }
.related-card-help { width: 100%; margin: var(--space-xs) 0 0; color: var(--el-text-color-secondary); font-size: var(--type-meta); }
</style>
