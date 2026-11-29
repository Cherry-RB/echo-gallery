<script setup lang="ts">
import { MoreFilled, Plus } from '@element-plus/icons-vue'
import { computed, nextTick, reactive, ref, watch } from 'vue'
import { useMutation, useQuery, useQueryClient } from '@tanstack/vue-query'
import { ElMessage, ElMessageBox } from 'element-plus'
import AppDialog from '../AppDialog.vue'
import PickerOption from '../ui/PickerOption.vue'
import { cardThemeBoardApi } from '../../utils/api/cardThemeBoardApi'
import { cardThemeBoardQueryKey, useCardThemeBoards } from '../../utils/composables/useCardThemeBoards'
import { tagApi } from '../../utils/api/tagApi'
import type { CardThemeBoard, CardThemeBoardTag, CardThemeBoardTagMode } from '../../types/cardThemeBoard'
import type { TagDto } from '../../types/tag'

const props = defineProps<{ modelValue: boolean }>()
const emit = defineEmits<{ 'update:modelValue': [value: boolean] }>()
const client = useQueryClient()
const themes = useCardThemeBoards()
const ordered = ref<CardThemeBoard[]>([])
const mode = ref<'directory' | 'editor'>('directory')
const editorReady = ref(false)
const editingId = ref<number | null>(null)
const originalWasDefault = ref(false)
const selectedTags = ref<Record<number, CardThemeBoardTag>>({})
const draftBaseline = ref('')
const nameMode = ref<'automatic' | 'manual'>('automatic')
const tagSearch = ref('')
const debouncedTagSearch = ref('')
const tagPage = ref(0)
const reordering = ref(false)
const showingTagSearch = ref(false)
const showingAllCommonTags = ref(false)
let searchTimer: ReturnType<typeof setTimeout> | undefined

const editor = reactive<{ name: string; tagMode: CardThemeBoardTagMode; makeDefault: boolean }>({
  name: '',
  tagMode: 'OR',
  makeDefault: false,
})

watch(() => themes.data.value, value => { ordered.value = value ? [...value] : [] }, { immediate: true })
watch(() => props.modelValue, visible => {
  if (!visible) resetEditor()
})
watch(tagSearch, value => {
  tagPage.value = 0
  if (searchTimer) clearTimeout(searchTimer)
  searchTimer = setTimeout(() => { debouncedTagSearch.value = value.trim() }, 200)
})

const tagResults = useQuery({
  queryKey: computed(() => ['tags', 'theme-board-picker', debouncedTagSearch.value, tagPage.value]),
  queryFn: () => tagApi.getTags(debouncedTagSearch.value, tagPage.value, 20),
  enabled: computed(() => props.modelValue && mode.value === 'editor'),
})

watch(() => tagResults.data.value?.content, tags => {
  tags?.forEach(tag => {
    if (selectedTags.value[tag.id]) selectedTags.value[tag.id] = toThemeTag(tag)
  })
}, { immediate: true })

const selectedTagList = computed(() => Object.values(selectedTags.value)
  .sort((left, right) => left.name.localeCompare(right.name, 'zh-Hant')))
const candidateTags = computed(() => tagResults.data.value?.content ?? [])
const visibleCandidateTags = computed(() => {
  if (tagSearch.value.trim() || showingAllCommonTags.value) return candidateTags.value
  return candidateTags.value.slice(0, 8)
})
const canShowMoreCommonTags = computed(() => !tagSearch.value.trim()
  && (candidateTags.value.length > 8 || (tagResults.data.value?.totalPages ?? 0) > 1))
const editorOpen = computed(() => mode.value === 'editor')
const editorDraft = computed(() => editorOpen.value
  ? { id: editingId.value, name: editor.name, tagMode: editor.tagMode, makeDefault: editor.makeDefault, tagIds: selectedTagList.value.map(tag => tag.id) }
  : undefined)
const canSave = computed(() => editor.name.trim().length > 0 && selectedTagList.value.length > 0)
const dialogTitle = computed(() => editorOpen.value
  ? editingId.value == null ? '建立主題' : '編輯主題'
  : '主題看板')
const dialogWidth = computed(() => editorOpen.value
  ? 'min(680px, calc(100vw - 32px))'
  : 'min(620px, calc(100vw - 32px))')

