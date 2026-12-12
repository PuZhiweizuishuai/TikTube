<template>
  <div class="text-page">
    <v-snackbar v-model="snackbar.show" :color="snackbar.color" :timeout="2000" location="top">
      {{ snackbar.text }}
    </v-snackbar>

    <v-container class="text-page__container" fluid>
      <!-- 加载态：避免白屏闪一下 -->
      <div v-if="textData == null" class="text-page__loading">
        <v-skeleton-loader type="heading, text, text, image, text, text" rounded="lg" />
      </div>

      <!--
        两栏：左正文 / 右目录（与播放页同一套 YouTube 栅格，lg 8 : 4）
        小屏时右栏整块隐去，目录改用正文上方的折叠面板，避免目录被推到评论区之后
      -->
      <v-row v-else class="text-page__row">
        <v-col cols="12" lg="8">
          <!-- 标题与元信息 -->
          <header class="text-head">
            <router-link
              v-if="textData.childrenCategory"
              :to="`/v/${textData.childrenCategory.id}`"
              class="text-head__pill text-decoration-none"
            >
              <v-icon icon="mdi-tag-outline" size="15" class="me-1" />
              {{ categoryText }}
            </router-link>

            <h1 class="text-head__title">{{ textData.title }}</h1>

            <div class="text-head__meta">
              <span>{{ formatCount(textData.viewCount) }} 次阅读</span>
              <span class="text-head__dot">·</span>
              <span>{{ TimeUtil.renderTime(textData.createTime) }}</span>
              <template v-if="readingMinutes">
                <span class="text-head__dot">·</span>
                <span>约 {{ readingMinutes }} 分钟读完</span>
              </template>
              <v-btn
                size="small"
                variant="text"
                color="error"
                class="ms-auto"
                prepend-icon="mdi-flag-outline"
                @click="showReportDialog = true"
              >
                举报
              </v-btn>
            </div>
          </header>

          <!-- 操作区：左侧互动按钮，右侧作者信息（与播放页保持同一套布局） -->
          <div class="text-actions">
            <div class="text-actions__group">
              <v-sheet class="text-actions__like" rounded="pill" border>
                <v-btn
                  variant="text"
                  size="small"
                  :color="isLiked ? 'primary' : undefined"
                  :prepend-icon="isLiked ? 'mdi-thumb-up' : 'mdi-thumb-up-outline'"
                  @click="likeText"
                >
                  {{ formatCount(textData.likeCount) }}
                </v-btn>
                <v-divider vertical inset />
                <v-btn
                  variant="text"
                  size="small"
                  :color="isDisliked ? 'error' : undefined"
                  :prepend-icon="isDisliked ? 'mdi-thumb-down' : 'mdi-thumb-down-outline'"
                  @click="dislikeText"
                >
                  {{ formatCount(textData.dislikeCount) }}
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
                {{ formatCount(textData.favoriteCount) }}
              </v-btn>
            </div>

            <div class="text-actions__channel">
              <router-link
                :to="`/user/${textData.userId}`"
                class="text-actions__author text-decoration-none"
              >
                <v-avatar size="40" color="surface-variant">
                  <v-img
                    v-if="textData.avatarUrl"
                    :src="textData.avatarUrl"
                    :alt="textData.username"
                    cover
                  />
                  <v-icon v-else size="22">mdi-account-circle-outline</v-icon>
                </v-avatar>
                <div class="text-actions__author-name">
                  <div class="text-body-2 font-weight-medium">{{ textData.username }}</div>
                  <div class="text-caption text-medium-emphasis">
                    {{ formatCount(textData.fansCount) }} 粉丝
                  </div>
                </div>
              </router-link>

              <v-btn
                v-if="!isSelf"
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

          <!-- 小屏目录：正文上方的折叠面板（宽屏走右栏目录） -->
          <v-card
            v-if="!isLargeScreen && headings.length"
            class="text-toc-card app-glass-card"
            variant="flat"
            rounded="lg"
          >
            <v-expansion-panels flat variant="accordion">
              <v-expansion-panel>
                <v-expansion-panel-title class="text-body-2">
                  <v-icon icon="mdi-format-list-bulleted" size="18" class="me-2" />
                  目录（{{ headings.length }} 节）
                </v-expansion-panel-title>
                <v-expansion-panel-text>
                  <ArticleToc :headings="headings" :offset="88" />
                </v-expansion-panel-text>
              </v-expansion-panel>
            </v-expansion-panels>
          </v-card>

          <!-- 正文：简介 + 正文段落 + 标签收在同一张卡里，读起来像一篇文章 -->
          <v-card class="text-content" rounded="lg">
            <div v-if="textData.describes" class="text-content__desc">
              <p
                class="text-desc"
                :class="{ 'text-desc--clamp': !descExpanded && canExpandDesc }"
              >
                {{ textData.describes }}
              </p>
              <v-btn
                v-if="canExpandDesc"
                size="x-small"
                variant="text"
                class="mt-1 px-0"
                @click="descExpanded = !descExpanded"
              >
                {{ descExpanded ? '收起' : '展开' }}
              </v-btn>
            </div>

            <v-divider v-if="textData.describes" />

            <div ref="bodyEl" class="text-content__body">
              <div v-for="(segment, index) in textData.text" :key="index">
                <ShowMarkdown
                  v-if="segment.type === 0 || segment.content"
                  :markdown="segment.content"
                  :speech="false"
                  :anchor="index + 1"
                  @rendered="collectHeadings"
                />

                <!-- 回复后可见 -->
                <div v-else-if="segment.type === 1" class="text-locked">
                  <v-icon size="40" color="warning" class="mb-2">mdi-comment-alert-outline</v-icon>
                  <p class="text-subtitle-1 font-weight-medium mb-1">回复后可见</p>
                  <p class="text-body-2 text-medium-emphasis mb-0">评论本文章后即可查看全部内容</p>
                </div>

                <!-- 密码保护 -->
                <div v-else-if="segment.type === 2" class="text-locked">
                  <v-icon size="40" color="warning" class="mb-2">mdi-lock-outline</v-icon>
                  <p class="text-subtitle-1 font-weight-medium mb-1">密码保护</p>
                  <p class="text-body-2 text-medium-emphasis mb-3">
                    此内容已被作者加密，请输入密码查看
                  </p>
                  <v-form class="text-locked__form" @submit.prevent="checkPassword(segment, index)">
                    <v-text-field
                      v-model="passwordInputs[index]"
                      label="请输入密码"
                      variant="outlined"
                      density="comfortable"
                      hide-details
                      :append-inner-icon="showPassword ? 'mdi-eye-off' : 'mdi-eye'"
                      :type="showPassword ? 'text' : 'password'"
                      @click:append-inner="showPassword = !showPassword"
                    ></v-text-field>
                    <v-btn color="primary" type="submit" class="mt-3">确认</v-btn>
                  </v-form>
                </div>

                <div v-else class="text-locked">
                  <v-icon size="40" color="error" class="mb-2">mdi-alert-circle-outline</v-icon>
                  <p class="text-body-1 mb-0">内容不可用</p>
                </div>

                <v-divider
                  v-if="textData.text.length > 1 && index < textData.text.length - 1"
                  class="my-6"
                ></v-divider>
              </div>
            </div>

            <template v-if="tags.length">
              <v-divider />
              <div class="text-content__tags">
                <v-chip
                  v-for="item in tags"
                  :key="item"
                  size="small"
                  variant="flat"
                  color="primary"
                  density="comfortable"
                >
                  {{ item }}
                </v-chip>
              </div>
            </template>
          </v-card>

          <!-- 稿件投票：作者/管理员可发起，观众一人一票 -->
          <ArticlePoll class="mt-4" :article-id="id" :author-id="textData.userId" />

          <!-- 评论区 -->
          <Comment
            class="mt-4"
            :article="id"
            :author-id="textData.userId"
            :typenum="1"
            :count="textData.commentCount"
          />
        </v-col>

        <!-- 右栏：作者 / 目录 / TA 的其它文章 -->
        <v-col v-if="isLargeScreen" cols="12" lg="4">
          <TextSidePanel
            :text="textData"
            :headings="headings"
            :related="related"
            :is-followed="isFollowed"
            :is-self="isSelf"
            @toggle-follow="toggleFollow"
          />
        </v-col>
      </v-row>
    </v-container>

    <v-dialog v-model="showReportDialog" width="50vh">
      <OpinionCard
        :targetId="id"
        :typeNum="0"
        :target-title="textData ? textData.title : ''"
        :isReport="true"
        @close="showReportDialog = false"
        @success="handleReportSuccess"
      />
    </v-dialog>

    <!-- 分享卡片弹窗 -->
    <v-dialog max-width="600" v-model="shareDialog">
      <ShareCard :article="textData" />
    </v-dialog>

    <!-- 收藏夹选择弹窗 -->
    <FavoriteDialog
      v-model="favoriteDialog"
      :article-id="id"
      @favorited="onFavorited"
      @error="(msg) => showMessage(msg, 'error')"
    />
  </div>
