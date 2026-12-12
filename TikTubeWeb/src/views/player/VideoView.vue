<template>
  <div class="video-page" :class="{ 'video-page--theater': theater }">
    <v-snackbar v-model="snackbar.show" :color="snackbar.color" :timeout="2000" location="top">
      {{ snackbar.text }}
    </v-snackbar>

    <v-container class="video-page__container" fluid>
      <!--
        两栏栅格用 CSS Grid 而不是 v-row/v-col：影院模式下播放器要横跨两栏铺满屏幕宽度，
        栅格区域可以直接重排，播放器组件不会被销毁重建（切换模式不丢播放进度）
      -->
      <div class="video-page__grid" :class="{ 'video-page__grid--theater': theater }">
        <!-- 播放器 -->
        <div class="video-page__player">
          <div class="video-player">
            <PlayerVideo
              v-if="playVideoData != null && adsInfoStatus"
              :key="playVideoData.id"
              :article="parseInt(id)"
              :video="playVideoData"
              :picurl="videoData ? videoData.imgUrl : ''"
              :open-ads="openAds"
              :ads-info="adsInfo"
              @ended="playNextPart"
            />
          </div>
        </div>

        <!-- 主列：标题 → 操作区 → 简介 → 投票 → 评论 -->
        <div class="video-page__main">

          <!-- 小屏：分 P 列表紧跟播放器，否则会被推到评论区下方 -->
          <VideoPlaylist
            v-if="showPlaylist && videoData != null && !isLargeScreen"
            class="mt-3"
            :parts="videoParts"
            :current="currentPart"
            @select="selectPart"
          />

          <template v-if="videoData != null">
            <!-- 标题与元信息 -->
            <header class="video-head">
              <h1 class="video-head__title">{{ videoData.title }}</h1>
              <div class="video-head__meta">
                <span>{{ formatCount(videoData.viewCount) }} 次观看</span>
                <span class="video-head__dot">·</span>
                <span>{{ TimeUtil.renderTime(videoData.createTime) }}</span>
                <template v-if="hasCategory">
                  <span class="video-head__dot">·</span>
                  <router-link
                    v-if="videoData.childrenCategory.fatherId !== 0"
                    :to="`/v/${videoData.fatherCategory.id}`"
                    class="video-head__link"
                  >
                    {{ videoData.fatherCategory.name }}
                  </router-link>
                  <span v-if="videoData.childrenCategory.fatherId !== 0" class="video-head__dot">/</span>
                  <router-link :to="`/v/${videoData.childrenCategory.id}`" class="video-head__link">
                    {{ videoData.childrenCategory.name }}
                  </router-link>
                </template>
                <v-btn
                  class="ms-auto"
                  size="small"
                  variant="text"
                  :prepend-icon="theater ? 'mdi-arrow-collapse' : 'mdi-overscan'"
                  :aria-pressed="theater ? 'true' : 'false'"
                  @click="theater = !theater"
                >
                  {{ theater ? '退出影院' : '影院模式' }}
                </v-btn>
                <v-btn
                  size="small"
                  variant="text"
                  color="error"
                  prepend-icon="mdi-flag-outline"
                  @click="showReportDialog = true"
                >
                  举报
                </v-btn>
              </div>
            </header>

            <!-- 操作区：左侧互动按钮，右侧频道信息（参考 YouTube 单行布局） -->
            <div class="video-actions">
              <div class="video-actions__group">
                <!-- 点赞 / 点踩合并成一体，避免两个大按钮抢视觉 -->
                <v-sheet class="video-actions__like" rounded="pill" border>
                  <v-btn
                    variant="text"
                    size="small"
                    :color="isLiked ? 'primary' : undefined"
                    :prepend-icon="isLiked ? 'mdi-thumb-up' : 'mdi-thumb-up-outline'"
                    @click="likeVideo"
                  >
                    {{ formatCount(videoData.likeCount) }}
                  </v-btn>
                  <v-divider vertical inset />
                  <v-btn
                    variant="text"
                    size="small"
                    :color="isDisliked ? 'error' : undefined"
                    :prepend-icon="isDisliked ? 'mdi-thumb-down' : 'mdi-thumb-down-outline'"
                    @click="dislikeVideo"
                  >
                    {{ formatCount(videoData.dislikeCount) }}
                  </v-btn>
                </v-sheet>

                <v-btn
                  variant="tonal"
                  rounded="pill"
                  size="small"
                  prepend-icon="mdi-share-variant"
                  @click="shareDialog = true"
                >
                  分享
                </v-btn>

                <v-btn
                  variant="tonal"
                  rounded="pill"
                  size="small"
                  :color="isFavorited ? 'orange-lighten-2' : undefined"
                  :prepend-icon="isFavorited ? 'mdi-bookmark-check' : 'mdi-bookmark-outline'"
                  @click="favoritesClick"
                >
                  {{ isFavorited ? '已收藏' : '收藏' }}
                  {{ formatCount(videoData.favoriteCount) }}
                </v-btn>
              </div>

              <div class="video-actions__channel">
                <router-link
                  :to="`/user/${videoData.userId}`"
                  class="video-actions__author text-decoration-none"
                >
                  <v-avatar size="40" color="surface-variant">
                    <v-img
                      v-if="videoData.avatarUrl"
                      :src="videoData.avatarUrl"
                      :alt="videoData.username"
                      cover
                    />
                    <v-icon v-else size="22">mdi-account-circle-outline</v-icon>
                  </v-avatar>
                  <div class="video-actions__author-name">
                    <div class="text-body-2 font-weight-medium">{{ videoData.username }}</div>
                    <div class="text-caption text-medium-emphasis">
                      {{ formatCount(videoData.fansCount) }} 粉丝
                    </div>
                  </div>
                </router-link>

                <v-btn
                  v-if="Number(videoData.userId) !== Number(userInfo.userData?.id)"
                  rounded="pill"
                  size="small"
                  :variant="isFollowed ? 'tonal' : 'flat'"
                  :color="isFollowed ? undefined : 'primary'"
                  @click="toggleFollow"
                >
                  {{ isFollowed ? '已关注' : '关注' }}
                </v-btn>
              </div>
            </div>

            <!-- 简介与标签 -->
            <v-card class="video-desc" variant="tonal" rounded="lg">
              <v-card-text class="text-body-2 pb-2">
                <p
                  v-if="videoData.describes"
                  class="video-desc__text"
                  :class="{ 'video-desc__text--clamp': !descExpanded && canExpandDesc }"
                >
                  {{ videoData.describes }}
                </p>
                <p v-else class="text-medium-emphasis ma-0">作者还没有填写简介</p>
                <v-btn
                  v-if="canExpandDesc"
                  size="x-small"
                  variant="text"
                  class="mt-1 px-0"
                  @click="descExpanded = !descExpanded"
                >
                  {{ descExpanded ? '收起' : '展开' }}
                </v-btn>
              </v-card-text>

              <template v-if="videoData.tag && videoData.tag.length">
                <v-divider />
                <v-card-text class="pt-2 pb-2">
                  <v-chip-group>
                    <v-chip
                      v-for="item in videoData.tag"
                      :key="item"
                      size="small"
                      variant="flat"
                      color="primary"
                      density="comfortable"
                      class="me-1"
                    >
                      {{ item }}
                    </v-chip>
                  </v-chip-group>
                </v-card-text>
              </template>
            </v-card>

            <!-- 稿件投票：作者/管理员可发起，观众一人一票 -->
            <ArticlePoll class="mt-4" :article-id="id" :author-id="videoData.userId" />

            <Comment
              class="mt-4"
              :article="id"
              :author-id="videoData.userId"
              :typenum="1"
              :count="videoData.commentCount"
            />
          </template>
        </div>

        <!-- 侧边栏：多 P 播放列表 + 推荐视频（小屏时自然落到评论区下方） -->
        <aside class="video-page__side video-side">
            <VideoPlaylist
              v-if="showPlaylist && videoData != null && isLargeScreen"
              class="mb-4"
              :parts="videoParts"
              :current="currentPart"
              @select="selectPart"
            />

            <div v-if="videoData != null" class="video-side__related">
              <h2 class="video-side__title">推荐视频</h2>

              <p
                v-if="videoData.similar && videoData.similar.length === 0"
                class="text-body-2 text-medium-emphasis"
              >
                暂无推荐视频
              </p>
              <p v-else-if="allItemsHaveSort" class="text-body-2 text-medium-emphasis">
                暂未发现可以推荐的视频，为你推荐热门内容
              </p>

              <div v-for="item in videoData.similar" :key="item.id" class="video-side__item">
                <VideoCared :video="item" compact />
                <v-chip
                  v-if="item.sort !== null && item.sort !== undefined"
                  color="red"
                  size="x-small"
                  variant="flat"
                  class="video-side__hot"
                >
                  <v-icon size="x-small" start>mdi-fire</v-icon>
                  热门
                </v-chip>
              </div>
            </div>
          </aside>
      </div>

      <v-dialog v-model="showReportDialog" width="50vh">
        <OpinionCard
          :targetId="id"
          :typeNum="0"
          :target-title="videoData ? videoData.title : ''"
          :isReport="true"
          @close="showReportDialog = false"
          @success="handleReportSuccess"
        />
      </v-dialog>

      <!-- 分享卡片弹窗 -->
      <v-dialog max-width="600" v-model="shareDialog">
        <ShareCard :article="{ id: id, title: videoData ? videoData.title : '' }" />
      </v-dialog>

      <!-- 收藏夹选择弹窗 -->
      <FavoriteDialog
        v-model="favoriteDialog"
        :article-id="id"
        @favorited="onFavorited"
        @error="(msg) => showMessage(msg, 'error')"
      />
    </v-container>
  </div>
