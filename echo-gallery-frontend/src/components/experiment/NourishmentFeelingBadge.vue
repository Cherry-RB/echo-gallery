<script setup lang="ts">
import type { NourishmentFeelingColor } from '../../types/experimentTask'

defineProps<{ name: string; color: NourishmentFeelingColor; archived?: boolean }>()
</script>

<template>
  <el-tag
    class="feeling-badge"
    :class="`feeling-${color.toLowerCase()}`"
    effect="light"
    :disable-transitions="true"
  >
    <span>{{ name }}</span>
    <span v-if="archived" class="feeling-archived">已封存</span>
  </el-tag>
</template>

<style scoped>
.feeling-badge {
  --feeling-color: #53616c;
  --feeling-bg: #eef1f3;
  --feeling-border: #aeb9c1;
  --el-tag-text-color: var(--feeling-color);
  --el-tag-bg-color: var(--feeling-bg);
  --el-tag-border-color: var(--feeling-border);
  display: inline-flex;
  width: fit-content;
  max-width: 100%;
  height: 26px;
  padding: 0 8px;
  border-radius: var(--el-border-radius-base);
  font-size: var(--type-secondary);
  font-weight: var(--weight-regular);
  line-height: 24px;
}
.feeling-archived { margin-left: var(--space-xs); color: var(--el-text-color-secondary); font-size: var(--type-meta); font-weight: var(--weight-regular); }
.feeling-badge > span { min-width: 0; overflow-wrap: anywhere; }
.feeling-leaf { --feeling-color: #2f6b43; --feeling-bg: #e7f5eb; --feeling-border: #91c9a1; }
.feeling-lake { --feeling-color: #245f86; --feeling-bg: #e6f3fa; --feeling-border: #8fc5e0; }
.feeling-amber { --feeling-color: #8a570e; --feeling-bg: #fff2d8; --feeling-border: #e3b65c; }
.feeling-lavender { --feeling-color: #5f4a91; --feeling-bg: #f0ebfb; --feeling-border: #b5a5dc; }
.feeling-coral { --feeling-color: #91483e; --feeling-bg: #fbe9e6; --feeling-border: #d99c93; }
.feeling-mist { --feeling-color: #53616c; --feeling-bg: #eef1f3; --feeling-border: #aeb9c1; }
</style>
