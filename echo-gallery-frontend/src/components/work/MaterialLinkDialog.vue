<script setup lang="ts">
import { ref, watch } from 'vue'
import AppDialog from '../AppDialog.vue'
import MaterialLinkFields from '../material/MaterialLinkFields.vue'
import { materialError, normalizeMaterial, type MaterialLink } from '../../types/material'
import type { WorkSource, WorkSources } from '../../types/work'
import { workApi } from '../../utils/api/workApi'
import { useWorkDialogGuard } from '../../composables/useWorkDialogGuard'
import { apiErrorMessage } from '../../utils/api/errorMessage'

const props = defineProps<{ modelValue: boolean; workId: number; expectedVersion: number; source?: WorkSource }>()
const emit = defineEmits<{ 'update:modelValue': [boolean]; saved: [WorkSources] }>()
const form = ref<MaterialLink>({ url: '', label: '', note: '' })
const baselineVersion = ref(0), busy = ref(false), error = ref('')
const shell = ref<InstanceType<typeof AppDialog>>()
useWorkDialogGuard(shell, () => props.modelValue)
watch(() => [props.modelValue, props.source?.id] as const, ([visible]) => {
  if (!visible) return
  form.value = { ...(props.source?.material ?? { url: '', label: '', note: '' }) }
  baselineVersion.value = props.expectedVersion
  error.value = ''
}, { immediate: true })
const save = async () => {
  if (busy.value) return
  error.value = materialError(form.value) ?? ''
  if (error.value) return
  busy.value = true
  try {
    const material = normalizeMaterial(form.value)
    const result = props.source?.id != null
      ? await workApi.updateMaterial(props.workId, props.source.id, material, baselineVersion.value)
      : await workApi.addSources(props.workId, [{ kind: 'LINK', material }], baselineVersion.value)
    emit('saved', result)
    emit('update:modelValue', false)
  } catch (failure) { error.value = apiErrorMessage(failure, '儲存失敗，素材草稿已保留。請先核對來源清單，再決定是否重試。') }
  finally { busy.value = false }
}
</script>

<template>
  <AppDialog ref="shell" :model-value="modelValue" :title="source ? '編輯素材連結' : '新增素材連結'" pattern="compact-form" width="min(560px, calc(100vw - 32px))" :draft="form" :busy="busy" @update:model-value="emit('update:modelValue', $event)">
    <el-form label-position="top" :disabled="busy" @submit.prevent="save"><MaterialLinkFields v-model="form" /></el-form>
    <el-alert v-if="error" :title="error" type="error" :closable="false" />
    <template #footer="{ requestClose }"><el-button :disabled="busy" @click="requestClose">取消</el-button><el-button type="primary" :loading="busy" @click="save">儲存素材</el-button></template>
  </AppDialog>
</template>
