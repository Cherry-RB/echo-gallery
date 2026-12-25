<script setup lang="ts">
import { CaretTop } from '@element-plus/icons-vue'
import { ElBacktop } from 'element-plus'

const respectReducedMotion = (event: MouseEvent) => {
  if (!window.matchMedia('(prefers-reduced-motion: reduce)').matches) return
  event.stopPropagation()
  document.documentElement.scrollTo({ top: 0, behavior: 'instant' })
}
</script>

<template>
  <ElBacktop class="detail-back-top" :right="50" :bottom="50">
    <button type="button" class="detail-back-top-button" aria-label="回到頁首" @click="respectReducedMotion">
      <CaretTop aria-hidden="true" />
    </button>
  </ElBacktop>
</template>

<style scoped>
.detail-back-top-button { display: grid; place-items: center; width: 100%; height: 100%; padding: 0; border: 0; border-radius: 50%; color: inherit; background: transparent; cursor: pointer; }
.detail-back-top-button svg { width: 1em; height: 1em; font-size: var(--type-section-title); }
.detail-back-top-button:focus-visible { outline: 2px solid var(--el-color-primary); outline-offset: 2px; }
@media (max-width: 760px) {
  .detail-back-top { right: calc(var(--space-md) + env(safe-area-inset-right, 0px)) !important; bottom: calc(var(--space-md) + env(safe-area-inset-bottom, 0px)) !important; }
}
</style>
