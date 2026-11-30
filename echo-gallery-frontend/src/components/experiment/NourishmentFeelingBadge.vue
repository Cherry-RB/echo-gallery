<script setup lang="ts">
import type { NourishmentFeelingColor } from '../../types/experimentTask'

defineProps<{ name: string; color: NourishmentFeelingColor; archived?: boolean }>()
</script>

<template>
  <span class="feeling-badge" :class="`feeling-${color.toLowerCase()}`">
    <span>{{ name }}</span>
    <span v-if="archived" class="feeling-archived">已封存</span>
  </span>
</template>

<style scoped>
.feeling-badge { --feeling-color: #78828c; --feeling-bg: #f6f7f8; --feeling-border: #d9dee3; display: inline-flex; align-items: center; width: fit-content; max-width: 100%; padding: 3px 8px; border: 1px solid var(--feeling-border); border-radius: var(--radius-sm); background: var(--feeling-bg); color: var(--feeling-color); font-size: var(--type-secondary); font-weight: var(--weight-medium); line-height: 1.4; }
.feeling-archived { color: var(--el-text-color-secondary); }
.feeling-badge > span { min-width: 0; overflow-wrap: anywhere; }
.feeling-leaf { --feeling-color: #4f7659; --feeling-bg: #f1f8f2; --feeling-border: #c8decf; }
.feeling-lake { --feeling-color: #3f7092; --feeling-bg: #f0f7fb; --feeling-border: #c8deeb; }
.feeling-amber { --feeling-color: #8d6424; --feeling-bg: #fdf8ee; --feeling-border: #ecd9ae; }
.feeling-lavender { --feeling-color: #695a91; --feeling-bg: #f6f3fb; --feeling-border: #d9d1ed; }
.feeling-coral { --feeling-color: #92584f; --feeling-bg: #fcf4f2; --feeling-border: #e8c9c3; }
.feeling-mist { --feeling-color: #68737d; --feeling-bg: #f4f6f7; --feeling-border: #d5dbe0; }
</style>