</template>

<script>
import TimeUtil from '@/utils/time-util'
import PlayerVideo from '@/components/player/PlayerVideo.vue'
import VideoPlaylist from '@/components/player/VideoPlaylist.vue'
import Comment from '@/views/comment/VideoComment.vue'
import { useUserStore } from '@/stores/userStore'
import ShareCard from '@/components/card/ShareCard.vue'
import VideoCared from '@/components/card/VideoCard.vue'
import Power from '@/utils/check-power'
import OpinionCard from '@/components/card/OpinionCard.vue'
import FavoriteDialog from '@/components/common/FavoriteDialog.vue'
import ArticlePoll from '@/components/card/ArticlePoll.vue'
import { formatCount } from '@/utils/format'
export default {
  name: 'VideoView',
  components: {
    PlayerVideo,
    VideoPlaylist,
    Comment,
    ShareCard,
    VideoCared,
    OpinionCard,
    FavoriteDialog,
    ArticlePoll,
  },
  data() {
    return {
      score: 0,
      TimeUtil,
      id: 0,
      videoData: null,
      playVideoData: null,
      /** 当前播放的分 P 序号（0 基） */
      currentPart: 0,
      isLiked: false,
      isDisliked: false,
      isFavorited: false,
      isFollowed: false,
      userInfo: useUserStore(),
      adsInfo: null,
      snackbar: {
        show: false,
        text: '',
        color: 'success',
      },
      adsInfoStatus: false,
      shareDialog: false,
      favoriteDialog: false,
      openAds: false,
      showReportDialog: false,
      /** 简介是否展开（超过两行才出现展开按钮） */
      descExpanded: false,
      /** 影院模式：播放器横跨整页铺满宽度，标题/评论仍在左栏，推荐回到右栏 */
      theater: false,
    }
  },
  computed: {
    allItemsHaveSort() {
      if (!this.videoData || !this.videoData.similar || this.videoData.similar.length === 0) {
        return false
      }
      return this.videoData.similar.every((item) => item.sort !== null && item.sort !== undefined)
    },
    /** 分 P 列表：type===0 的视频文件，后端已按 (sort, id) 排序 */
    videoParts() {
      if (!this.videoData || !this.videoData.video) return []
      return this.videoData.video.filter((item) => item.type === 0)
    },
    /** 有多 P 时显示播放列表 */
    showPlaylist() {
      return this.videoParts.length > 1
    },
    /** 宽屏时播放列表放右侧栏，小屏时贴到播放器下方 */
    isLargeScreen() {
      return this.$vuetify.display.lgAndUp
    },
    /** 后端可能只带子分区，缺父分区时整段不渲染 */
    hasCategory() {
      const children = this.videoData && this.videoData.childrenCategory
      if (!children) return false
      return children.fatherId === 0 ? true : !!this.videoData.fatherCategory
    },
    /** 简介超过两行才需要「展开/收起」，短简介不显示按钮 */
    canExpandDesc() {
      const text = (this.videoData && this.videoData.describes) || ''
      return text.length > 80
    },
  },
  watch: {
    // 同一路由不同稿件时组件会被复用（推荐视频跳转），需要重新拉数据
    '$route.params.id'(value) {
      const nextId = parseInt(value)
      if (!nextId || nextId === this.id) return
      this.id = nextId
      this.videoData = null
      this.playVideoData = null
      this.currentPart = 0
      this.getAllVideoInfo()
    },
    // 浏览器前进/后退或外部链接改 ?p= 时，同步当前分 P
    '$route.query.p'(value) {
      if (!this.videoData) return
      const parts = this.videoParts
      const requested = parseInt(value, 10)
      const index =
        Number.isInteger(requested) && requested >= 1 && requested <= parts.length
          ? requested - 1
          : 0
      if (index === this.currentPart) return
      this.currentPart = index
      this.playVideoData = parts[index] || null
      window.scrollTo({ top: 0, behavior: 'smooth' })
    },
  },
  created() {
    window.scrollTo({
      top: 0,
      behavior: 'smooth',
    })
    this.id = parseInt(this.$route.params.id)
    this.getAllVideoInfo()
  },
  methods: {
    formatCount,
    handleReportSuccess() {
      // 处理举报成功的逻辑
    },
    /** 切换分 P：换 playVideoData 并把 ?p= 写进 URL（1 基），刷新后停在同一 P */
    selectPart(index) {
      if (index === this.currentPart || index < 0 || index >= this.videoParts.length) return
      this.currentPart = index
      this.playVideoData = this.videoParts[index]
      // ?seek= 是历史记录带进来的续播位置，只对当时那个分 P 有意义，
      // 手动换 P（含播完自动连播）时必须丢掉，否则会把上一 P 的进度带到新 P
      const query = { ...this.$route.query, p: String(index + 1) }
      delete query.seek
      this.$router.replace({ query })
      window.scrollTo({ top: 0, behavior: 'smooth' })
    },
    /** 当前 P 播完自动播下一 P（没有下一 P 就停在当前） */
    playNextPart() {
      if (this.currentPart + 1 < this.videoParts.length) {
        this.selectPart(this.currentPart + 1)
      }
    },
    videoInfo() {
      this.httpGet(`/article/video/${this.id}`, (json) => {
        if (json.status === 200 && json.data.isShow) {
          this.videoData = json.data
          const parts = (this.videoData.video || []).filter((item) => item.type === 0)
          // URL ?p= 定位分 P（1 基）；超出范围回退第一 P
          const requested = parseInt(this.$route.query.p, 10)
          const index =
            Number.isInteger(requested) && requested >= 1 && requested <= parts.length
              ? requested - 1
              : 0
          this.currentPart = index
          this.playVideoData = parts[index] || null
          document.title = json.data.title
          // 假设数据中包含点赞和点踩数量，如果没有则使用默认值
          this.likeCount = json.data.likeCount || 0
          this.dislikeCount = json.data.dislikeCount || 0
          this.checkLike()
          this.checkDislike()
          this.checkFavorites()
          this.checkFollow()
        } else {
          // TODO 显示 404
          this.$router.push('/')
        }
      })
    },
    getAdsInfo() {
      this.httpGet('/web/notice?type=2', (json) => {
        if (json.data != null && json.data.length > 0) {
          this.adsInfo = json.data[this.getRandomInt(0, json.data.length - 1)]
          this.openAds = true
        } else {
          this.openAds = false
        }
        this.adsInfoStatus = true
      })
    },
    getAllVideoInfo() {
      // 未登录
      if (this.userInfo.userData == null) {
        this.getAdsInfo()
        this.videoInfo()
      } else {
        if (Power.checkPower(this.userInfo.userData) === 'user') {
          this.getAdsInfo()
          this.videoInfo()
        } else {
          this.openAds = false
          this.adsInfoStatus = true
          this.videoInfo()
        }
      }
    },
    getRandomInt(min, max) {
      if (min == max) {
        return min
      }
      min = Math.ceil(min)
      max = Math.floor(max)
      return Math.floor(Math.random() * (max - min + 1)) + min
    },
    // 点赞功能
    likeVideo() {
      // 如果用户未登录
      if (this.userInfo.userData == null) {
        this.showMessage('请先登录后再点赞', 'warning')
        return
      }
      this.httpPost(`/like/toggle?likeObjId=${this.id}&type=0`, {}, (json) => {
        if (json.status === 200) {
          // 更新点赞状态
          if (json.data.like) {
            this.isLiked = !this.isLiked
            // 更新点赞数量
            this.videoData.likeCount += this.isLiked ? 1 : -1
            // 显示消息提示
            if (this.isLiked) {
              this.showMessage('点赞成功', 'success')
            } else {
              this.showMessage('取消点赞成功', 'info')
            }
          }
        } else {
          this.showMessage(json.data.info || '操作失败', 'error')
        }
      })
    },
    favoritesClick() {
      if (this.userInfo.userData == null) {
        this.showMessage('请先登录后再收藏', 'warning')
        return
      }
      if (this.isFavorited) {
        // 已收藏：直接取消收藏
        this.httpPost('/favorites/toggle', { articeId: this.id }, (json) => {
          if (json.status === 200 && json.data.id == null) {
            this.showMessage('取消收藏成功！', 'info')
            this.isFavorited = false
            this.videoData.favoriteCount -= 1
          } else {
            this.showMessage(json.message || '操作失败', 'error')
          }
        })
        return
      }
      // 未收藏：弹出收藏夹选择框
      this.favoriteDialog = true
    },
    onFavorited() {
      this.showMessage('收藏成功！', 'success')
      this.isFavorited = true
      this.videoData.favoriteCount += 1
    },
    checkFavorites() {
      if (this.userInfo.userData == null) {
        this.isFavorited = false
        return
      }
      this.httpGet(`/favorites/check?articleId=${this.id}`, (json) => {
        if (json.status === 200) {
          this.isFavorited = json.data
        }
      })
    },
    // 关注功能
    toggleFollow() {
      if (this.userInfo.userData == null) {
        this.showMessage('请先登录后再关注', 'warning')
        return
      }

      if (this.isFollowed) {
        this.unfollowUser()
      } else {
        this.followUser()
      }
    },

    followUser() {
      if (this.userInfo.userData == null) {
        this.showMessage('请先登录后再关注', 'warning')
        return
      }

      const data = {
        followUser: this.videoData.userId,
        createUser: this.userInfo.userData.id,
      }

      this.httpPost('/follow/add', data, (json) => {
        if (json.data) {
          this.isFollowed = true
          if (this.videoData.fansCount !== undefined) {
            this.videoData.fansCount += 1
          }
          this.showMessage('关注成功', 'success')
        } else {
          this.showMessage('关注失败，请稍后重试', 'error')
        }
      })
    },

    unfollowUser() {
      if (this.userInfo.userData == null) {
        this.showMessage('请先登录', 'warning')
        return
      }

      const data = {
        followUser: this.videoData.userId,
        createUser: this.userInfo.userData.id,
      }

      this.httpPost('/follow/delete', data, (json) => {
        if (json.data) {
          this.isFollowed = false
          if (this.videoData.fansCount !== undefined && this.videoData.fansCount > 0) {
            this.videoData.fansCount -= 1
          }
          this.showMessage('已取消关注', 'info')
        } else {
          this.showMessage('取消关注失败，请稍后重试', 'error')
        }
      })
    },

    checkFollow() {
      if (this.userInfo.userData == null || this.videoData.userId === this.userInfo.userData.id) {
        this.isFollowed = false
        return
      }

      this.httpGet(`/follow/check?followId=${this.videoData.userId}`, (json) => {
        this.isFollowed = json.data
      })
    },

    checkLike() {
      if (this.userInfo.userData == null) {
        this.isLiked = false
        return
      }
      this.httpGet(`/like/status?likeObjId=${this.id}&type=0`, (json) => {
        if (json.status === 200) {
          this.isLiked = json.data
        }
      })
    },
    checkDislike() {
      if (this.userInfo.userData == null) {
        this.isDisliked = false
        return
      }
      this.httpGet(`/dislike/status?dislikeObjId=${this.id}&type=0`, (json) => {
        if (json.status === 200) {
          this.isDisliked = json.data
        }
      })
    },
    // 点踩功能
    dislikeVideo() {
      if (this.userInfo.userData == null) {
        this.showMessage('请先登录后再点踩', 'warning')
        return
      }
      this.httpPost(`/dislike/toggle?dislikeObjId=${this.id}&type=0`, {}, (json) => {
        if (json.status === 200) {
          // 更新点赞状态
          if (json.data.dislike) {
            this.isDisliked = !this.isDisliked
            // 更新点赞数量
            this.videoData.dislikeCount += this.isDisliked ? 1 : -1
            // 显示消息提示
            this.showMessage(json.data.info, 'success')
          }
        } else {
          this.showMessage(json.data.info || '操作失败', 'error')
        }
      })
    },
    // 显示消息提示
    showMessage(text, color = 'success') {
      this.snackbar.text = text
      this.snackbar.color = color
      this.snackbar.show = true
    },
  },
}
</script>

