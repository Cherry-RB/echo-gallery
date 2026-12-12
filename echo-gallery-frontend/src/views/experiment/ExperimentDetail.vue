<script setup lang="ts">
import GoalBadge from '../../components/goal/GoalBadge.vue'
import WorkResume from '../../components/work/WorkResume.vue'
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
import { ArrowDown, ArrowLeft, Delete, Edit } from '@element-plus/icons-vue'
import ExperimentRecordWorkspace from '../../components/experiment/ExperimentRecordWorkspace.vue'
import AppDialog from '../../components/AppDialog.vue'
import DetailShell from '../../components/ui/DetailShell.vue'
import DetailHeading from '../../components/ui/DetailHeading.vue'
import ExpandableText from '../../components/ExpandableText.vue'
import type { ExperimentRequest } from '../../types/experiment'
import { getTextLength, trimToTextLength } from '../../utils/textLength'
import { formatDate } from '../../utils/formatDate'
import { experimentApi } from '../../utils/api/experimentApi'
import { experimentThemeOptions, getExperimentThemeStyle } from '../../utils/experimentTheme'
import ExperimentTaskCollection from '../../components/experiment/ExperimentTaskCollection.vue'
import ExperimentTemplateList from './ExperimentTemplateList.vue'

defineProps<{ id?: string }>()

const route = useRoute()
const router = useRouter()
const queryClient = useQueryClient()
const experimentId = computed(() => Number(route.params.id))
const initialTaskId = computed(() => { const id = Number(route.query.researchQuestion); return Number.isSafeInteger(id) && id > 0 ? id : undefined })
const initialTemplateId = computed(() => { const id = Number(route.query.template); return Number.isSafeInteger(id) && id > 0 ? id : undefined })
const templateRequest = computed(() => String(route.query.templateRequest ?? ''))
const clearTaskContext = () => {
  if (route.query.researchQuestion == null) return
  const query = { ...route.query }
  delete query.researchQuestion
  void router.replace({ query, hash: route.hash })
}
const clearTemplateContext = () => {
  if (route.query.template == null) return
  const query = { ...route.query }
  delete query.template
  delete query.templateRequest
  void router.replace({ query, hash: route.hash })
}
const hasValidExperimentId = computed(() => Number.isSafeInteger(experimentId.value) && experimentId.value > 0)
const editVisible = ref(false)
const editForm = reactive<ExperimentRequest>({ title: '', startingPoint: '', desiredOutcome: '', hypothesis: '', conclusion: '', description: '', themeColor: 'LEAF' })
const experimentQuery = useQuery({
  queryKey: computed(() => ['experiment', experimentId.value]),
  queryFn: () => experimentApi.getExperiment(experimentId.value),
  enabled: hasValidExperimentId,
})
watch([() => route.hash, () => experimentQuery.data.value?.id], async ([hash, id]) => {
  if (hash !== '#method-templates' || !id) return
  await nextTick()
  document.getElementById('method-templates')?.scrollIntoView?.({ block: 'start' })
}, { immediate: true })

const invalidateExperiment = async () => {
  await Promise.all([
    queryClient.invalidateQueries({ queryKey: ['experiment', experimentId.value] }),
    queryClient.invalidateQueries({ queryKey: ['experiment-cards', experimentId.value] }),
    queryClient.invalidateQueries({ queryKey: ['experiment-source-cards', experimentId.value] }),
    queryClient.invalidateQueries({ queryKey: ['experiments'] })
  ])
}

const editMutation = useMutation({
  mutationFn: () => experimentApi.updateExperiment(experimentId.value, editForm),
  onSuccess: async () => {
    await invalidateExperiment()
    editVisible.value = false
    ElMessage.success('研究領域已更新')
  },
  onError: () => ElMessage.error('更新研究領域失敗')
})

const archiveMutation = useMutation({
  mutationFn: (archived: boolean) => experimentApi.setExperimentArchived(experimentId.value, archived),
  onSuccess: async (experiment) => {
    await invalidateExperiment()
    ElMessage.success(experiment.isArchived ? '研究領域已封存' : '研究領域已恢復')
  },
  onError: () => ElMessage.error('更新研究領域狀態失敗')
})

