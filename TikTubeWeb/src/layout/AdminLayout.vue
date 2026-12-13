<template>
  <div>
    <AppHeader
      home-path="/admin"
      publish-path="/studio/upload"
      suffix="Admin"
      :show-github="false"
      @toggle-nav="toggleNav"
      @search="onSearch"
    />

    <AppSidebar :items="items" :open="drawerOpen" :rail="rail" show-user @update:open="drawerOpen = $event" />

    <v-main class="app-main">
      <AppRouterView />
    </v-main>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRouter } from 'vue-router'
import { useDisplay } from 'vuetify'
import AppHeader from '@/components/layout/AppHeader.vue'
import AppSidebar from '@/components/layout/AppSidebar.vue'
import AppRouterView from '@/components/layout/AppRouterView.vue'
import { useUserStore } from '@/stores/userStore'

const router = useRouter()
const { mdAndUp } = useDisplay()
const userStore = useUserStore()

const allItems = [
  { icon: 'mdi-view-dashboard', text: '概览', to: '/admin', permission: 'admin:access' },
  { icon: 'mdi-server', text: '运行状态', to: '/admin/runinfo', permission: 'admin:system:view' },
  { icon: 'mdi-ticket-account', text: '邀请码', to: '/admin/invitation', permission: 'admin:invitation:view' },
  { icon: 'mdi-video-check', text: '待审核', to: '/admin/examine', permission: 'admin:examine:manage' },
  { icon: 'mdi-flag', text: '举报 / 意见 / 申诉', to: '/admin/opinion', permission: 'admin:opinion:view' },
  { icon: 'mdi-filmstrip-box-multiple', text: '投稿列表', to: '/admin/article/list', permission: 'admin:article:view' },
  { icon: 'mdi-file-outline', text: '文件列表', to: '/admin/file/list', permission: 'admin:file:view' },
  { icon: 'mdi-account-multiple', text: '用户列表', to: '/admin/userlist', permission: 'admin:user:view' },
  { icon: 'mdi-shield-account', text: '角色权限', to: '/admin/role', permission: 'admin:role:view' },
  { icon: 'mdi-comment-text-outline', text: '评论管理', to: '/admin/comment', permission: 'admin:comment:view' },
  { icon: 'mdi-airplane', text: '弹幕管理', to: '/admin/danmuku', permission: 'admin:danmaku:view' },
  { icon: 'mdi-advertisements', text: '广告公告管理', to: '/admin/ads', permission: 'admin:ads:view' },
  { icon: 'mdi-playlist-edit', text: '分类管理', to: '/admin/category', permission: 'admin:category:manage' },
  { icon: 'mdi-database', text: '存储管理', to: '/admin/oss', permission: 'admin:oss:view' },
  { icon: 'mdi-robot', text: 'AI 模型管理', to: '/admin/ai', permission: 'admin:ai:view' },
  { icon: 'mdi-square-edit-outline', text: '网页设置', to: '/admin/websetting', permission: 'admin:setting:view' },
]

// 菜单按当前用户权限过滤，角色被调整后刷新页面即可同步
const items = computed(() =>
  allItems.filter((item) => !item.permission || userStore.hasPermission(item.permission))
)

const drawerOpen = ref(false)
const rail = ref(false)

watch(mdAndUp, (isDesktop) => {
  if (isDesktop) drawerOpen.value = false
})

function toggleNav() {
  if (mdAndUp.value) rail.value = !rail.value
  else drawerOpen.value = !drawerOpen.value
}

function onSearch(key) {
  router.push({ path: '/search', query: { key } })
}
</script>