<style scoped>
/* 播放页容器：限制最大宽度，避免超宽屏下播放器被拉成一片；影院模式解除限制 */
.video-page__container {
  max-width: 1750px;
  padding: 16px 24px 32px;
}

.video-page--theater .video-page__container {
  max-width: none;
  padding-inline: 8px;
}

/* ---------- 页面栅格 ---------- */
.video-page__grid {
  display: grid;
  grid-template-columns: minmax(0, 2fr) minmax(0, 1fr);
  grid-template-areas:
    'player side'
    'main   side';
  gap: 12px 24px;
  align-items: start;
}

/* 影院模式：播放器横跨两栏铺满整页，标题/评论留在下方左栏，推荐回到右栏 */
.video-page__grid--theater {
  grid-template-areas:
    'player player'
    'main   side';
}

.video-page__player {
  grid-area: player;
  min-width: 0;
}

.video-page__main {
  grid-area: main;
  min-width: 0;
}

.video-page__side {
  grid-area: side;
  min-width: 0;
}

/* 断点与 Vuetify 的 lg（1280px，isLargeScreen 用的就是它）保持一致 */
@media (max-width: 1279px) {
  .video-page__grid,
  .video-page__grid--theater {
    grid-template-columns: minmax(0, 1fr);
    grid-template-areas:
      'player'
      'main'
      'side';
  }
}

