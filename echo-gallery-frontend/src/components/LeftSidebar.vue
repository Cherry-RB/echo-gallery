<script setup lang="ts">
import { ref, computed } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { ElMessage, ElMessageBox } from 'element-plus'
// 🌟 引入原有與新加入的 Element Plus 官方圖示
import {
  Calendar,
  Postcard,
  MessageBox,
  Refresh,
  Search,
  Plus,
  RemoveFilled,
  CollectionTag,
  Aim,
  Trophy,

  Menu
} from '@element-plus/icons-vue'
import { useAuthStore } from '../stores/authStore';
import { storeToRefs } from 'pinia';
import ThemeSwitcher from './ThemeSwitcher.vue'
import { workspaceEntries } from '../utils/workspaces'

const route = useRoute();
const router = useRouter();
const authStore = useAuthStore();
const emit = defineEmits<{
  'open-quick-create': []
}>()

const { isAuthenticated, username } = storeToRefs(authStore)
const isDemoSession = computed(() => localStorage.getItem('demoSession') === 'true')

const userProfile = ref({
  name: username,
  avatar: 'https://cube.elemecdn.com/0/88/03b0d39583f48206768a7534e55bcpng.png',
})

const workspace = computed(() => route.meta.workspace === 'studio' ? 'studio' : 'collection')
const workspaceEntry = computed(() => workspaceEntries[workspace.value])
const menuItems = computed(() => workspace.value === 'collection' ? [
  { name: '今日回流', path: '/board/today', icon: Calendar },
  { name: '全部卡片', path: '/board/all', icon: Postcard },
  { name: '標籤管理', path: '/center/tag', icon: CollectionTag },
  { name: '卡片查詢', path: '/search', icon: Search },
  { name: '回流狀態', path: '/overview/cards', icon: Menu },
] : [
  { name: '總覽', path: '/overview', icon: Menu },
  { name: '思考場', path: '/thinking', icon: Aim },
  { name: '創作台', path: '/works', icon: MessageBox },
  { name: '展覽館', path: '/treasures', icon: Trophy },
])
const switchWorkspace = (value: string | number | boolean | undefined) => {
  if (value === 'collection' || value === 'studio') void router.push(workspaceEntries[value])
}

const activeMenu = computed(() => {
  if (route.path.startsWith('/works/')) return '/works'
  if (route.path.startsWith('/thinking') || route.path.startsWith('/experiments')) return '/thinking'
  return route.path
})

const openQuickCreate = () => {
  if (!isAuthenticated.value) {
    router.push('/login')
    return
  }
  emit('open-quick-create')
}

const resetDemo = async () => {
  await ElMessageBox.confirm(
    '這會清除本次展示中的操作，無法復原，並恢復為內容庫的初始資料。',
    '重新開始此展示',
    { confirmButtonText: '重新開始', cancelButtonText: '取消', type: 'warning' }
  )
  await authStore.resetDemo()
  ElMessage.success('展示資料已恢復初始狀態')
  window.location.assign(workspaceEntry.value)
}
</script>

<template>
  <div class="sidebar-wrapper">
    <router-link :to="workspaceEntry" class="sidebar-brand" aria-label="返回工作區首頁">
      <img class="brand-logo" :src="'/favicon.svg'" alt="" />
      <h2 class="brand-title">EchoGallery</h2>
    </router-link>

    <el-radio-group :model-value="workspace" class="workspace-switcher" aria-label="工作區" @change="switchWorkspace">
      <el-radio-button value="collection">收藏回流</el-radio-button>
      <el-radio-button value="studio">探索創作</el-radio-button>
    </el-radio-group>

    <el-button v-if="route.meta.workspace === 'collection'" type="primary" size="large" :icon="Plus" class="create-card-btn" @click="openQuickCreate">
      新建卡片
    </el-button>

    <el-menu
      :default-active="activeMenu"
      mode="vertical"
      router
      class="sidebar-menu-el"
    >
      <el-menu-item
        v-for="item in menuItems"
        :key="item.path"
        :index="item.path"
      >
        <el-icon class="menu-icon" size="20">
          <component :is="item.icon"/>
        </el-icon>
        <template #title>
          <span class="menu-label">{{ item.name }}</span>
        </template>
      </el-menu-item>
    </el-menu>