const deleteMutation = useMutation({
  mutationFn: () => experimentApi.deleteExperiment(experimentId.value),
  onSuccess: async () => {
    await queryClient.invalidateQueries({ queryKey: ['experiments'] })
    await Promise.all([
      queryClient.invalidateQueries({ queryKey: ['treasures'] }),
      queryClient.invalidateQueries({ queryKey: ['overview'] })
    ])
    ElMessage.success('研究領域已永久刪除；原始卡片仍保留')
    router.replace('/experiments')
  },
  onError: () => ElMessage.error('刪除研究領域失敗，請稍後再試')
})

const goBack = () => window.history.state?.back ? router.back() : router.push('/experiments')

const confirmDeleteExperiment = async () => {
  const experiment = experimentQuery.data.value
  if (!experiment || deleteMutation.isPending.value) return
  try {
    await ElMessageBox.confirm(
      `「${experiment.title}」的探索線、行動、發現、原始探索紀錄與成果關聯都會永久刪除；卡片與作品本身會保留。`,
      '永久刪除研究領域',
      { confirmButtonText: '永久刪除', cancelButtonText: '取消', type: 'warning' }
    )
    deleteMutation.mutate()
  } catch {
    // 使用者取消刪除，不需處理。
  }
}

const openEdit = () => {
  const experiment = experimentQuery.data.value
  if (!experiment) return
  editForm.title = experiment.title
  editForm.hypothesis = experiment.hypothesis ?? ''
  editForm.conclusion = experiment.conclusion ?? ''
  editForm.startingPoint = experiment.startingPoint ?? ''
  editForm.desiredOutcome = experiment.desiredOutcome ?? ''
  editForm.description = experiment.description ?? ''
  editForm.themeColor = experiment.themeColor
  editVisible.value = true
}

const submitEdit = () => {
  editForm.title = trimToTextLength(editForm.title, 255).trim()
  editForm.hypothesis = trimToTextLength(editForm.hypothesis ?? '', 2000).trim()
  editForm.conclusion = trimToTextLength(editForm.conclusion ?? '', 10000).trim()
  editForm.startingPoint = trimToTextLength(editForm.startingPoint ?? '', 10000).trim()
  editForm.desiredOutcome = trimToTextLength(editForm.desiredOutcome ?? '', 10000).trim()
  editForm.description = trimToTextLength(editForm.description ?? '', 5000)
  if (editForm.title) editMutation.mutate()
}

</script>