watch([selectedTagList, () => editor.tagMode], () => {
  if (nameMode.value === 'automatic') editor.name = suggestedName(selectedTagList.value, editor.tagMode)
})

function toThemeTag(tag: TagDto): CardThemeBoardTag { return { id: tag.id, name: tag.name } }

function suggestedName(tags: CardThemeBoardTag[], tagMode: CardThemeBoardTagMode) {
  const separator = tagMode === 'AND' ? ' & ' : ' / '
  const names = tags.map(tag => tag.name.trim()).filter(Boolean)
    .sort((left, right) => left.localeCompare(right, 'zh-Hant'))
  if (!names.length) return ''
  const fullName = names.join(separator)
  if (fullName.length <= 100) return fullName
  const visible: string[] = []
  for (const name of names) {
    const candidate = [...visible, name].join(separator)
    const omittedCount = names.length - visible.length - 1
    const suffix = omittedCount > 0 ? ` 等 ${omittedCount + 1} 個標籤` : ''
    if ((candidate + suffix).length > 100) break
    visible.push(name)
  }
  if (!visible.length) return `${names[0].slice(0, 99)}…`
  return `${visible.join(separator)} 等 ${names.length - visible.length} 個標籤`
}

function currentDraftSnapshot() { return JSON.stringify(editorDraft.value) }

async function confirmDiscardIfNeeded() {
  if (!editorOpen.value || currentDraftSnapshot() === draftBaseline.value) return true
  try {
    await ElMessageBox.confirm('尚有未儲存的主題設定，確定要放棄嗎？', '放棄變更', {
      type: 'warning', confirmButtonText: '放棄變更', cancelButtonText: '繼續編輯',
    })
    return true
  } catch { return false }
}

function initializeEditor(theme: CardThemeBoard | null) {
  editorReady.value = false
  editingId.value = theme?.id ?? null
  originalWasDefault.value = theme?.isDefault ?? false
  editor.tagMode = theme?.tagMode ?? 'OR'
  selectedTags.value = Object.fromEntries((theme?.tags ?? []).map(tag => [tag.id, { ...tag }]))
  const generated = suggestedName(theme?.tags ?? [], editor.tagMode)
  nameMode.value = theme && theme.name !== generated ? 'manual' : 'automatic'
  editor.name = theme?.name ?? generated
  editor.makeDefault = theme?.isDefault ?? false
  tagSearch.value = ''
  debouncedTagSearch.value = ''
  tagPage.value = 0
  showingTagSearch.value = false
  showingAllCommonTags.value = false
  mode.value = 'editor'
  void nextTick(() => {
    draftBaseline.value = currentDraftSnapshot()
    editorReady.value = true
  })
}

async function openNew() { if (await confirmDiscardIfNeeded()) initializeEditor(null) }
async function openEdit(theme: CardThemeBoard) { if (await confirmDiscardIfNeeded()) initializeEditor(theme) }

async function returnToDirectory() {
  if (!await confirmDiscardIfNeeded()) return
  resetEditor()
}

function resetEditor() {
  editorReady.value = false
  mode.value = 'directory'
  editingId.value = null
  selectedTags.value = {}
  draftBaseline.value = ''
  tagSearch.value = ''
  debouncedTagSearch.value = ''
  showingTagSearch.value = false
  showingAllCommonTags.value = false
}

function toggleTagSearch() {
  showingTagSearch.value = !showingTagSearch.value
  if (!showingTagSearch.value) tagSearch.value = ''
}

function toggleTag(tag: TagDto) {
  if (selectedTags.value[tag.id]) {
    removeSelectedTag(tag.id)
    return
  }
  selectedTags.value = { ...selectedTags.value, [tag.id]: toThemeTag(tag) }
}

function removeSelectedTag(id: number) {
  const next = { ...selectedTags.value }
  delete next[id]
  selectedTags.value = next
}

function handleNameInput() { nameMode.value = 'manual' }
function resetAutomaticName() {
  nameMode.value = 'automatic'
  editor.name = suggestedName(selectedTagList.value, editor.tagMode)
}

