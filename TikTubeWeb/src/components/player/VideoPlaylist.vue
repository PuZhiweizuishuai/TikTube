<!-- 多 P 播放列表（分 P 面板） -->
<template>
  <v-card class="video-playlist">
    <v-card-title class="d-flex align-center py-2 px-3">
      <v-icon class="mr-2" size="small">mdi-format-list-numbered</v-icon>
      <span class="text-subtitle-1">播放列表</span>
      <v-spacer />
      <v-chip size="x-small" variant="tonal">共 {{ parts.length }} P</v-chip>
    </v-card-title>
    <v-divider />
    <v-list class="video-playlist__list py-1" density="compact">
      <v-list-item
        v-for="(part, index) in parts"
        :key="part.id"
        :active="index === current"
        :title="partTitle(part, index)"
        :subtitle="TimeUtil.timeCover(part.duration || 0)"
        rounded="lg"
        class="mx-1 my-1"
        @click="$emit('select', index)"
      >
        <template #prepend>
          <v-avatar
            :color="index === current ? 'primary' : undefined"
            :variant="index === current ? 'flat' : 'tonal'"
            size="28"
            rounded="lg"
          >
            <span class="text-caption font-weight-bold">P{{ index + 1 }}</span>
          </v-avatar>
        </template>
        <template #append>
          <v-icon v-if="index === current" color="primary" size="small">mdi-play-circle</v-icon>
        </template>
      </v-list-item>
    </v-list>
  </v-card>
</template>

<script>
import TimeUtil from '@/utils/time-util'

export default {
  name: 'VideoPlaylist',
  props: {
    /** 分 P 列表（type===0 的文件记录，按 sort 排序） */
    parts: {
      type: Array,
      default: () => [],
    },
    /** 当前播放的 P 序（0 基） */
    current: {
      type: Number,
      default: 0,
    },
  },
  emits: ['select'],
  data() {
    return { TimeUtil }
  },
  methods: {
    partTitle(part, index) {
      // 优先展示投稿人自定义的分 P 标题；没填就用原始文件名去后缀，再退回 P 序号
      const custom = (part.title || '').trim()
      if (custom) return custom
      const name = part.fileOriginalName || ''
      const dot = name.lastIndexOf('.')
      return dot > 0 ? name.substring(0, dot) : name || `分 P ${index + 1}`
    },
  },
}
</script>

<style scoped>
.video-playlist__list {
  max-height: 360px;
  overflow-y: auto;
}
</style>
