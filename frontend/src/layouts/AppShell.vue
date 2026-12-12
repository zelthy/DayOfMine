<script setup lang="ts">
import { computed, ref } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import { DataBoard, Notebook, Reading, Briefcase, Calendar, FirstAidKit, Menu as MenuIcon, Close } from '@element-plus/icons-vue'

const route = useRoute()
const router = useRouter()
const mobileOpen = ref(false)

const navGroups = [
  { label: '概览', items: [{ path: '/dashboard', label: '仪表盘', icon: DataBoard }] },
  { label: '学习', items: [{ path: '/study/directions', label: '学习管理', icon: Reading }] },
  { label: '生活管理', items: [{ path: '/life/supplements', label: '补剂计划', icon: FirstAidKit }, { path: '/life/notes', label: '我的笔记', icon: Notebook }] },
  { label: '求职', items: [{ path: '/jobs/list', label: '岗位投递', icon: Briefcase }, { path: '/jobs/interviews', label: '面试记录', icon: Calendar }] },
]
const pageTitle = computed(() => {
  if (route.path === '/life/notes') return '我的笔记'
  if (route.path === '/jobs/interviews') return '面试记录'
  const map: Record<string, string> = { dashboard: '仪表盘', study: '学习管理', jobs: '岗位投递', interviews: '面试记录', life: '补剂计划' }
  return map[route.path.split('/')[1] || 'dashboard'] || 'DayOfMine'
})

function isActive(path: string) {
  return route.path === path || (path === '/study/directions' && route.path.startsWith('/study/'))
}
function go(path: string) {
  mobileOpen.value = false
  router.push(path)
}
</script>

<template>
  <div class="shell">
    <aside class="sidebar" :class="{ open: mobileOpen }">
      <div class="brand">
        <img class="brand-mark" src="/assets/DayOfMine-icon.svg" alt="DayOfMine 项目图标" />
        <div><strong>DayOfMine</strong><small>我的日常与成长</small></div>
        <el-button class="sidebar-close" text @click="mobileOpen = false"><el-icon><Close /></el-icon></el-button>
      </div>
      <nav class="nav-groups" aria-label="主导航">
        <div v-for="group in navGroups" :key="group.label" class="nav-group">
          <p class="nav-label">{{ group.label }}</p>
          <button v-for="item in group.items" :key="item.path" class="nav-item" :class="{ active: isActive(item.path) }" type="button" @click="go(item.path)">
            <el-icon><component :is="item.icon" /></el-icon><span>{{ item.label }}</span>
          </button>
        </div>
      </nav>
    </aside>
    <div v-if="mobileOpen" class="backdrop" @click="mobileOpen = false" />
    <main class="main">
      <header class="topbar mobile-only-topbar">
        <div class="topbar-left">
          <el-button class="mobile-menu" text aria-label="打开菜单" @click="mobileOpen = true"><el-icon><MenuIcon /></el-icon></el-button>
          <strong class="mobile-page-title">{{ pageTitle }}</strong>
        </div>
      </header>
      <div class="content"><router-view /></div>
    </main>
  </div>
</template>

<style scoped>
.mobile-only-topbar {
  display: none;
}
.mobile-page-title {
  font-size: 15px;
  font-weight: 600;
  color: var(--text-primary, #17191c);
}
@media (max-width: 900px) {
  .mobile-only-topbar {
    display: flex;
  }
}
</style>