<template>
  <DetailShell class="experiment-detail-page">
    <template #navigation>
    <header class="detail-navigation app-detail-navigation">
      <el-button :icon="ArrowLeft" text @click="goBack">返回實驗場</el-button>
      <div v-if="experimentQuery.data.value" class="detail-actions">
        <el-dropdown trigger="click" @command="archiveMutation.mutate($event === 'archive')">
          <button type="button" class="status-trigger" :disabled="archiveMutation.isPending.value">
            <span class="property-status-dot" :class="experimentQuery.data.value.isArchived ? 'property-status-archived' : 'property-status-active'"></span>
            <span>{{ experimentQuery.data.value.isArchived ? '已封存' : '觀察中' }}</span>
            <el-icon class="status-trigger-arrow"><ArrowDown /></el-icon>
          </button>
          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item :command="experimentQuery.data.value.isArchived ? 'restore' : 'archive'">
                {{ experimentQuery.data.value.isArchived ? '恢復研究領域' : '封存研究領域' }}
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
        <div class="detail-edit-actions">
          <el-button type="primary" plain :icon="Edit" @click="openEdit">編輯研究領域</el-button>
          <el-button type="danger" plain :icon="Delete" :loading="deleteMutation.isPending.value" @click="confirmDeleteExperiment">永久刪除</el-button>
        </div>
      </div>
    </header>
    </template>

    <div v-if="!hasValidExperimentId" class="state-surface">
      <el-result icon="error" title="無效的研究領域連結" sub-title="請返回實驗場後重新開啟研究領域。">
        <template #extra><el-button type="primary" @click="router.push('/experiments')">返回列表</el-button></template>
      </el-result>
    </div>
    <div v-else-if="experimentQuery.isLoading.value" class="state-surface"><el-skeleton :rows="8" animated /></div>
    <div v-else-if="experimentQuery.isError.value" class="state-surface">
      <el-result icon="error" title="無法載入研究領域" sub-title="研究領域可能不存在，或目前無法連線。">
        <template #extra><el-button @click="goBack">返回列表</el-button><el-button type="primary" @click="experimentQuery.refetch()">重新載入</el-button></template>
      </el-result>
    </div>

    <main v-else-if="experimentQuery.data.value" class="experiment-detail-content" :style="getExperimentThemeStyle(experimentQuery.data.value.themeColor)">
      <DetailHeading eyebrow="研究領域" :title="experimentQuery.data.value.title">
        <template #eyebrow><GoalBadge kind="EXPERIMENT" :id="Number(route.params.id)" /></template>
      </DetailHeading>

      <section class="experiment-direction" aria-label="實驗方向">
        <div class="direction-part direction-start">
          <h2><strong>起點</strong>｜目前的狀況</h2>
          <ExpandableText v-if="experimentQuery.data.value.startingPoint" :content="experimentQuery.data.value.startingPoint" :lines="5" />
          <p v-else>尚未記下目前的狀況。</p>
        </div>
        <span class="direction-arrow" aria-hidden="true">→</span>
        <div class="direction-part direction-outcome">
          <h2><strong>終點</strong>｜想達成的改變</h2>
          <ExpandableText v-if="experimentQuery.data.value.desiredOutcome" :content="experimentQuery.data.value.desiredOutcome" :lines="5" />
          <p v-else>尚未記下想達成的改變。</p>
        </div>
      </section>

      <ExperimentTaskCollection :experiment="experimentQuery.data.value" :desired-outcome="experimentQuery.data.value.desiredOutcome" />

      <ExperimentRecordWorkspace id="exploration-records" :experiment-id="experimentId" :initial-task-id="initialTaskId" :initial-template-id="initialTemplateId" :template-request="templateRequest" :desired-outcome="experimentQuery.data.value.desiredOutcome" @clear-task-context="clearTaskContext" @clear-template-context="clearTemplateContext" />

      <ExperimentTemplateList section-id="method-templates" embedded :experiment-id="experimentId" />

      <section v-if="experimentQuery.data.value && false" class="experiment-inquiry" aria-labelledby="experiment-inquiry-title">
        <header class="section-heading">
          <h2 id="experiment-inquiry-title">實驗目的</h2>
        </header>
        <ExpandableText
          v-if="experimentQuery.data.value?.hypothesis"
          class="experiment-hypothesis"
          :content="experimentQuery.data.value?.hypothesis ?? ''"
          :lines="5"
        />
        <p v-else class="quiet-empty">還沒有寫下問題；也可以先從探索或材料開始。</p>
        <div v-if="experimentQuery.data.value?.conclusion" class="experiment-conclusion">
          <span>實驗結論</span>
          <ExpandableText :content="experimentQuery.data.value?.conclusion ?? ''" :lines="8" />
        </div>
      </section>

      <WorkResume :experiment-id="experimentId" compact />

      <section class="experiment-supporting" aria-label="研究領域補充資訊">
        <details>
          <summary>主題說明</summary>
          <div class="supporting-content">
            <ExpandableText
              v-if="experimentQuery.data.value.description"
              :content="experimentQuery.data.value.description"
              :lines="10"
            />
            <p v-else class="quiet-empty">尚未補充主題說明。</p>
          </div>
        </details>
        <dl class="experiment-metadata">
          <div><dt>建立時間</dt><dd>{{ formatDate(experimentQuery.data.value.createdAt) }}</dd></div>
          <div><dt>最近活動</dt><dd>{{ formatDate(experimentQuery.data.value.updatedAt) }}</dd></div>
        </dl>
      </section>
    </main>
  </DetailShell>

  <AppDialog :busy="editMutation.isPending.value" :draft="editForm" v-model="editVisible" title="編輯研究領域" width="min(680px, calc(100vw - 32px))" scroll-body>
    <el-form label-position="top" @submit.prevent="submitEdit">
      <el-form-item label="研究領域名稱" required>
        <el-input v-model="editForm.title" maxlength="255" />
        <p class="field-counter">總字數：{{ getTextLength(editForm.title) }} / 255</p>
      </el-form-item>
      <div class="direction-form-grid">
        <el-form-item label="起點｜目前的狀況">
          <el-input v-model="editForm.startingPoint" type="textarea" :rows="5" maxlength="10000" />
          <p class="field-counter">總字數：{{ getTextLength(editForm.startingPoint ?? '') }} / 10,000</p>
        </el-form-item>
        <el-form-item label="終點｜想達成的改變">
          <el-input v-model="editForm.desiredOutcome" type="textarea" :rows="5" maxlength="10000" />
          <p class="field-counter">總字數：{{ getTextLength(editForm.desiredOutcome ?? '') }} / 10,000</p>
        </el-form-item>
      </div>
      <el-form-item label="實驗目的（選填）">
        <el-input v-model="editForm.hypothesis" type="textarea" :rows="3" maxlength="2000" />
        <p class="field-counter">總字數：{{ getTextLength(editForm.hypothesis ?? '') }} / 2000</p>
      </el-form-item>
      <el-form-item label="實驗結論（選填）">
        <el-input v-model="editForm.conclusion" type="textarea" :rows="4" maxlength="10000" placeholder="當實驗形成階段性理解時，再寫下目前的結論。" />
        <p class="field-counter">總字數：{{ getTextLength(editForm.conclusion ?? '') }} / 10,000</p>
      </el-form-item>
      <el-form-item label="主題說明（選填）">
        <el-input v-model="editForm.description" type="textarea" :rows="3" maxlength="5000" />
        <p class="field-counter">總字數：{{ getTextLength(editForm.description ?? '') }} / 5000</p>
      </el-form-item>
      <el-form-item label="識別色">
        <div class="theme-picker">
          <button v-for="option in experimentThemeOptions" :key="option.value" type="button" class="theme-option" :class="{ active: editForm.themeColor === option.value }" :style="{ '--option-color': option.vividColor }" :aria-pressed="editForm.themeColor === option.value" @click="editForm.themeColor = option.value">
            <span aria-hidden="true"></span>{{ option.label }}
          </button>
        </div>
      </el-form-item>
    </el-form>
    <template #footer="{ requestClose }"><el-button :disabled="editMutation.isPending.value" @click="requestClose">取消</el-button><el-button type="primary" :loading="editMutation.isPending.value" :disabled="!editForm.title.trim()" @click="submitEdit">儲存變更</el-button></template>
  </AppDialog>