const save = useMutation({
  mutationFn: async () => {
    const data = { name: editor.name.trim(), tagIds: selectedTagList.value.map(tag => tag.id), tagMode: editor.tagMode }
    const saved = editingId.value == null ? await cardThemeBoardApi.create(data) : await cardThemeBoardApi.update(editingId.value, data)
    if (editor.makeDefault) await cardThemeBoardApi.setDefault(saved.id)
    else if (originalWasDefault.value) await cardThemeBoardApi.clearDefault()
  },
  onSuccess: async () => {
    await client.invalidateQueries({ queryKey: cardThemeBoardQueryKey })
    await client.invalidateQueries({ queryKey: ['cards'] })
    ElMessage.success('主題看板已儲存。')
    resetEditor()
  },
  onError: (error: any) => ElMessage.error(error.response?.data?.message || '無法儲存主題看板。'),
})

async function moveTheme(index: number, offset: number) {
  const nextIndex = index + offset
  if (nextIndex < 0 || nextIndex >= ordered.value.length || reordering.value) return
  const previous = [...ordered.value]
  const next = [...ordered.value]
  const [theme] = next.splice(index, 1)
  if (!theme) return
  next.splice(nextIndex, 0, theme)
  ordered.value = next
  reordering.value = true
  try {
    await cardThemeBoardApi.reorder(next.map(item => item.id))
    await client.invalidateQueries({ queryKey: cardThemeBoardQueryKey })
  } catch (error: any) {
    ordered.value = previous
    ElMessage.error(error.response?.data?.message || '無法更新主題排序。')
  } finally { reordering.value = false }
}

function handleThemeCommand(command: string, theme: CardThemeBoard, index: number) {
  if (command === 'move-up') void moveTheme(index, -1)
  if (command === 'move-down') void moveTheme(index, 1)
  if (command === 'delete') void deleteTheme(theme)
}

async function deleteTheme(theme: CardThemeBoard) {
  try {
    await ElMessageBox.confirm(`刪除「${theme.name}」只會移除主題設定，不會刪除任何卡片或標籤。`, '刪除主題看板', {
      type: 'warning', confirmButtonText: '刪除主題', cancelButtonText: '取消',
    })
  } catch { return }
  try {
    await cardThemeBoardApi.delete(theme.id)
    await client.invalidateQueries({ queryKey: cardThemeBoardQueryKey })
    await client.invalidateQueries({ queryKey: ['cards'] })
    if (editingId.value === theme.id) await returnToDirectory()
    ElMessage.success('主題看板已刪除。')
  } catch (error: any) { ElMessage.error(error.response?.data?.message || '無法刪除主題看板。') }
}

function closeDialog(value: boolean) { if (!value) emit('update:modelValue', false) }
</script>

