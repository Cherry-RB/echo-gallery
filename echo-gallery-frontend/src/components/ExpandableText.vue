<script setup lang="ts">
import { nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'

const props = withDefaults(defineProps<{
  content: string
  lines?: number
  inlineToggle?: boolean
}>(), {
  lines: 6,
  inlineToggle: false,
})

const contentElement = ref<HTMLElement>()
const expanded = ref(false)
const canExpand = ref(false)

const measureOverflow = () => {
  if (!contentElement.value || expanded.value) return
  canExpand.value = contentElement.value.scrollHeight > contentElement.value.clientHeight + 1
}

const toggleExpanded = async () => {
  expanded.value = !expanded.value
  if (!expanded.value) {
    await nextTick()
    measureOverflow()
  }
}

const handleResize = () => {
  if (!expanded.value) measureOverflow()
}

watch(
  () => [props.content, props.lines],
  async () => {
    expanded.value = false
    await nextTick()
    measureOverflow()
  },
)

onMounted(async () => {
  await nextTick()
  measureOverflow()
  window.addEventListener('resize', handleResize)
})

onBeforeUnmount(() => {
  window.removeEventListener('resize', handleResize)
})
</script>

<template>
  <div class="expandable-text" :class="{ 'inline-toggle': inlineToggle, expanded }">
    <el-tooltip :content="content" :disabled="expanded || !canExpand" :show-after="400" placement="top" popper-class="content-tooltip">
      <p
        ref="contentElement"
        class="expandable-content"
        :class="{ expanded }"
        :style="expanded ? undefined : { WebkitLineClamp: String(lines) }"
      >
        {{ content }}
      </p>
    </el-tooltip>
    <button
      v-if="canExpand || expanded"
      type="button"
      class="expand-button"
      :aria-expanded="expanded"
      @click.stop="toggleExpanded"
    >
      {{ expanded ? '收起' : '展開全文' }}
    </button>
  </div>
</template>

<style scoped>
.expandable-content {
  display: -webkit-box;
  margin: 0;
  overflow: hidden;
  overflow-wrap: anywhere;
  white-space: pre-wrap;
  -webkit-box-orient: vertical;
}

.expandable-content.expanded {
  display: block;
  overflow: visible;
}

.expand-button {
  margin-top: 8px;
  padding: 0;
  border: 0;
  background: transparent;
  color: var(--el-color-primary);
  font: inherit;
  font-size: var(--type-caption);
  cursor: pointer;
}

.inline-toggle:not(.expanded) { position: relative; }
.inline-toggle:not(.expanded) .expandable-content { padding-right: 58px; }
.inline-toggle:not(.expanded) .expand-button { position: absolute; right: 0; bottom: 0; margin: 0; padding-left: 6px; background: linear-gradient(90deg, transparent, var(--el-bg-color) 8px); }
.inline-toggle.expanded .expand-button { margin-top: var(--space-2xs); }

.expand-button:hover,
.expand-button:focus-visible {
  color: var(--el-color-primary-light-3);
  text-decoration: underline;
}
</style>