</template>

<style scoped>
.detail-edit-actions { display: flex; gap: var(--space-xs); }
.status-trigger { display: inline-flex; align-items: center; justify-content: center; gap: var(--space-xs); min-width: 120px; padding: 7px 10px; border: 1px solid var(--el-border-color); border-radius: var(--radius-sm); background: var(--el-fill-color-blank); color: var(--el-text-color-regular); font: inherit; white-space: nowrap; cursor: pointer; }
.status-trigger:hover, .status-trigger:focus-visible { border-color: var(--el-color-primary-light-5); color: var(--el-color-primary); }
.status-trigger:disabled { cursor: wait; opacity: 0.65; }
.status-trigger-arrow { margin-left: 2px; color: var(--el-text-color-placeholder); }
.property-status-dot { width: 8px; height: 8px; flex: 0 0 auto; border-radius: 50%; background: var(--el-text-color-placeholder); }
.property-status-active { background: var(--el-color-primary); }
.property-status-archived { background: var(--el-text-color-placeholder); }
.state-surface { padding: var(--panel-padding); }
.experiment-detail-content {
  display: grid;
  gap: var(--space-lg);
}
.experiment-direction { display: grid; grid-template-columns: minmax(0, 1fr) auto minmax(0, 1fr); align-items: center; gap: var(--space-lg); padding: var(--panel-padding); border: 1px solid var(--el-border-color-light); border-radius: var(--radius-md); background: var(--el-bg-color); }
.direction-part { min-width: 0; }
.direction-part h2 { margin: 0 0 var(--space-sm); color: var(--el-text-color-primary); font-size: var(--type-card-title); font-weight: var(--weight-regular); line-height: var(--leading-card-title); }
.direction-part h2 strong { font-weight: var(--weight-semibold); }
.direction-start h2 { color: var(--el-text-color-secondary); }
.direction-part p, .direction-part :deep(.expandable-content) { margin: 0; color: var(--el-text-color-secondary); font-size: var(--type-body); line-height: var(--leading-body); white-space: pre-wrap; overflow-wrap: anywhere; }
.direction-outcome h2 { color: var(--el-color-primary); }
.direction-outcome p, .direction-outcome :deep(.expandable-content) { color: var(--el-text-color-primary); }
.direction-arrow { color: var(--el-color-primary); font-size: var(--type-section-title); }
.direction-form-grid { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--space-md); }
.experiment-inquiry,
.exploration-workspace,
.experiment-supporting {
  padding: var(--panel-padding);
  box-sizing: border-box;
  border: 1px solid var(--el-border-color-light);
  border-radius: var(--radius-md);
  background: var(--el-bg-color);
}
.experiment-inquiry { border-left: 3px solid var(--experiment-accent); }
.section-heading { margin-bottom: var(--space-md); }
.section-heading h2 { margin: var(--space-2xs) 0 0; font-size: var(--type-section-title); line-height: var(--leading-section); }
.experiment-hypothesis :deep(.expandable-content) { margin: 0; color: var(--el-text-color-primary); font-size: var(--type-prominent); font-weight: 500; line-height: 1.7; }
.experiment-conclusion { max-width: var(--reading-max-width); padding-top: var(--space-md); margin-top: var(--space-md); border-top: 1px solid var(--el-border-color-lighter); }
.experiment-conclusion > span { display: block; margin-bottom: var(--space-xs); color: var(--el-text-color-primary); font-size: var(--type-section-title); font-weight: var(--weight-semibold); line-height: var(--leading-section-title); }
.experiment-conclusion :deep(.expandable-content) { margin: 0; color: var(--el-text-color-primary); font-size: var(--type-body); line-height: var(--leading-body); }
.quiet-empty { margin: 0; color: var(--el-text-color-placeholder); font-size: var(--type-caption); line-height: var(--leading-ui); }
.exploration-heading { display: flex; align-items: flex-start; justify-content: space-between; gap: var(--space-md); }
.exploration-heading h2 { margin: 0; font-size: var(--type-section-title); line-height: var(--leading-section); }
.exploration-overview { display: grid; grid-template-columns: minmax(0, 3fr) minmax(0, 2fr); margin: var(--space-md) calc(var(--panel-padding) * -1) 0; padding: var(--panel-padding); border-block: 1px solid var(--el-border-color-lighter); background: var(--surface-summary); }
.exploration-snapshot { min-width: 0; padding-right: var(--space-lg); }
.exploration-snapshot + .exploration-snapshot { padding-right: 0; padding-left: var(--space-lg); border-left: 1px solid var(--el-border-color-lighter); }
.exploration-snapshot-heading { display: flex; align-items: center; justify-content: space-between; gap: var(--space-sm); }
.exploration-snapshot-heading > span { color: var(--el-text-color-secondary); font-size: var(--type-caption); font-weight: var(--weight-medium); line-height: var(--leading-ui); }
.exploration-snapshot-heading :deep(.el-button) { flex: 0 0 auto; margin-left: 0; }
.exploration-snapshot.is-next-action .exploration-snapshot-heading > span { color: var(--el-color-primary); font-weight: var(--weight-semibold); }
.exploration-snapshot p { margin: var(--space-2xs) 0 0; color: var(--el-text-color-primary); font-size: var(--type-ui); line-height: var(--leading-ui); white-space: pre-line; overflow-wrap: anywhere; }
.exploration-snapshot p.empty { color: var(--el-text-color-placeholder); font-size: var(--type-caption); }
.exploration-snapshot :deep(.expandable-content) { margin: var(--space-2xs) 0 0; color: var(--el-text-color-primary); font-size: var(--type-ui); line-height: var(--leading-ui); }
.exploration-actions { display: flex; flex: 0 1 auto; flex-wrap: wrap; justify-content: flex-end; gap: var(--space-xs); }
.exploration-actions :deep(.el-button) { margin-left: 0; }
.exploration-actions time { align-self: center; color: var(--el-text-color-placeholder); font-size: var(--type-meta); line-height: var(--leading-ui); white-space: nowrap; }
.exploration-footnote { display: flex; align-items: center; justify-content: space-between; gap: var(--space-sm); margin-top: var(--space-md); color: var(--el-text-color-placeholder); font-size: var(--type-meta); line-height: var(--leading-ui); }
.exploration-utility-actions { display: flex; flex: 0 0 auto; align-items: center; gap: var(--space-sm); }
.exploration-utility-actions :deep(.el-button) { margin-left: 0; }
.experiment-supporting { padding-block: 0; }
.experiment-supporting details summary { padding: var(--space-md) 0; color: var(--el-text-color-secondary); font-size: var(--type-ui); font-weight: 600; cursor: pointer; }
.experiment-supporting details[open] summary { color: var(--el-text-color-primary); }
.supporting-content { max-width: var(--reading-max-width); padding-bottom: var(--space-lg); }
.supporting-content :deep(.expandable-content) { margin: 0; color: var(--el-text-color-primary); font-size: var(--type-body); line-height: var(--leading-body); }
.experiment-metadata { display: flex; flex-wrap: wrap; gap: var(--space-md) var(--space-lg); margin: 0; padding: var(--space-md) 0; border-top: 1px solid var(--el-border-color-lighter); }
.experiment-metadata dt { color: var(--el-text-color-placeholder); font-size: var(--type-meta); }
.experiment-metadata dd { margin: var(--space-2xs) 0 0; color: var(--el-text-color-secondary); font-size: var(--type-caption); }
.dialog-intro { margin: 0 0 var(--space-md); color: var(--el-text-color-secondary); font-size: var(--type-caption); line-height: var(--leading-ui); }
.export-workspace { display: grid; grid-template-columns: minmax(0, 1fr) minmax(0, 1fr); gap: var(--space-lg); align-items: start; }
.export-selection-pane { min-width: 0; }
.export-selection-pane > h3 { margin: 0 0 var(--space-sm); color: var(--el-text-color-primary); font-size: var(--type-card-title); }
.export-settings-pane { min-width: 0; padding-left: var(--space-lg); border-left: 1px solid var(--el-border-color-lighter); }
.export-dialog-section { display: grid; gap: var(--space-sm); }
.export-dialog-section + .export-dialog-section { margin-top: var(--space-lg); padding-top: var(--space-lg); border-top: 1px solid var(--el-border-color-lighter); }
.export-dialog-section h3, .export-dialog-section > label { margin: 0; color: var(--el-text-color-primary); font-size: var(--type-card-title); }
.export-record-list { display: grid; gap: var(--space-xs); }
.multi-select-option { display: grid; width: 100%; height: auto; grid-template-columns: 18px minmax(0, 1fr); align-items: start; gap: var(--space-xs); box-sizing: border-box; margin: 0; padding: var(--space-xs) var(--space-sm); border: 1px solid var(--el-border-color-lighter); border-radius: var(--radius-md); background: var(--surface-subtle); white-space: normal; }
.multi-select-option.selected { border-color: var(--el-color-primary-light-5); background: var(--el-color-primary-light-9); }
.multi-select-option :deep(.el-checkbox__input) { margin-top: 2px; }
.multi-select-option :deep(.el-checkbox__label) { min-width: 0; padding-left: 0; color: inherit; white-space: normal; }
.export-record-content { display: grid; min-width: 0; gap: 4px; }
.export-record-content time { color: var(--el-text-color-placeholder); font-size: var(--type-meta); }
.export-record-fields { display: grid; grid-template-columns: repeat(2, minmax(0, 1fr)); gap: var(--space-sm); }
.export-record-fields > span { min-width: 0; color: var(--el-text-color-regular); font-size: var(--type-caption); line-height: var(--leading-ui); overflow-wrap: anywhere; }
.export-record-fields small { display: block; color: var(--el-text-color-placeholder); font-size: var(--type-meta); }
.export-card-select { width: 100%; }
.export-preview { margin-top: var(--space-lg); padding: var(--space-md); border: 1px solid var(--el-border-color-lighter); border-radius: var(--radius-md); background: var(--surface-subtle); }
.export-preview > span { display: block; margin-bottom: 8px; color: var(--el-text-color-secondary); font-size: var(--type-meta); }
.export-preview pre { max-height: 260px; margin: 0; overflow: auto; color: var(--el-text-color-regular); font: inherit; font-size: var(--type-caption); line-height: var(--leading-ui); white-space: pre-wrap; overflow-wrap: anywhere; }
.field-counter { width: 100%; margin: 6px 0 0; color: var(--el-text-color-placeholder); font-size: var(--type-meta); }
.dialog-card-title { margin: 0 0 var(--space-sm); font-weight: 600; }
.dialog-hint { margin: 8px 0 0; color: var(--el-text-color-placeholder); font-size: var(--type-meta); }
.theme-picker { display: flex; flex-wrap: wrap; gap: 8px; }
.theme-option { display: inline-flex; align-items: center; gap: 7px; padding: 7px 10px; border: 1px solid var(--el-border-color); border-radius: 7px; background: var(--el-bg-color); color: var(--el-text-color-regular); font: inherit; cursor: pointer; }
.theme-option > span { width: 14px; height: 14px; border-radius: 50%; background: var(--option-color); }
.theme-option.active { border-color: color-mix(in srgb, var(--option-color) 40%, var(--el-bg-color)); background: color-mix(in srgb, var(--option-color) 26%, var(--el-bg-color)); color: var(--el-text-color-primary); }
@media (max-width: 900px) {
  .experiment-direction, .direction-form-grid { grid-template-columns: minmax(0, 1fr); }
  .direction-arrow { justify-self: center; transform: rotate(90deg); }
  .exploration-overview { grid-template-columns: minmax(0, 1fr); }
  .exploration-snapshot { padding-right: 0; }
  .exploration-snapshot + .exploration-snapshot { margin-top: var(--space-md); padding-top: var(--space-md); padding-left: 0; border-top: 1px solid var(--el-border-color-lighter); border-left: 0; }
  .export-workspace { grid-template-columns: minmax(0, 1fr); }
  .export-settings-pane { padding-top: var(--space-lg); padding-left: 0; border-top: 1px solid var(--el-border-color-lighter); border-left: 0; }
}

@media (max-width: 760px) {
  .detail-actions > :first-child { grid-column: 1 / -1; }
  .detail-edit-actions { display: contents; }
  .status-trigger,
  .detail-actions :deep(.el-button) { width: 100%; min-width: 0; margin-left: 0; }
  .export-record-fields { grid-template-columns: minmax(0, 1fr); }
}

@media (max-width: 480px) {
  .exploration-heading { flex-direction: column; }
  .exploration-actions { width: 100%; justify-content: space-between; }
  .exploration-actions :deep(.el-button) { min-width: 0; margin-left: 0; padding-inline: var(--space-xs); }
  .exploration-footnote { align-items: flex-start; flex-direction: column; }
}
</style>
