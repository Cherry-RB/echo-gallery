<script setup lang="ts">
defineProps<{
  title: string
  description?: string
}>()
</script>

<template>
  <header class="app-page-header">
    <div class="app-page-heading">
      <div class="app-page-title-row">
        <h1 class="app-page-title">{{ title }}</h1>
        <div v-if="$slots.titleSuffix" class="app-page-title-suffix">
          <slot name="titleSuffix" />
        </div>
      </div>
      <p v-if="description" class="app-page-description">{{ description }}</p>
    </div>
    <div v-if="$slots.actions" class="app-page-actions">
      <slot name="actions" />
    </div>
  </header>
</template>

<style scoped>
.app-page-title-row {
  display: flex;
  align-items: center;
  flex-wrap: wrap;
  gap: var(--space-md);
}

.app-page-title-suffix {
  display: flex;
  align-items: center;
  min-width: 0;
}
</style>
