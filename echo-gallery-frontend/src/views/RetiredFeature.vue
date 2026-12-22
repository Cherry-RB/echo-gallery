<script setup lang="ts">
import PageHeader from '../components/ui/PageHeader.vue'
</script>

<template>
  <section class="app-page">
    <PageHeader title="此功能已退場" description="目標與議事廳已移除，請選擇要前往的工作區。" />
    <el-space wrap>
      <router-link to="/board/today"><el-button type="primary">收藏回流</el-button></router-link>
      <router-link to="/overview"><el-button>探索創作</el-button></router-link>
    </el-space>
  </section>
</template>
