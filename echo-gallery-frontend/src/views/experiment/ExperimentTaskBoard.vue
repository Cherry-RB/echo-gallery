<script setup lang="ts">
import { ref } from 'vue'
import { Plus } from '@element-plus/icons-vue'
import PageHeader from '../../components/ui/PageHeader.vue'
import ExperimentModuleNav from '../../components/experiment/ExperimentModuleNav.vue'
import ExperimentTaskCollection from '../../components/experiment/ExperimentTaskCollection.vue'
const collection = ref<InstanceType<typeof ExperimentTaskCollection>>()
</script>

<template>
  <section class="experiment-task-page app-list-page app-page app-page--workspace">
    <PageHeader title="實驗場" description="在不同實驗之間，找一個現在願意嘗試的行動。">
      <template #titleSuffix><ExperimentModuleNav /></template>
      <template #actions><el-button @click="collection?.openFeelingManager()">管理滋養感受</el-button><el-button type="primary" :icon="Plus" @click="collection?.openCreate()">建立任務牌</el-button></template>
    </PageHeader>
    <div class="task-board app-workspace"><ExperimentTaskCollection ref="collection" standalone /></div>
  </section>
</template>

<style scoped>
.experiment-task-page { width: 100%; box-sizing: border-box; }
.task-board { min-width: 0; }
</style>
