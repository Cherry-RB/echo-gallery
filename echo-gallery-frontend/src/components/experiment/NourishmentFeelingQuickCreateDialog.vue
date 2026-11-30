<script setup lang="ts">
import { ref, watch } from 'vue'
import { ElMessage } from 'element-plus'
import AppDialog from '../AppDialog.vue'
import type { NourishmentFeelingDto } from '../../types/experimentTask'
import NourishmentFeelingFields, { type FeelingDraft } from './NourishmentFeelingFields.vue'
import { nourishmentFeelingApi } from '../../utils/api/nourishmentFeelingApi'

const props = defineProps<{ modelValue: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean]; created: [value: NourishmentFeelingDto] }>()
const form = ref<FeelingDraft>({ name: '', description: '', colorKey: 'LAKE' })
const saving = defineModel<boolean>('saving', { default: false })

watch(() => props.modelValue, visible => {
  if (visible) form.value = { name: '', description: '', colorKey: 'LAKE' }
})

const submit = async () => {
  if (!form.value.name.trim() || saving.value) return
  saving.value = true
  try {
    const created = await nourishmentFeelingApi.create({ ...form.value, name: form.value.name.trim(), description: form.value.description.trim() || null })
    emit('created', created)
    emit('update:modelValue', false)
    ElMessage.success('已新增滋養感受')
  } catch { ElMessage.error('新增滋養感受失敗') } finally { saving.value = false }
}
</script>

<template>
  <AppDialog :model-value="modelValue" title="建立滋養感受" width="min(560px, calc(100vw - 32px))" :busy="saving" :draft="form" scroll-body @update:model-value="emit('update:modelValue', $event)">
    <NourishmentFeelingFields v-model="form" :busy="saving" @submit="submit" />
    <template #footer="{ requestClose }"><el-button :disabled="saving" @click="requestClose">取消</el-button><el-button type="primary" :loading="saving" :disabled="!form.name.trim()" @click="submit">建立感受</el-button></template>
  </AppDialog>
</template>