</template>

<script>
import TimeUtil from '@/utils/time-util'
import Comment from '@/views/comment/VideoComment.vue'
import { useUserStore } from '@/stores/userStore'
import ShareCard from '@/components/card/ShareCard.vue'
import ShowMarkdown from '@/components/vditor/ShowMarkdown.vue'
import OpinionCard from '@/components/card/OpinionCard.vue'
import FavoriteDialog from '@/components/common/FavoriteDialog.vue'
import ArticlePoll from '@/components/card/ArticlePoll.vue'
import ArticleToc from '@/components/text/ArticleToc.vue'
import TextSidePanel from '@/components/text/TextSidePanel.vue'
import { formatCount } from '@/utils/format'

export default {
  name: 'TextView',
  components: {
    Comment,
    ShareCard,
    ShowMarkdown,
    OpinionCard,
    FavoriteDialog,
    ArticlePoll,
    ArticleToc,
    TextSidePanel,
  },
  data() {
    return {
      TimeUtil,
      id: 0,
      textData: null,
      textContent: null, // 保留这个变量以兼容现有代码
      passwordInputs: [], // 存储每个段落的密码输入
      isLiked: false,
      isDisliked: false,
      isFavorited: false,
      isFollowed: false,
      userInfo: useUserStore(),
      snackbar: {
        show: false,
        text: '',
        color: 'success',
      },
      shareDialog: false,
      favoriteDialog: false,
      showReportDialog: false,
      password: '',
      showPassword: false,
      /** 简介是否展开（超过两行才出现展开按钮） */
      descExpanded: false,
      /** 正文标题（右侧目录用），由 ShowMarkdown 渲染完成后从 DOM 收集 */
      headings: [],
      /** 同一作者的其它文章 */
      related: [],
    }
  },
  computed: {
    categoryText() {
      const child = this.textData && this.textData.childrenCategory
      if (!child) {
        return ''
      }
      const father = this.textData.fatherCategory
      return father && child.fatherId !== 0 ? `${father.name} / ${child.name}` : child.name
    },
    /** 简介超过两行才需要「展开/收起」 */
    canExpandDesc() {
      const text = (this.textData && this.textData.describes) || ''
      return text.length > 80
    },
    /** 宽屏才渲染右栏（小屏用正文上方的折叠目录代替） */
    isLargeScreen() {
      return this.$vuetify.display.lgAndUp
    },
    tags() {
      const list = this.textData && this.textData.tag
      return Array.isArray(list) ? list : []
    },
    isSelf() {
      return Number(this.textData?.userId) === Number(this.userInfo.userData?.id)
    },
    /** 正文粗略字数：去掉图片语法与常见 Markdown 标记后按字符数算 */
    textChars() {
      const list = (this.textData && this.textData.text) || []
      return list.reduce((total, segment) => {
        if (!segment || !segment.content) return total
        const plain = segment.content
          .replace(/!\[[^\]]*\]\([^)]*\)/g, '')
          .replace(/[\s#>*`~-]/g, '')
        return total + plain.length
      }, 0)
    },
    /** 阅读时长：按中文 400 字/分钟粗估，最短 1 分钟 */
    readingMinutes() {
      if (!this.textChars) return 0
      return Math.max(1, Math.round(this.textChars / 400))
    },
  },
  created() {
    window.scrollTo({
      top: 0,
      behavior: 'smooth',
    })
    this.id = parseInt(this.$route.params.id)
    this.getTextInfo()
  },
  methods: {
    formatCount,
    handleReportSuccess() {
      // 处理举报成功的逻辑
    },
    getTextInfo() {
      this.httpGet(`/article/text/${this.id}`, (json) => {
        if (json.status === 200 && json.data.isShow) {
          this.textData = json.data
          // 保留textContent以兼容现有代码
          this.textContent = this.textData.text.length > 0 ? this.textData.text[0] : null
          // 初始化密码输入数组
          this.passwordInputs = new Array(this.textData.text.length).fill('')
          document.title = json.data.title
          // 假设数据中包含点赞和点踩数量，如果没有则使用默认值
          this.likeCount = json.data.likeCount || 0
          this.dislikeCount = json.data.dislikeCount || 0
          this.checkLike()
          this.checkDislike()
          this.checkFavorites()
          this.checkFollow()
          this.loadRelated()
        } else {
          // 显示 404
          this.$router.push('/')
        }
      })
    },
    /**
     * 从正文 DOM 收集标题，交给右侧目录。
     * 正文由多段 Markdown 组成，每段渲染完成后都会触发一次，直接整篇重扫即可
     * （标题数量很少，多次扫描的代价可以忽略）。
     */
    collectHeadings() {
      const body = this.$refs.bodyEl
      if (!body) return
      const list = []
      body.querySelectorAll('h1, h2, h3, h4, h5, h6').forEach((node) => {
        const text = (node.textContent || '').trim()
        // Vditor 给标题写了 id（vditorAnchor-xxx），没有 id 的标题无法定位，直接跳过
        if (!node.id || !text) return
        list.push({ id: node.id, text, level: Number(node.tagName.charAt(1)) || 1 })
      })
      this.headings = list
    },
    /** 右栏推荐：同一作者的其它文本稿件（type=2），去掉当前这篇 */
    async loadRelated() {
      const userId = this.textData && this.textData.userId
      if (!userId) return
      try {
        const json = await this.httpGet(`/article/user/list/${userId}?type=2&page=1&limit=8`)
        const list = (json && json.data && json.data.list) || []
        this.related = list.filter((item) => Number(item.id) !== Number(this.id)).slice(0, 6)
      } catch {
        // 侧栏推荐失败不影响正文阅读
        this.related = []
      }
    },
    // 检查密码
    checkPassword(segment, index) {
      if (!this.passwordInputs[index]) {
        this.showMessage('请输入密码', 'warning')
        return
      }

      // 准备发送到服务器的数据
      const passwordData = {
        ...segment,
        password: this.passwordInputs[index],
      }

      // 发送密码验证请求
      this.httpPost('/article/text/password', passwordData, (json) => {
        if (json.status === 200 && json.data) {
          // 密码正确，服务器返回了包含content的完整内容
          this.textData.text[index] = json.data
          // 更改类型为0以显示内容
          this.textData.text[index].type = 0
          this.showMessage('密码正确，已显示内容', 'success')
        } else {
          // 密码错误或请求失败
          this.showMessage(json.message || '密码错误，请重试', 'error')
        }
      })
    },
    // 点赞功能
    likeText() {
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
            this.textData.likeCount += this.isLiked ? 1 : -1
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
            this.textData.favoriteCount -= 1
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
      this.textData.favoriteCount += 1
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
        followUser: this.textData.userId,
        createUser: this.userInfo.userData.id,
      }

      this.httpPost('/follow/add', data, (json) => {
        if (json.data) {
          this.isFollowed = true
          if (this.textData.fansCount !== undefined) {
            this.textData.fansCount += 1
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
        followUser: this.textData.userId,
        createUser: this.userInfo.userData.id,
      }

      this.httpPost('/follow/delete', data, (json) => {
        if (json.data) {
          this.isFollowed = false
          if (this.textData.fansCount !== undefined && this.textData.fansCount > 0) {
            this.textData.fansCount -= 1
          }
          this.showMessage('已取消关注', 'info')
        } else {
          this.showMessage('取消关注失败，请稍后重试', 'error')
        }
      })
    },
    checkFollow() {
      if (this.userInfo.userData == null || this.textData.userId === this.userInfo.userData.id) {
        this.isFollowed = false
        return
      }

      this.httpGet(`/follow/check?followId=${this.textData.userId}`, (json) => {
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
    dislikeText() {
      if (this.userInfo.userData == null) {
        this.showMessage('请先登录后再点踩', 'warning')
        return
      }
      this.httpPost(`/dislike/toggle?dislikeObjId=${this.id}&type=0`, {}, (json) => {
        if (json.status === 200) {
          // 更新点踩状态
          if (json.data.dislike) {
            this.isDisliked = !this.isDisliked
            // 更新点踩数量
            this.textData.dislikeCount += this.isDisliked ? 1 : -1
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
/* 长文阅读：沿用播放页的两栏栅格，但整体比播放页窄一些，避免单行过长 */
.text-page__container {
  max-width: 1440px;
  padding: 16px 24px 32px;
}

.text-page__row {
  row-gap: 8px;
}

.text-page__loading {
  max-width: 900px;
}

/* ---------- 标题与元信息 ---------- */
.text-head__pill {
  display: inline-flex;
  align-items: center;
  padding: 4px 12px;
  border-radius: 999px;
  font-size: 0.8125rem;
  font-weight: 500;
  color: rgb(var(--v-theme-on-surface));
  background-color: rgb(var(--v-theme-surface-variant));
  transition: opacity var(--app-transition-fast) var(--app-easing);
}

.text-head__pill:hover {
  opacity: 0.75;
}

.text-head__title {
  margin: 10px 0 0;
  font-size: 1.5rem;
  font-weight: 600;
  line-height: 1.35;
  color: rgb(var(--v-theme-on-surface));
  word-break: break-word;
}

.text-head__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  margin-top: 6px;
  font-size: 0.8125rem;
  color: rgba(var(--v-theme-on-surface), var(--v-medium-emphasis-opacity));
}

.text-head__dot {
  margin: 0 6px;
}

/* ---------- 操作区 ---------- */
.text-actions {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 12px;
  margin-top: 12px;
}

.text-actions__group {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 8px;
  min-width: 0;
}

.text-actions__like {
  display: inline-flex;
  align-items: center;
  background-color: rgba(var(--v-theme-on-surface), 0.04);
}

.text-actions__channel {
  display: flex;
  align-items: center;
  gap: 12px;
  margin-inline-start: auto;
  min-width: 0;
}

.text-actions__author {
  display: flex;
  align-items: center;
  gap: 10px;
  min-width: 0;
  color: rgb(var(--v-theme-on-surface));
}

.text-actions__author-name {
  min-width: 0;
  line-height: 1.25;
}

/* ---------- 正文 ---------- */
.text-toc-card {
  margin-top: 12px;
}

.text-content {
  margin-top: 16px;
}

/* 简介：正文卡顶部的引子，弱化背景，和正文用分隔线断开 */
.text-content__desc {
  padding: 16px 24px;
  background-color: rgba(var(--v-theme-on-surface), 0.03);
  border-radius: 12px 12px 0 0;
}

.text-desc {
  margin: 0;
  font-size: 0.9375rem;
  line-height: 1.65;
  color: rgba(var(--v-theme-on-surface), var(--v-high-emphasis-opacity));
  white-space: pre-wrap;
  word-break: break-word;
}

.text-desc--clamp {
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  overflow: hidden;
}

/* 正文铺满卡片可用宽度，两侧留白由 padding 控制（此前限了 780px，宽屏下两侧空一大截） */
.text-content__body {
  padding: 28px 24px;
  font-size: 1rem;
  line-height: 1.8;
}

/* 段落之间留出呼吸感，Markdown 自身的外边距不再叠一层 */
.text-content__body :deep(.vditor-reset) {
  font-size: 1rem;
  line-height: 1.8;
}

.text-content__body :deep(.vditor-reset > *:first-child) {
  margin-top: 0 !important;
}

.text-content__body :deep(.vditor-reset > *:last-child) {
  margin-bottom: 0 !important;
}

/* 标题被目录点跳时要停在吸顶导航下方 */
.text-content__body :deep(h1),
.text-content__body :deep(h2),
.text-content__body :deep(h3),
.text-content__body :deep(h4),
.text-content__body :deep(h5),
.text-content__body :deep(h6) {
  scroll-margin-top: calc(var(--app-header-height) + 16px);
}

.text-content__tags {
  display: flex;
  flex-wrap: wrap;
  gap: 8px;
  padding: 14px 24px;
}

.text-locked {
  padding: 32px 16px;
  text-align: center;
}

.text-locked__form {
  max-width: 360px;
  margin-inline: auto;
}

@media (max-width: 960px) {
  .text-page__container {
    padding: 8px 12px 24px;
  }

  .text-head__title {
    font-size: 1.25rem;
  }

  .text-actions__channel {
    margin-inline-start: 0;
  }

  .text-content__desc {
    padding: 14px 16px;
  }

  .text-content__body {
    padding: 18px 16px;
  }

  .text-content__tags {
    padding: 12px 16px;
  }
}
</style>