<div class="brand-action-group">
      <div v-if="isAuthenticated">
        <el-dropdown trigger="click" placement="bottom-end" class="profile-dropdown-container">

          <div class="user-profile-card">
            <el-avatar :size="40" :src="userProfile.avatar" />
            <div class="user-meta">
              <span class="username">{{ username }}</span>
            </div>
          </div>

          <template #dropdown>
            <el-dropdown-menu>
              <el-dropdown-item v-if="isDemoSession" :icon="Refresh" @click="resetDemo">
                重新開始此展示
              </el-dropdown-item>
              <el-dropdown-item v-if="isDemoSession" disabled>
                會清除本次展示中的操作
              </el-dropdown-item>
              <!-- <el-dropdown-item :icon="User">個人資料</el-dropdown-item>
              <el-dropdown-item :icon="Setting">偏好設定</el-dropdown-item>
              <el-dropdown-item divided :icon="RemoveFilled" @click="router.push('/logout')">
                登出
              </el-dropdown-item> -->
              <el-dropdown-item :icon="RemoveFilled" @click="router.push('/logout')">
                登出
              </el-dropdown-item>
            </el-dropdown-menu>
          </template>
        </el-dropdown>
      </div>

      <div v-else class="login-prompt-box">
        <el-button type="primary" plain class="w-full" @click="router.push('/login')">
          登入系統
        </el-button>
      </div>

    </div>

    <div class="sidebar-footer">
      <ThemeSwitcher />
      <p class="version-text">v1.0.0</p>
    </div>
  </div>
</template>

<style scoped>
.workspace-switcher { display: flex; margin-bottom: var(--space-md); }
.workspace-switcher :deep(.el-radio-button) { flex: 1; }
.workspace-switcher :deep(.el-radio-button__inner) { width: 100%; padding-inline: 8px; }
.sidebar-wrapper {
  display: flex;
  flex-direction: column;
  height: 100dvh;
  padding: 24px 16px;
  box-sizing: border-box;
  position: sticky;
  top: 0;
  overflow-y: auto;
  scrollbar-width: thin;
  scrollbar-color: transparent transparent;
}

.sidebar-wrapper:hover {
  scrollbar-color: var(--el-border-color-darker) transparent;
}

.sidebar-wrapper::-webkit-scrollbar {
  width: 6px;
}

.sidebar-wrapper::-webkit-scrollbar-track {
  background: transparent;
}

.sidebar-wrapper::-webkit-scrollbar-thumb {
  border-radius: 999px;
  background: transparent;
}

.sidebar-wrapper:hover::-webkit-scrollbar-thumb {
  background: var(--el-border-color-darker);
}

.sidebar-brand {
  display: flex;
  align-items: center;
  gap: 12px;
  padding-left: 12px;
  margin-bottom: 20px;
  color: inherit;
  text-decoration: none;
}

.brand-logo {
  width: 20px;
  height: 20px;
  flex: 0 0 20px;
}

.brand-title {
  font-size: var(--type-section-title);
  margin: 0;
  font-weight: 600;
}

/* 📥 新增：左側動作區塊容器與間距調配 */
.brand-action-group {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding: 0 4px;
  margin-bottom: 24px; /* 與下方 Menu 保持呼吸空間 */
  margin-top: 12px;
}

/* 強制外部 Dropdown 元件撐滿容器寬度 */
.profile-dropdown-container {
  width: 100%;
}

/* 用戶資料名片樣式 */
.user-profile-card {
  display: flex;
  align-items: center;
  padding: 10px 12px;
  background: var(--el-fill-color-blank);
  border: 1px solid var(--el-border-color-light);
  border-radius: 12px;
  gap: 10px;
  width: 100%;           /* 確保卡片在 Dropdown 內部完全展開 */
  box-sizing: border-box;
  cursor: pointer;       /* 讓滑鼠移上去時顯示手指符號，提示整張都可以點 */
  transition: background-color 0.2s ease;
}
/* 滑鼠懸停名片時加入淡淡的背景，讓互動感更精緻 */
.user-profile-card:hover {
  background-color: var(--el-fill-color-light);
}
.user-meta {
  display: flex;
  flex-direction: column;
  flex: 1;
  min-width: 0;
}
.username {
  font-size: var(--type-ui);
  font-weight: 600;
  color: var(--el-text-color-primary);
  display: block;
  text-align: left;
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}
.user-title {
  font-size: var(--type-meta);
  color: var(--el-text-color-placeholder);
  margin-top: 1px;
}
.login-prompt-box {
  padding: 4px 0;
}
.w-full {
  width: 100%;
}

/* 新建卡片按鈕樣式 */
.create-card-btn {
  width: 100%;
  height: 44px;
  font-size: var(--type-ui);
  font-weight: 600;
  letter-spacing: 1px;
  box-shadow: var(--el-box-shadow-light);
  margin-bottom: 12px;
}

.menu-label {
  margin-left: 10px;
  font-size: var(--type-body);
}

.sidebar-menu-el {
  border-right: none !important;
}

.sidebar-footer {
  display: flex;
  flex-direction: column;
  gap: 12px;
  padding-top: 16px;
  /* margin-top: 16px; */
  border-top: 1px solid var(--el-border-color-light);
  text-align: center;
}
.version-text {
  font-size: var(--type-meta);
  color: var(--el-text-color-secondary);
}
</style>
