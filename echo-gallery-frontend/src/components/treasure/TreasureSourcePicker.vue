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

const props = defineProps<{ treasureId?: number; sourceTreasures: TreasureReference[]; materials: MaterialItem[]; disabled?: boolean }>()
const emit = defineEmits<{ confirm: [{ treasures: TreasureReference[]; materials: MaterialItem[] }] }>()
const sourceKind = ref<'treasure' | 'material'>('treasure'), keyword = ref('')
const treasures = ref([...props.sourceTreasures]), materials = ref(props.materials.map(item => ({ ...item })))
const query = useInfiniteQuery({
  queryKey: computed(() => ['treasure-source-picker', keyword.value.trim()]),
  enabled: computed(() => sourceKind.value === 'treasure'),
  initialPageParam: 0,
  queryFn: ({ pageParam }) => treasureApi.list({ keyword: keyword.value.trim(), page: pageParam, size: 10 }),
  getNextPageParam: (lastPage, _pages, page) => page + 1 < lastPage.totalPages ? page + 1 : undefined,
})
const candidates = computed(() => (query.data.value?.pages.flatMap(page => page.content) ?? []).filter(item => item.id !== props.treasureId))
const isSelected = (item: TreasureReference) => treasures.value.some(source => source.id === item.id)
const select = (item: TreasureReference) => {
  if (props.disabled) return
  if (isSelected(item)) treasures.value = treasures.value.filter(source => source.id !== item.id)
  else if (treasures.value.length < 20) treasures.value.push({ id: item.id, title: item.title })
  else ElMessage.warning('最多選擇 20 件來源展品')
}
const remove = (_kind: 'treasure', id: number) => { treasures.value = treasures.value.filter(item => item.id !== id) }
const confirm = () => {
  if (props.disabled) return
  const error = materials.value.map(materialError).find(Boolean)
  if (error) { ElMessage.error(error); return }
  emit('confirm', { treasures: [...treasures.value], materials: materials.value.map(item => ({ ...normalizeMaterial(item), id: item.id })) })
}
const draft = computed(() => [materials.value, treasures.value.map(item => item.id)])
defineExpose({ confirm, draft })
</script>
<template>
  <section class="source-picker">
    <PickerWorkspace>
      <el-tabs v-model="sourceKind" aria-label="來源種類"><el-tab-pane label="展品" name="treasure" :disabled="disabled" /><el-tab-pane label="素材" name="material" :disabled="disabled" /></el-tabs>
      <div v-if="sourceKind === 'material'" class="material-editor">
        <div v-for="(_item, index) in materials" :key="index" class="material-row">
          <MaterialLinkFields v-model="materials[index]!" :disabled="disabled" />
          <el-button link type="danger" :disabled="disabled" @click="materials.splice(index, 1)">移除素材</el-button>
        </div>
        <el-button link type="primary" :disabled="disabled || materials.length >= 20" @click="materials.push({ url: '', label: '', note: '' })">＋素材連結</el-button>
      </div>
      <template v-else>
        <el-input v-model="keyword" :disabled="disabled" placeholder="依名稱搜尋來源展品" clearable aria-label="搜尋來源" />
        <el-skeleton v-if="query.isPending.value" :rows="3" animated />
        <el-button v-else-if="query.isError.value && !query.data.value" @click="query.refetch()">來源讀取失敗，重試</el-button>
        <div v-else class="source-options picker-results">
          <PickerOption v-for="item in candidates" :key="item.id" :title="item.title" :selected="isSelected(item)" multiple :disabled="disabled" @select="select(item)">展品</PickerOption>
          <p v-if="!candidates.length" class="app-field-help">目前沒有符合條件的來源展品。</p>
          <div v-if="query.hasNextPage.value" class="load-more-row"><el-button :disabled="disabled" :loading="query.isFetchingNextPage.value" @click="query.fetchNextPage()">{{ query.isFetchNextPageError.value ? '後續來源讀取失敗，重試' : '載入更多' }}</el-button></div>
        </div>
      </template>
      <template #selection>
        <section aria-label="已選來源">
          <h3>已選來源</h3>
          <div v-for="(item, index) in materials" :key="index" class="material-row"><MaterialLinkItem :material="item" /><el-button link :disabled="disabled" @click="materials.splice(index, 1)">移除素材</el-button></div>
          <TreasureSourceSummary :treasures="treasures" :disabled="disabled" @remove="remove" />
        </section>
      </template>
    </PickerWorkspace>
  </section>
</template>
<style scoped>
.material-editor { display: grid; gap: var(--space-md); }
.material-row { display: grid; gap: var(--space-sm); padding: var(--space-sm); margin-bottom: var(--space-sm); border: 1px solid var(--el-border-color-light); border-radius: var(--radius-md); min-width: 0; }
</style>