<template>
  <AppDialog
    :model-value="modelValue"
    :title="dialogTitle"
    :width="dialogWidth"
    :pattern="editorOpen ? 'form' : 'compact-form'"
    scroll-body
    :busy="save.isPending.value || reordering"
    :draft="editorDraft"
    :draft-ready="editorReady"
    @update:model-value="closeDialog"
  >
    <template v-if="!editorOpen">
      <div class="directory-heading">
        <span v-if="ordered.length" class="theme-count">已建立 {{ ordered.length }} 個主題</span>
        <el-button type="primary" :icon="Plus" @click="openNew">建立主題</el-button>
      </div>
      <p v-if="themes.isPending.value" class="dialog-hint">正在載入主題…</p>
      <p v-else-if="themes.isError.value" class="dialog-hint">無法載入主題，請關閉後重試。</p>
      <div v-else-if="!ordered.length" class="directory-empty">
        <p>還沒有主題。</p>
        <el-button type="primary" plain @click="openNew">建立第一個主題</el-button>
      </div>
      <ol v-else class="theme-list">
        <li v-for="(theme, index) in ordered" :key="theme.id" class="theme-row">
          <button type="button" class="theme-open" @click="openEdit(theme)">
            <span class="theme-row-heading"><strong>{{ theme.name }}</strong><el-tag v-if="theme.isDefault" size="small" effect="plain">預設</el-tag></span>
            <span class="theme-tag-list"><el-tag v-for="tag in theme.tags" :key="tag.id" size="small" effect="plain">{{ tag.name }}</el-tag><span v-if="theme.tags.length > 1" class="theme-meta">・{{ theme.tagMode === 'AND' ? 'AND：全部都要有' : 'OR：任一個即可' }}</span><span v-if="!theme.tags.length" class="needs-setup">需要重新設定標籤</span></span>
          </button>
          <div class="theme-actions">
            <el-dropdown trigger="click" @command="(command: string) => handleThemeCommand(command, theme, index)">
              <el-button text circle :icon="MoreFilled" :disabled="reordering" :aria-label="`${theme.name} 的更多操作`" />
              <template #dropdown>
                <el-dropdown-menu>
                  <el-dropdown-item command="move-up" :disabled="index === 0 || reordering">上移</el-dropdown-item>
                  <el-dropdown-item command="move-down" :disabled="index === ordered.length - 1 || reordering">下移</el-dropdown-item>
                  <el-dropdown-item command="delete" divided class="delete-action">刪除主題</el-dropdown-item>
                </el-dropdown-menu>
              </template>
            </el-dropdown>
          </div>
        </li>
      </ol>
    </template>

    <template v-else>
      <div class="editor-heading"><el-button text class="back-button" @click="returnToDirectory">← 主題看板</el-button><p class="dialog-intro">設定哪些標籤共同構成這個主題範圍。</p></div>
      <el-form class="theme-form" label-position="top" @submit.prevent="canSave && save.mutate()">
        <el-form-item label="標籤" required>
          <div class="tag-picker-header"><strong>{{ tagSearch.trim() ? '搜尋結果' : '常用標籤' }}</strong><div class="tag-picker-actions"><el-button v-if="canShowMoreCommonTags" text size="small" @click="showingAllCommonTags = !showingAllCommonTags">{{ showingAllCommonTags ? '收起' : '顯示更多' }}</el-button><el-button text size="small" @click="toggleTagSearch">{{ showingTagSearch ? '收起搜尋' : '找其他標籤' }}</el-button></div></div>
          <el-input v-if="showingTagSearch" v-model="tagSearch" clearable placeholder="輸入標籤名稱" class="tag-search" />
          <div v-if="tagResults.isPending.value" class="tag-state">正在載入標籤…</div>
          <div v-else-if="tagResults.isError.value" class="tag-state">無法載入標籤，請調整搜尋後重試。</div>
          <template v-else>
            <div class="tag-results">
              <PickerOption v-for="tag in visibleCandidateTags" :key="tag.id" :selected="Boolean(selectedTags[tag.id])" :multiple="true" :title="tag.name" @select="toggleTag(tag)">目前有 {{ tag.cardCount }} 張未封存卡片</PickerOption>
              <p v-if="!candidateTags.length" class="dialog-hint"><template v-if="tagSearch.trim()">沒有符合「{{ tagSearch.trim() }}」的標籤。</template><template v-else>目前還沒有可選標籤。</template></p>
            </div>
          </template>
          <el-pagination v-if="(tagSearch.trim() || showingAllCommonTags) && (tagResults.data.value?.totalPages ?? 0) > 1" small background layout="prev, pager, next" :current-page="tagPage + 1" :page-count="tagResults.data.value?.totalPages ?? 0" @current-change="(page: number) => tagPage = page - 1" />
          <div v-if="selectedTagList.length" class="selected-tags" aria-label="已選擇標籤"><span class="selection-label">已選 {{ selectedTagList.length }}</span><el-tag v-for="tag in selectedTagList" :key="tag.id" closable @close="removeSelectedTag(tag.id)">{{ tag.name }}</el-tag></div>
        </el-form-item>
        <el-form-item v-if="selectedTagList.length > 1" label="篩選條件" required><el-radio-group v-model="editor.tagMode"><el-radio-button value="OR">OR：任一個標籤</el-radio-button><el-radio-button value="AND">AND：全部標籤</el-radio-button></el-radio-group></el-form-item>
        <el-form-item label="主題名稱" required><div class="name-field"><el-input v-model="editor.name" maxlength="100" show-word-limit placeholder="例如：電影編劇" @input="handleNameInput" /><el-button v-if="nameMode === 'manual'" text type="primary" @click="resetAutomaticName">改回依標籤命名</el-button></div></el-form-item>
        <el-checkbox v-model="editor.makeDefault">設為預設主題</el-checkbox>
      </el-form>
    </template>

    <template #footer="{ requestClose }">
      <el-button @click="requestClose">{{ editorOpen ? '取消' : '關閉' }}</el-button>
      <el-button v-if="editorOpen" type="primary" :disabled="!canSave" :loading="save.isPending.value" @click="save.mutate()">{{ editingId == null ? '建立主題' : '儲存變更' }}</el-button>
    </template>
  </AppDialog>
