<template>
  <nav class="experiment-module-nav" aria-label="實驗場功能">
    <RouterLink to="/experiments" active-class="active" exact-active-class="active">實驗主題</RouterLink>
    <RouterLink to="/experiments/tasks" active-class="active">任務榜</RouterLink>
  </nav>
</template>

<style scoped>
.experiment-module-nav { display: flex; gap: var(--space-2xs); width: fit-content; margin-top: calc(-1 * var(--space-xs)); margin-bottom: var(--space-md); padding: 4px; border-radius: var(--radius-md); background: var(--el-fill-color-light); }
.experiment-module-nav a { padding: 7px 14px; border-radius: var(--radius-sm); color: var(--el-text-color-secondary); font-size: var(--type-secondary); text-decoration: none; }
.experiment-module-nav a:hover, .experiment-module-nav a:focus-visible { color: var(--el-text-color-primary); }
.experiment-module-nav a.active { background: var(--el-bg-color); color: var(--el-color-primary); box-shadow: var(--shadow-xs); font-weight: var(--weight-semibold); }
@media (max-width: 760px) { .experiment-module-nav { max-width: 100%; overflow-x: auto; } .experiment-module-nav a { white-space: nowrap; } }
</style>
