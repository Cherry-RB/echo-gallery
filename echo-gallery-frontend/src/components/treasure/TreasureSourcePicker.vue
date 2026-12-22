<script setup lang="ts">
import { computed, ref } from 'vue'
import { useInfiniteQuery } from '@tanstack/vue-query'
import { ElMessage } from 'element-plus'
import PickerWorkspace from '../ui/PickerWorkspace.vue'
import PickerOption from '../ui/PickerOption.vue'
import MaterialLinkFields from '../material/MaterialLinkFields.vue'
import MaterialLinkItem from '../material/MaterialLinkItem.vue'
import TreasureSourceSummary from './TreasureSourceSummary.vue'
import type { TreasureReference } from '../../types/treasure'
import { materialError, normalizeMaterial, type MaterialItem } from '../../types/material'
import { treasureApi } from '../../utils/api/treasureApi'
import { experimentApi } from '../../utils/api/experimentApi'

const props = defineProps<{ treasureId?: number; sourceTreasures: TreasureReference[]; materials: MaterialItem[]; sourceExperiment: TreasureReference | null; disabled?: boolean }>()
const emit = defineEmits<{ confirm: [{ treasures: TreasureReference[]; materials: MaterialItem[]; experiment: TreasureReference | null }] }>()
const sourceKind = ref<'treasure' | 'material' | 'experiment'>('treasure'), keyword = ref('')
const treasures = ref([...props.sourceTreasures])
const materials = ref(props.materials.map(material => ({ ...material })))
const experiment = ref(props.sourceExperiment)
const query = useInfiniteQuery({
  queryKey: computed(() => ['treasure-source-picker', sourceKind.value, keyword.value.trim()]),
  enabled: computed(() => sourceKind.value !== 'material'),
  initialPageParam: 0,
  queryFn: async ({ pageParam }) => {
    const kind = sourceKind.value
    if (kind === 'material') return { content: [], totalPages: 0 }
    const result = kind === 'treasure'
      ? await treasureApi.list({ keyword: keyword.value.trim(), page: pageParam, size: 10 })
      : await experimentApi.getExperiments(false, pageParam, 10)
    return { ...result, content: result.content.map(item => ({ id: Number(item.id), title: item.title, metadata: kind === 'treasure' ? '展品' : '實驗' })) }
  },
  getNextPageParam: (lastPage, _pages, page) => page + 1 < lastPage.totalPages ? page + 1 : undefined,
})
const candidates = computed(() => (query.data.value?.pages.flatMap(page => page.content) ?? []).filter(item => sourceKind.value !== 'treasure' || item.id !== props.treasureId))
const isSelected = (item: TreasureReference) => sourceKind.value === 'treasure' ? treasures.value.some(source => source.id === item.id) : experiment.value?.id === item.id
const select = (item: TreasureReference) => {
  if (props.disabled) return
  if (sourceKind.value === 'experiment') { experiment.value = item; return }
  if (treasures.value.some(source => source.id === item.id)) treasures.value = treasures.value.filter(source => source.id !== item.id)
  else if (treasures.value.length < 20) treasures.value.push(item)
  else ElMessage.warning('來源展品最多 20 件')
}
const remove = (kind: string, id: number) => {
  if (props.disabled) return
  if (kind === 'experiment') experiment.value = null
  else treasures.value = treasures.value.filter(item => item.id !== id)
}
const confirm = () => {
  if (props.disabled) return
  const error = materials.value.map(materialError).find(Boolean)
  if (error) { ElMessage.error(error); return }
  emit('confirm', { treasures: [...treasures.value], materials: materials.value.map(material => ({ ...normalizeMaterial(material), id: material.id })), experiment: experiment.value })
}
const draft = computed(() => [materials.value, experiment.value?.id ?? null, treasures.value.map(item => item.id)])
defineExpose({ confirm, draft })
</script>

<template>
  <section class="source-picker" aria-label="管理成果來源">
    <PickerWorkspace>
      <el-tabs v-model="sourceKind" aria-label="來源種類"><el-tab-pane label="展品" name="treasure" :disabled="disabled" /><el-tab-pane label="素材" name="material" :disabled="disabled" /><el-tab-pane label="實驗" name="experiment" :disabled="disabled" /></el-tabs>
      <p class="app-field-help">{{ sourceKind === 'treasure' ? '來源展品最多 20 件。' : sourceKind === 'material' ? '素材最多 20 筆，可使用任何完整網頁網址。' : '來源實驗最多 1 個，選擇另一個會替換原選項。' }}</p>
      <div v-if="sourceKind === 'material'" class="material-editor">
        <div v-for="(_material, index) in materials" :key="index" class="material-row">
          <MaterialLinkFields v-model="materials[index]!" :disabled="disabled" />
          <el-button link type="danger" :disabled="disabled" @click="materials.splice(index, 1)">移除素材</el-button>
        </div>
        <el-button :disabled="disabled || materials.length >= 20" @click="materials.push({ url: '', label: '', note: '' })">＋素材連結</el-button>
      </div>
      <template v-else>
        <el-input v-if="sourceKind === 'treasure'" v-model="keyword" :disabled="disabled" placeholder="依名稱搜尋來源" clearable aria-label="搜尋來源" />
        <el-skeleton v-if="query.isPending.value" :rows="3" animated />
        <el-button v-else-if="query.isError.value && !query.data.value" @click="query.refetch()">來源讀取失敗，重試</el-button>
        <div v-else class="source-options picker-results">
          <PickerOption v-for="item in candidates" :key="item.id" :title="item.title" :selected="isSelected(item)" :multiple="sourceKind === 'treasure'" :disabled="disabled" @select="select(item)">{{ item.metadata }}</PickerOption>
          <p v-if="!candidates.length" class="app-field-help">{{ keyword ? '沒有符合搜尋條件的來源。' : '目前沒有可選擇的來源。' }}</p>
          <div v-if="query.hasNextPage.value" class="load-more-row"><el-button :disabled="disabled" :loading="query.isFetchingNextPage.value" @click="query.fetchNextPage()">{{ query.isFetchNextPageError.value ? '後續來源讀取失敗，重試' : '載入更多' }}</el-button></div>
        </div>
      </template>
      <template #selection>
        <section aria-label="已選來源">
          <h3>已選來源</h3>
          <div v-for="(material, index) in materials" :key="index" class="material-row">
            <MaterialLinkItem :material="material" />
            <el-button link :disabled="disabled" @click="materials.splice(index, 1)">移除素材</el-button>
          </div>
          <TreasureSourceSummary :experiment="experiment" :treasures="treasures" :disabled="disabled" @remove="remove" />
        </section>
      </template>
    </PickerWorkspace>
  </section>
</template>

<style scoped>
.material-editor { display: grid; gap: var(--space-md); }
.material-row { display: grid; gap: var(--space-sm); padding: var(--space-sm); margin-bottom: var(--space-sm); border: 1px solid var(--el-border-color-light); border-radius: var(--radius-md); min-width: 0; }
</style>
