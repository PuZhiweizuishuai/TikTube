<script setup>
import { computed } from 'vue'

/**
 * @用户 的候选浮层。只负责展示与定位，键盘与插入由编辑器调用点处理。
 * 用 Teleport + fixed 跟随光标：评论区卡片常有 overflow，absolute 会被裁掉。
 */
const props = defineProps({
  open: { type: Boolean, default: false },
  items: { type: Array, default: () => [] },
  active: { type: Number, default: 0 },
  position: { type: Object, default: () => ({ left: 0, top: 0, bottom: 0 }) },
  loading: { type: Boolean, default: false },
})
const emit = defineEmits(['select', 'update:active'])

const PANEL_WIDTH = 280
const PANEL_MAX_HEIGHT = 264

const panelStyle = computed(() => {
  const viewportWidth = typeof window === 'undefined' ? 1024 : window.innerWidth
  const viewportHeight = typeof window === 'undefined' ? 768 : window.innerHeight
  const { left = 0, top = 0, bottom = 0 } = props.position || {}
  const x = Math.max(8, Math.min(left, viewportWidth - PANEL_WIDTH - 12))
  const showBelow = viewportHeight - bottom >= PANEL_MAX_HEIGHT + 16 || bottom <= 0
  return {
    width: `${PANEL_WIDTH}px`,
    ...(showBelow
      ? { left: `${x}px`, top: `${Math.max(8, bottom + 6)}px` }
      : { left: `${x}px`, bottom: `${viewportHeight - top + 6}px` }),
  }
})
</script>

<template>
  <Teleport to="body">
    <v-card
      v-if="open"
      class="mention-panel"
      :style="panelStyle"
      elevation="8"
      rounded="lg"
      @mousedown.prevent
    >
      <div class="mention-panel__head text-caption px-3 py-2">
        提及用户
        <span v-if="loading" class="text-medium-emphasis ms-2">搜索中…</span>
      </div>
      <v-divider />
      <v-list density="compact" class="mention-panel__list py-1" max-height="220">
        <v-list-item
          v-for="(user, index) in items"
          :key="user.id"
          :active="index === active"
          :value="`mention-${user.id}`"
          @mouseenter="emit('update:active', index)"
          @click="emit('select', index)"
        >
          <template #prepend>
            <v-avatar size="28" color="surface-variant">
              <v-img v-if="user.avatarUrl" :src="user.avatarUrl" cover />
              <v-icon v-else size="18">mdi-account-circle-outline</v-icon>
            </v-avatar>
          </template>
          <v-list-item-title class="text-body-2">{{ user.username }}</v-list-item-title>
          <v-list-item-subtitle v-if="user.introduction" class="text-truncate">
            {{ user.introduction }}
          </v-list-item-subtitle>
        </v-list-item>
      </v-list>
      <div v-if="!items.length && !loading" class="text-caption text-medium-emphasis px-3 py-2">
        没有找到用户，试试输入用户名开头几个字
      </div>
    </v-card>
  </Teleport>
</template>

<style scoped>
.mention-panel {
  position: fixed;
  z-index: 3000;
  background-color: rgb(var(--v-theme-surface));
  color: rgb(var(--v-theme-on-surface));
  overflow: hidden;
}
.mention-panel__head {
  color: rgba(var(--v-theme-on-surface), var(--v-medium-emphasis-opacity));
}
.mention-panel__list {
  overflow-y: auto;
  background-color: transparent;
}
</style>
