<script setup lang="ts" generic="T">
import { computed, ref, watch } from 'vue'
import AppDialog from '../AppDialog.vue'

const props = defineProps<{
  items: T[]
  label: string
  empty: string
  itemKey: (item: T) => number
  searchText: (item: T) => string
  suspended?: boolean
}>()

const previewSize = 5
const pageSize = 10
const open = ref(false)
const keyword = ref('')
const page = ref(1)
const filtered = computed(() => {
  const query = keyword.value.trim().toLocaleLowerCase()
  return props.items.filter(item => props.searchText(item).toLocaleLowerCase().includes(query))
})
const pageItems = computed(() => filtered.value.slice((page.value - 1) * pageSize, page.value * pageSize))
watch(keyword, () => { page.value = 1 })
watch(() => filtered.value.length, count => {
  page.value = Math.min(page.value, Math.max(1, Math.ceil(count / pageSize)))
})
const showAll = () => {
  keyword.value = ''
  page.value = 1
  open.value = true
}
</script>

<template>
  <ul v-if="items.length" class="relation-items">
    <li v-for="item in items.slice(0, previewSize)" :key="itemKey(item)"><slot :item="item" /></li>
  </ul>
  <p v-else class="app-field-help">{{ empty }}</p>
  <el-button v-if="items.length > previewSize" class="relation-all" link type="primary" @click="showAll">
    查看全部{{ label }}（{{ items.length }}）
  </el-button>
  <AppDialog v-if="open && !suspended" v-model="open" :title="'查看全部' + label" scroll-body
    width="min(620px, calc(100vw - 32px))">
    <el-input v-model="keyword" clearable :placeholder="'搜尋' + label" :aria-label="'搜尋' + label" />
    <p class="app-field-help" aria-live="polite">{{ filtered.length }} 筆{{ label }}</p>
    <ul v-if="pageItems.length" class="relation-items">
      <li v-for="item in pageItems" :key="itemKey(item)"><slot :item="item" /></li>
    </ul>
    <p v-else class="app-field-help">{{ keyword.trim() ? '沒有符合搜尋的結果。' : empty }}</p>
    <el-pagination v-if="filtered.length > pageSize" v-model:current-page="page"
      class="app-list-pagination" :total="filtered.length" :page-size="pageSize" layout="prev, pager, next" />
    <template #footer="{ requestClose }"><el-button @click="requestClose">關閉</el-button></template>
  </AppDialog>
</template>

<style scoped>
.relation-items { display: grid; gap: var(--space-xs); margin: 0; padding: 0; list-style: none; }
.relation-items > li { min-width: 0; }
.relation-items > li + li { border-top: 1px solid var(--el-border-color-lighter); padding-top: var(--space-xs); }
.relation-all { margin-top: var(--space-sm); }
.app-field-help + .relation-items { margin-top: var(--space-sm); }
</style>
