<template>
  <nav class="experiment-module-nav" aria-label="實驗場功能">
    <RouterLink to="/experiments/templates" active-class="active">試法模板</RouterLink>
    <RouterLink to="/experiments/tasks" active-class="active">研究問題</RouterLink>
    <RouterLink to="/experiments" active-class="active" exact-active-class="active">研究領域</RouterLink>
  </nav>
</template>

<style scoped>
.experiment-module-nav { display: inline-flex; width: fit-content; }
.experiment-module-nav a { position: relative; min-width: 68px; padding: 7px 14px; border: 1px solid var(--el-border-color); color: var(--el-text-color-regular); font-size: var(--type-secondary); line-height: 1.4; text-align: center; text-decoration: none; }
.experiment-module-nav a + a { margin-left: -1px; }
.experiment-module-nav a:first-child { border-radius: var(--radius-sm) 0 0 var(--radius-sm); }
.experiment-module-nav a:last-child { border-radius: 0 var(--radius-sm) var(--radius-sm) 0; }
.experiment-module-nav a:hover { z-index: 1; color: var(--el-color-primary); border-color: var(--el-color-primary-light-5); }
.experiment-module-nav a:focus-visible { z-index: 2; outline: 2px solid var(--el-color-primary); outline-offset: -2px; }
.experiment-module-nav a.active { z-index: 1; background: var(--el-color-primary); border-color: var(--el-color-primary); color: var(--el-color-white); font-weight: var(--weight-medium); }
@media (max-width: 760px) { .experiment-module-nav { max-width: 100%; overflow-x: auto; } .experiment-module-nav a { white-space: nowrap; } }
</style>
