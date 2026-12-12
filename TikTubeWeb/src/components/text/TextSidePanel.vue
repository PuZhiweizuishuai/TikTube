<!--
  文章详情页右侧栏
  ---------------------------------------------------------------------------
  参考社区问题详情页的右栏结构（发起人 / 目录 / 相关问题），落到 TikTube 的
  YouTube 式两栏栅格里：作者 → 目录 → TA 的其它文章。

  作者在正文操作区已经出现过一次（YouTube 的关注按钮位置），这里保留关注按钮
  是为了长文滚到下半段时还能一键关注，状态与操作区共用同一份 isFollowed。
-->
<template>
  <aside class="text-side">
    <!-- 作者 -->
    <v-card class="text-side__card app-glass-card" variant="flat" rounded="lg">
      <v-card-text class="pa-4">
        <h3 class="text-side__title">
          <v-icon icon="mdi-account-outline" size="18" class="me-2" />作者
        </h3>

        <div class="text-side__author">
          <router-link :to="`/user/${text.userId}`" class="text-side__author-main text-decoration-none">
            <v-avatar size="44" color="surface-variant">
              <v-img v-if="text.avatarUrl" :src="text.avatarUrl" :alt="text.username" cover />
              <v-icon v-else size="24">mdi-account-circle-outline</v-icon>
            </v-avatar>
            <div class="text-side__author-name">
              <div class="text-body-2 font-weight-medium text-high-emphasis">
                {{ text.username }}
              </div>
              <div class="text-caption text-medium-emphasis">
                {{ formatCount(text.fansCount) }} 粉丝
              </div>
            </div>
          </router-link>

          <v-btn
            v-if="!isSelf"
            size="small"
            rounded="pill"
            :variant="isFollowed ? 'tonal' : 'flat'"
            :color="isFollowed ? undefined : 'primary'"
            @click="$emit('toggle-follow')"
          >
            {{ isFollowed ? '已关注' : '关注' }}
          </v-btn>
        </div>

        <div class="text-side__stats">
          <div class="text-side__stat">
            <span class="text-side__stat-value">{{ formatCount(text.viewCount) }}</span>
            <span class="text-side__stat-label">阅读</span>
          </div>
          <div class="text-side__stat">
            <span class="text-side__stat-value">{{ formatCount(text.likeCount) }}</span>
            <span class="text-side__stat-label">点赞</span>
          </div>
          <div class="text-side__stat">
            <span class="text-side__stat-value">{{ formatCount(text.favoriteCount) }}</span>
            <span class="text-side__stat-label">收藏</span>
          </div>
        </div>
      </v-card-text>
    </v-card>

    <!-- 目录 -->
    <v-card v-if="headings.length" class="text-side__card app-glass-card" variant="flat" rounded="lg">
      <v-card-text class="pa-4">
        <h3 class="text-side__title">
          <v-icon icon="mdi-format-list-bulleted" size="18" class="me-2" />目录
        </h3>
        <ArticleToc :headings="headings" />
      </v-card-text>
    </v-card>

    <v-card v-if="related.length" class="text-side__card app-glass-card" variant="flat" rounded="lg">
      <v-card-text class="pa-4">
        <h3 class="text-side__title"><v-icon icon="mdi-file-document-multiple-outline" size="18" class="me-2" />TA 的其它文章</h3>
        <div class="text-side__list">
          <router-link
            v-for="item in related"
            :key="item.id"
            :to="`/text/${item.id}`"
            class="text-side__rel text-decoration-none"
          >
            <div class="text-side__rel-title text-body-2">{{ item.title }}</div>
            <div class="text-caption text-medium-emphasis mt-1">
              {{ formatCount(item.viewCount) }} 阅读 · {{ TimeUtil.timeToNowStrning(item.createTime) }}
            </div>
          </router-link>
        </div>
      </v-card-text>
    </v-card>
  </aside>
</template>

<script setup>
import ArticleToc from '@/components/text/ArticleToc.vue'
import TimeUtil from '@/utils/time-util'
import { formatCount } from '@/utils/format'

defineProps({
  /** 稿件详情数据（作者信息、计数都在这里） */
  text: { type: Object, default: () => ({}) },
  /** 正文标题列表，交给目录组件 */
  headings: { type: Array, default: () => [] },
  /** 同一作者的其它文章 */
  related: { type: Array, default: () => [] },
  isFollowed: { type: Boolean, default: false },
  /** 是不是自己的文章（自己的稿件不显示关注按钮） */
  isSelf: { type: Boolean, default: false },
})

defineEmits(['toggle-follow'])
</script>

<style scoped>
.text-side {
  position: sticky;
  top: calc(var(--app-header-height) + 12px);
  display: flex;
  flex-direction: column;
  gap: 12px;
  max-height: calc(100dvh - var(--app-header-height) - 24px);
  overflow-y: auto;
  /* 侧栏自身滚动时不带出外层滚动条的突兀感 */
  scrollbar-width: thin;
}

.text-side__title {
  display: flex;
  align-items: center;
  margin: 0 0 12px;
  font-size: 0.875rem;
  font-weight: 600;
  line-height: 1.4;
  color: rgb(var(--v-theme-on-surface));
}

.text-side__author {
  display: flex;
  align-items: center;
  gap: 10px;
}

.text-side__author-main {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  flex: 1;
  color: rgb(var(--v-theme-on-surface));
}

.text-side__author-name {
  min-width: 0;
  line-height: 1.3;
}

.text-side__stats {
  display: flex;
  gap: 8px;
  margin-top: 14px;
  padding-top: 12px;
  border-top: 1px solid rgba(var(--v-theme-on-surface), 0.08);
}

.text-side__stat {
  display: flex;
  flex: 1;
  flex-direction: column;
  align-items: center;
  gap: 2px;
  min-width: 0;
}

.text-side__stat-value {
  font-size: 0.9375rem;
  font-weight: 600;
  color: rgb(var(--v-theme-on-surface));
  font-variant-numeric: tabular-nums;
}

.text-side__stat-label {
  font-size: 0.75rem;
  color: rgba(var(--v-theme-on-surface), var(--v-medium-emphasis-opacity));
}

.text-side__list {
  display: flex;
  flex-direction: column;
  gap: 2px;
  background-color: transparent;
  padding: 0;
}

.text-side__rel {
  display: block;
  padding: 8px;
  border-radius: 8px;
  transition: background-color var(--app-transition-fast) var(--app-easing);
}

.text-side__rel:hover {
  background-color: rgba(var(--v-theme-on-surface), 0.05);
}

.text-side__rel:hover .text-side__rel-title {
  color: rgb(var(--v-theme-primary));
}

.text-side__rel-title {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
  line-height: 1.4;
  word-break: break-word;
  color: rgb(var(--v-theme-on-surface));
  transition: color var(--app-transition-fast) var(--app-easing);
}
</style>