</template>

<style scoped>
.dialog-intro,
.dialog-hint,
.tag-state {
  margin: 0;
  color: var(--el-text-color-secondary);
  font-size: var(--type-secondary);
  line-height: var(--leading-ui);
}

.directory-heading {
  display: flex;
  align-items: center;
  justify-content: space-between;
  gap: var(--space-md);
  margin-bottom: var(--space-md);
}

.theme-count {
  color: var(--el-text-color-secondary);
  font-size: var(--type-secondary);
}

.directory-empty {
  display: grid;
  min-height: 144px;
  place-items: center;
  align-content: center;
  gap: var(--space-md);
  border: 1px dashed var(--el-border-color);
  border-radius: var(--radius-md);
  color: var(--el-text-color-secondary);
  text-align: center;
}

.directory-empty p {
  margin: 0;
  color: var(--el-text-color-primary);
  font-weight: 600;
}

.theme-list {
  margin: 0;
  padding: 0;
  border-top: 1px solid var(--el-border-color-lighter);
  list-style: none;
}

.theme-row {
  display: flex;
  min-width: 0;
  align-items: center;
  gap: var(--space-sm);
  padding: var(--space-md) 0;
  border-bottom: 1px solid var(--el-border-color-lighter);
}

.theme-open {
  display: grid;
  min-width: 0;
  flex: 1;
  gap: var(--space-xs);
  padding: 0;
  border: 0;
  background: transparent;
  color: inherit;
  cursor: pointer;
  text-align: left;
}

.theme-open:hover strong { color: var(--el-color-primary); }
.theme-open:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 4px; }

.theme-row-heading,
.theme-tag-list,
.theme-actions {
  display: flex;
  min-width: 0;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-xs);
}

.theme-row-heading strong {
  overflow-wrap: anywhere;
  font-size: var(--type-secondary);
}

.theme-meta,
.needs-setup,
.selection-label {
  color: var(--el-text-color-secondary);
  font-size: var(--type-meta);
}

.needs-setup { color: var(--el-color-warning); }
.theme-actions { flex: 0 0 auto; }

.editor-heading { margin-bottom: var(--space-lg); }
.back-button { padding-inline: 0; margin-bottom: var(--space-xs); }

.theme-form :deep(.el-form-item__content) {
  display: flex;
  width: 100%;
  flex-direction: column;
  align-items: stretch;
  line-height: inherit;
}

.theme-form :deep(.el-form-item) { margin-bottom: var(--space-lg); }

.theme-form :deep(.el-input),
.tag-picker-header,
.tag-results,
.selected-tags,
.tag-state,
.theme-form :deep(.el-pagination) {
  width: 100%;
  box-sizing: border-box;
}

.tag-picker-header,
.tag-picker-actions {
  display: flex;
  align-items: center;
  gap: var(--space-xs);
}

.tag-picker-header {
  justify-content: space-between;
  margin-bottom: var(--space-sm);
}

.tag-picker-header strong { font-size: var(--type-secondary); }
.tag-search { margin-bottom: var(--space-sm); }

.tag-results {
  display: grid;
  gap: var(--space-xs);
}

.tag-results :deep(.picker-option) { padding: var(--space-xs) var(--space-sm); }
.tag-results :deep(.picker-metadata) { margin-top: 0; }

.selected-tags {
  display: flex;
  min-height: 32px;
  flex-wrap: wrap;
  align-items: center;
  gap: var(--space-xs);
  margin-top: var(--space-md);
  padding: var(--space-xs);
  border-radius: var(--radius-sm);
  background: var(--surface-subtle);
}

.name-field { display: grid; width: 100%; gap: var(--space-2xs); }
.name-field .el-button { justify-self: start; padding-inline: 0; }

@media (max-width: 760px) {
  .directory-heading { align-items: stretch; flex-direction: column; }
  .theme-row { align-items: flex-start; }
  .tag-picker-header { align-items: flex-start; flex-direction: column; }
}
</style>