/* ---------- 播放器 ---------- */
.video-player {
  border-radius: var(--app-radius-md);
  overflow: hidden;
  background-color: #000;
}

/* 影院模式允许播放器比常规模式更高，尽量吃满一屏 */
.video-page--theater .video-player :deep(#artRef) {
  max-height: calc(100vh - var(--app-header-height) - 32px);
}

/* ---------- 标题与元信息 ---------- */
.video-head {
  margin-top: 12px;
}

.video-head__title {
  margin: 0;
  font-size: 1.25rem;
  font-weight: 600;
  line-height: 1.4;
  color: rgb(var(--v-theme-on-surface));
  word-break: break-word;
}

.video-head__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  margin-top: 6px;
  font-size: 0.8125rem;
  color: rgba(var(--v-theme-on-surface), var(--v-medium-emphasis-opacity));
}

.video-head__dot {
  margin: 0 6px;
}

.video-head__link {
  color: inherit;
  text-decoration: none;
}

.video-head__link:hover {
  color: rgb(var(--v-theme-primary));
}

/* ---------- 操作区 ---------- */
.video-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-top: 12px;
}

.video-actions__group {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.video-actions__like {
  display: inline-flex;
  align-items: center;
  background-color: rgba(var(--v-theme-on-surface), 0.04);
}

.video-actions__channel {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-inline-start: auto;
  min-width: 0;
}

.video-actions__author {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  color: rgb(var(--v-theme-on-surface));
}

.video-actions__author-name {
  min-width: 0;
  line-height: 1.25;
}

/* ---------- 简介 ---------- */
.video-desc {
  margin-top: 12px;
}

.video-desc__text {
  margin: 0;
  white-space: pre-wrap;
  word-break: break-word;
  line-height: 1.6;
}

.video-desc__text--clamp {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* ---------- 侧边栏 ---------- */
.video-side {
  align-self: flex-start;
}

.video-side__title {
  margin: 0 0 8px;
  font-size: 1rem;
  font-weight: 600;
}

.video-side__item {
  position: relative;
  margin-bottom: 8px;
}

.video-side__hot {
  position: absolute;
  top: 6px;
  left: 6px;
  z-index: 1;
}

@media (max-width: 600px) {
  .video-page__container {
    padding: 8px 12px 24px;
  }

  .video-actions__channel {
    margin-inline-start: 0;
  }

  .video-head__title {
    font-size: 1.125rem;
  }
}
</style>
