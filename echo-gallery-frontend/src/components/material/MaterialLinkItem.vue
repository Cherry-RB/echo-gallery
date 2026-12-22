<script setup lang="ts">
import { computed } from 'vue'
import { materialError, type MaterialLink } from '../../types/material'
import ExpandableText from '../ExpandableText.vue'
const props = defineProps<{ material: MaterialLink }>()
const href = computed(() => materialError(props.material) ? undefined : props.material.url)
</script>

<template>
  <div class="material-item">
    <a v-if="href" :href="href" target="_blank" rel="noopener noreferrer">{{ material.label || material.url }}</a>
    <span v-else>{{ material.label || material.url || '尚未填寫網址' }}</span>
    <ExpandableText v-if="material.note" :content="material.note" />
    <slot />
  </div>
</template>

<style scoped>
.material-item { min-width: 0; overflow-wrap: anywhere; }
.material-item > a { color: var(--el-color-primary); }
</style>
