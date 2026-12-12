<template>
  <div class="upload-form">
    <!-- 基本信息 -->
    <UploadSectionCard
      class="mb-4"
      icon="mdi-information-outline"
      title="基本信息"
      hint="分区决定稿件出现在哪个频道，标题和简介会展示在文章卡片上"
      :done="basicDone"
    >
      <div class="d-flex ga-4 flex-wrap">
        <v-select
          v-model="selectedMainCategory"
          class="flex-grow-1"
          style="min-width: 220px"
          :items="category"
          label="主分区"
          placeholder="请选择主分区"
          prepend-inner-icon="mdi-shape-outline"
          @update:model-value="getMainCategory"
        ></v-select>
        <v-select
          v-model="selectedSubCategory"
          class="flex-grow-1"
          style="min-width: 220px"
          :items="categoryChildren"
          label="子分区"
          placeholder="请选择子分区"
          prepend-inner-icon="mdi-tag-outline"
          :disabled="!categoryChildren.length"
          @update:model-value="getArticleCategory"
        ></v-select>
      </div>

      <v-text-field
        v-model="article.title"
        class="mt-4"
        placeholder="为你的文章添加一个吸引人的标题"
        label="标题"
        counter="100"
        :rules="[(v) => !!v || '标题不能为空', (v) => (v && v.length <= 100) || '标题不能超过100个字符']"
        prepend-inner-icon="mdi-format-title"
      ></v-text-field>

      <v-textarea
        v-model="article.describe"
        label="简介"
        auto-grow
        rows="3"
        counter="1000"
        placeholder="填写更全面的文章信息，让更多人找到你的文章"
        prepend-inner-icon="mdi-text-box-outline"
        :rules="[(v) => !v || v.length <= 1000 || '简介不能超过1000个字符']"
      ></v-textarea>
    </UploadSectionCard>

    <!-- 封面图 -->
    <UploadSectionCard
      class="mb-4"
      icon="mdi-image-outline"
      title="封面图"
      hint="可不填，也能随时换图或移除，保存后生效；有封面时文章卡片显示封面，没有则显示默认渐变底图"
      :done="!!article.imgUrl"
    >
      <CoverUploadPanel
        v-model:img-url="article.imgUrl"
        v-model:image-id="article.imageId"
        endpoint="/upload/article/cover"
        empty-message="请先选择文章封面，然后上传！"
        clearable
        @notify="showMessage"
      />
    </UploadSectionCard>

    <!-- 正文内容 -->
    <UploadSectionCard
      class="mb-4"
      icon="mdi-file-document-edit-outline"
      title="正文内容"
      hint="支持 Markdown 与图片，最多 3 个段落；加密段落必须设置访问密码"
      :done="contentDone"
    >
      <template #actions>
        <v-btn
          v-if="articleSegments.length < 3"
          size="small"
          variant="tonal"
          color="primary"
          prepend-icon="mdi-plus"
          @click="addNewSegment"
        >
          添加段落
        </v-btn>
      </template>

      <article-segment
        v-for="(segment, index) in articleSegments"
        :key="segment.uid"
        :ref="`segment${index}`"
        :segment="segment"
        :index="index"
        :segments="articleSegments"
        :article-type-options="articleTypeOptions"
        :cachekey="segCacheKey(segment)"
        @update-content="updateSegmentContent"
        @update-type="updateSegmentType"
        @update-password="updateSegmentPassword"
        @remove-segment="removeSegment"
      ></article-segment>
      <div v-if="!articleSegments.length" class="text-body-2 text-medium-emphasis">
        还没有段落，点击右上角「添加段落」开始写作。
      </div>
    </UploadSectionCard>

    <!-- 标签 -->
    <UploadSectionCard
      class="mb-4"
      icon="mdi-tag-multiple-outline"
      title="标签"
      hint="最多 6 个，标签越准确越容易被搜到"
      :done="tagDone"
    >
      <v-combobox
        v-model="article.tag"
        label="标签"
        placeholder="添加标签让更多人找到你的文章（最多6个）"
        multiple
        chips
        closable-chips
        prepend-inner-icon="mdi-tag-multiple-outline"
        :rules="[
          (v) => (v && v.length > 0) || '至少添加一个标签',
          (v) => !v || v.length <= 6 || '最多只能添加6个标签',
        ]"
      ></v-combobox>
    </UploadSectionCard>

    <!-- 投票设置：仅文本稿件支持在发布时一并创建；视频稿件仍在详情页由作者发起 -->
    <UploadSectionCard
      v-if="editCode === -1"
      class="mb-4"
      icon="mdi-poll"
      title="投票设置（可选）"
      hint="发布时可同时创建投票，支持单选/多选、截止时间与结果可见性；不添加也可在发布后到详情页发起"
      :done="!enablePoll || pollValid"
    >
      <template #actions>
        <v-switch
          v-model="enablePoll"
          label="添加投票"
          color="primary"
          density="compact"
          hide-details
          class="flex-shrink-0"
        />
      </template>
      <PollComposer
        v-if="enablePoll"
        ref="pollComposer"
        v-model="pollSetting"
        @update:valid="pollValid = $event"
      />
      <div v-else class="text-caption text-medium-emphasis">
        未启用投票，稿件将按普通文本稿件发布。
      </div>
    </UploadSectionCard>

    <UploadSubmitBar
      :missing="missingLabels"
      :ready="isFormValid"
      :submitting="isSubmitting"
      :submit-text="editCode !== -1 ? '保存修改' : '立即投稿'"
      @submit="publishArticle"
    />

    <!-- 消息提示：统一由 useMessage + AppSnackbar 承载 -->
    <AppSnackbar :state="toast" />
  </div>
</template>

<script>
import ArticleSegment from '@/components/upload/ArticleSegment.vue'
import AppSnackbar from '@/components/common/AppSnackbar.vue'
import UploadSectionCard from '@/components/upload/UploadSectionCard.vue'
import CoverUploadPanel from '@/components/upload/CoverUploadPanel.vue'
import UploadSubmitBar from '@/components/upload/UploadSubmitBar.vue'
import PollComposer from '@/components/card/PollComposer.vue'
import { defaultPollSetting } from '@/utils/poll'
import { useMessage } from '@/composables/useMessage'
import {
  loadDraft,
  saveDraft,
  clearDraft,
  draftSegKey,
  newSegmentUid
} from '@/composables/useDraft'

export default {
  components: {
    ArticleSegment,
    AppSnackbar,
    UploadSectionCard,
    CoverUploadPanel,
    UploadSubmitBar,
    PollComposer,
  },
  emits: ['checklist'],
  setup() {
    const { toast, showMessage, showSuccessMessage, showErrorMessage } = useMessage()
    return { toast, showMessage, showSuccessMessage, showErrorMessage }
  },
  data() {
    return {
      article: {
        title: '',
        describe: '',
        imgUrl: '',
        category: -1,
        tag: [],
        imageId: '',
        textList: []
      },
      articleSegments: [],
      articleTypeOptions: [
        { title: '普通文章', value: 0 },
        { title: '回复可见', value: 1 },
        { title: '加密文章', value: 2 }
      ],
      categoryMap: {
        Set: function (key, value) {
          this[key] = value
        },
        Get: function (key) {
          return this[key]
        },
        Contains: function (key) {
          return this.Get(key) != null
        },
        Remove: function (key) {
          delete this[key]
        },
      },
      category: [],
      categoryChildren: [],
      selectedMainCategory: null,
      selectedSubCategory: null,
      nowCategory: {},
      isSubmitting: false,
      editCode: -1,
      /** 发布时附带创建投票（仅文本稿件、仅新建态） */
      enablePoll: false,
      pollSetting: defaultPollSetting(),
      pollValid: true,
      /** 草稿写入防抖计时器 */
      draftTimer: null
    }
  },
  computed: {
    basicDone() {
      return this.article.category !== -1 && !!(this.article.title || '').trim()
    },
    tagDone() {
      return this.article.tag.length > 0 && this.article.tag.length <= 6
    },
    contentDone() {
      return (
        this.articleSegments.length > 0 &&
        this.articleSegments.every(
          (segment) =>
            (segment.content || '').trim() !== '' && (segment.type !== 2 || segment.password)
        )
      )
    },
    isFormValid() {
      return this.basicDone && this.tagDone && this.contentDone
    },
    /** 右侧「发布检查清单」的数据源，封面是可选项 */
    checklist() {
      return [
        { key: 'category', label: '选择分区', done: this.article.category !== -1 },
        { key: 'title', label: '填写标题', done: !!(this.article.title || '').trim() },
        { key: 'cover', label: '上传封面', done: !!this.article.imgUrl, optional: true },
        { key: 'content', label: '撰写正文', done: this.contentDone },
        { key: 'tag', label: '添加标签', done: this.tagDone },
      ]
    },
    missingLabels() {
      return this.checklist.filter((item) => !item.done && !item.optional).map((item) => item.label)
    },
  },
  watch: {
    checklist: {
      immediate: true,
      deep: true,
      handler(value) {
        this.$emit('checklist', value)
      },
    },
    // 表单字段/段落结构一变就防抖写草稿（正文由 Vditor cache 自己写，不经这里）
    article: {
      deep: true,
      handler() {
        this.scheduleDraftSave()
      },
    },
    articleSegments: {
      deep: true,
      handler() {
        this.scheduleDraftSave()
      },
    },
    // 投票配置也要进草稿，刷新页面不丢
    pollSetting: {
      deep: true,
      handler() {
        this.scheduleDraftSave()
      },
    },
    enablePoll() {
      this.scheduleDraftSave()
    },
  },
  created() {
    this.getCategory()
    // 判断编辑状态
    this.editCode = parseInt(this.$route.query.edit) || -1

    if (this.editCode && this.editCode !== -1) {
      this.editArticle()
    } else {
      // 新建态：先尝试恢复草稿（表单字段 + 段落结构；正文由 Vditor cache 自己恢复）
      const draft = loadDraft('article', 'new')
      if (draft) {
        this.restoreDraft(draft)
      } else {
        this.articleSegments.push(this.newSegment())
      }
    }
  },
  methods: {
    /** 新段落对象（uid 稳定，Vditor cache key 与它绑定，删除段落时按 uid 清 key） */
    newSegment(content = '', type = 0, sort = 0, uid = null) {
      return {
        uid: uid || newSegmentUid(),
        content,
        type,
        password: '',
        sort
      }
    },

    /** 段落正文的 Vditor cache key；编辑态用稿件 id 命名空间，与新建态草稿隔离 */
    segCacheKey(segment) {
      const draftId = this.editCode !== -1 ? `edit-${this.editCode}` : 'new'
      return draftSegKey(draftId, segment.uid)
    },

    /** 回填草稿：表单字段 + 段落结构。加密段落只恢复 type，密码必须重新输入 */
    restoreDraft(draft) {
      this.article.title = draft.title || ''
      this.article.describe = draft.describe || ''
      this.article.imgUrl = draft.imgUrl || ''
      this.article.imageId = draft.imageId || ''
      this.article.tag = Array.isArray(draft.tag) ? [...draft.tag] : []
      this.article.category = typeof draft.category === 'number' ? draft.category : -1
      this.selectedMainCategory = draft.selectedMainCategory || null
      this.selectedSubCategory = draft.selectedSubCategory || null
      this.enablePoll = !!draft.enablePoll
      this.pollSetting = draft.poll
        ? { ...defaultPollSetting(), ...draft.poll }
        : defaultPollSetting()
      if (draft.selectedMainCategory) {
        // 主分区选择后加载子分区列表（分区数据来自 getCategory，可能还没回来，
        // 这里只是设置选择值，子分区列表加载后再回填 selectedSubCategory 已由上面赋值覆盖）
        this.nowCategory = this.categoryMap.Get(draft.selectedMainCategory) || this.nowCategory
        const c = this.nowCategory.children
        if (c) {
          this.categoryChildren = []
          for (let i = 0; i < c.length; i++) {
            this.categoryChildren.push(c[i].name)
          }
        }
      }

      const segs = Array.isArray(draft.segments) ? draft.segments : []
      // uid 必须沿用草稿里存的：正文缓存 key（segCacheKey）跟 uid 绑定，
      // 换新 uid 就找不到缓存了
      this.articleSegments = segs.map((seg, idx) =>
        this.newSegment('', seg.type ?? 0, seg.sort ?? idx, seg.uid)
      )
      // 注意：段落正文不在 meta 里，由各自 Vditor cache（segCacheKey）在编辑器初始化时恢复；
      // 加密段落密码不落盘，恢复后要求重新输入（只保留 type）
      const hasEncrypted = this.articleSegments.some((s) => s.type === 2)
      const savedAt = new Date(draft.updatedAt).toLocaleString()
      this.showSuccessMessage(
        `已恢复上次未提交的草稿（保存于 ${savedAt}）` +
          (hasEncrypted ? '；加密段落的密码不会保存，请重新输入' : '')
      )
    },

    /** 把当前表单写进草稿（不含正文、不含密码；正文由 Vditor cache 实时写） */
    persistDraft() {
      saveDraft('article', 'new', {
        title: this.article.title,
        describe: this.article.describe,
        imgUrl: this.article.imgUrl,
        imageId: this.article.imageId,
        tag: [...this.article.tag],
        category: this.article.category,
        selectedMainCategory: this.selectedMainCategory,
        selectedSubCategory: this.selectedSubCategory,
        enablePoll: this.enablePoll,
        // 投票配置不含敏感信息；截止时间是绝对时间戳，恢复后若已过期会由 PollComposer 提示
        poll: this.enablePoll ? this.pollSetting : null,
        segments: this.articleSegments.map((seg) => ({
          uid: seg.uid,
          type: seg.type,
          sort: seg.sort
        }))
      })
    },

    /** 500ms 防抖写草稿，避免每次按键都打 localStorage */
    scheduleDraftSave() {
      if (this.editCode !== -1) return // 编辑态以服务端为准，不写草稿
      if (this.draftTimer) clearTimeout(this.draftTimer)
      this.draftTimer = setTimeout(() => {
        this.draftTimer = null
        this.persistDraft()
      }, 500)
    },

    /** 投稿成功后清空草稿（meta + 各段落正文缓存） */
    discardDraft() {
      if (this.draftTimer) {
        clearTimeout(this.draftTimer)
        this.draftTimer = null
      }
      clearDraft('article', 'new')
    },

    // 添加新段落
    addNewSegment() {
      if (this.articleSegments.length >= 3) {
        this.showErrorMessage('最多只能添加3个段落')
        return
      }

      // 找出当前最大的sort值
      const maxSort = Math.max(...this.articleSegments.map(segment => segment.sort))

      this.articleSegments.push(this.newSegment('', 0, maxSort + 1))
    },
    
    // 更新段落内容
    updateSegmentContent(index, content) {
      this.articleSegments[index].content = content
    },
    
    // 更新段落类型
    updateSegmentType(index, type) {
      this.articleSegments[index].type = type
      // 如果不是加密文章，清空密码
      if (type !== 2) {
        this.articleSegments[index].password = ''
      }
    },

    // 更新段落密码（仅加密段落会触发）
    updateSegmentPassword(index, password) {
      this.articleSegments[index].password = password
    },
    
    // 删除段落
    removeSegment(index) {
      const removed = this.articleSegments[index]
      // 段落没了，正文缓存必须一起清，否则 key 里的内容会变成孤儿数据；
      // 之后 index 重排也不影响（key 用 uid 不用 index）
      if (removed && removed.uid) {
        try {
          window.localStorage.removeItem(this.segCacheKey(removed))
        } catch {
          /* 隐私模式等异常忽略 */
        }
      }
      this.articleSegments.splice(index, 1)
      // 更新排序值
      this.articleSegments.forEach((segment, idx) => {
        segment.sort = idx
      })
    },
    
    // 修改编辑文章方法
    editArticle() {
      this.httpGet(`/article/text/${this.editCode}`, (json) => {
        if (json.data != null) {
          // 回显数据
          const editData = json.data

          // 基础信息回显
          this.article.id = editData.id
          this.article.title = editData.title
          this.article.describe = editData.describes
          this.article.imgUrl = editData.imgUrl
          this.article.imageId = editData.imageId
          this.article.tag = [...editData.tag]

          // 处理分类数据
          if (editData.fatherCategory) {
            // 设置主分区
            this.selectedMainCategory = editData.fatherCategory.name
            this.nowCategory = editData.fatherCategory

            // 加载子分区列表
            this.getMainCategory(editData.fatherCategory.name)

            // 设置子分区（延迟执行确保子分区列表已加载）
            if (editData.childrenCategory) {
              this.selectedSubCategory = editData.childrenCategory.name
              this.article.category = editData.childrenCategory.id
            } else {
              this.article.category = editData.fatherCategory.id
            }
          }

          // 加载文章内容
          if (editData.text && editData.text.length > 0) {
            // 清空默认段落
            this.articleSegments = []
            
            // 添加所有段落
            editData.text.forEach((item, index) => {
              this.articleSegments.push({
                uid: newSegmentUid(),
                content: item.content,
                type: item.type !== undefined ? item.type : 0,
                password: item.password || '',
                sort: item.sort !== undefined ? item.sort : index
              })
            })
          }

          this.showSuccessMessage('文章数据加载成功，可以进行编辑')
        } else {
          this.showErrorMessage('无法加载文章数据')
          this.$router.push('/studio/upload')
        }
      })
    },
    
    // 修改发布文章方法
    publishArticle() {
      if (!this.article.title || this.article.tag.length === 0 || this.article.category === -1) {
        this.showErrorMessage('标题、标签和分区不能为空')
        return
      }
      
      // 检查是否有内容为空的段落
      const emptySegments = this.articleSegments.filter((segment) => !(segment.content || '').trim())
      if (emptySegments.length > 0) {
        this.showErrorMessage('文章段落内容不能为空')
        return
      }
      
      // 检查加密文章是否设置了密码
      const encryptedSegmentsWithoutPassword = this.articleSegments.filter(
        (segment) => segment.type === 2 && !segment.password
      )
      if (encryptedSegmentsWithoutPassword.length > 0) {
        this.showErrorMessage('加密段落必须设置访问密码')
        return
      }
      
      if (this.article.tag.length > 6) {
        this.showErrorMessage('标签不能超过6个')
        return
      }

      // 文本稿件新建态：启用投票时先校验，再把配置随稿件一起提交。
      // 后端在同一个事务里创建稿件与投票，任一步失败整体回滚，不会出现半成品。
      if (this.editCode === -1 && this.enablePoll) {
        const setting = this.$refs.pollComposer?.validate?.()
        if (!setting) {
          this.showErrorMessage('请完善投票设置后再提交')
          return
        }
        this.article.poll = setting
      } else {
        delete this.article.poll
      }

      this.isSubmitting = true

      // 准备文章内容
      this.article.textList = this.articleSegments
      
      // 根据是否为编辑模式选择不同的API端点
      const apiEndpoint =
        this.editCode && this.editCode !== -1 ? `/article/text/update` : '/article/text'

      this.httpPost(apiEndpoint, this.article, (json) => {
        this.isSubmitting = false

        if (json.status === 200) {
          // 投稿成功 → 草稿立即清掉，刷新后不再回填
          this.discardDraft()
          this.showSuccessMessage(
            this.editCode !== -1 ? '更新成功' : '投稿成功，等待审核通过后你就可以看到你的文章了'
          )
          this.$router.push('/studio')
        } else {
          this.showErrorMessage(json.message || '提交失败')
        }
      })
    },

    getCategory() {
      this.httpGet('/category/list', (json) => {
        for (let i = 0; i < json.data.length; i++) {
          const name = json.data[i].name
          this.category.push(name)
          this.categoryMap.Set(name, json.data[i])
        }
        // 草稿恢复发生在分区列表异步回来之前，
        // 这里补一次子分区列表加载，否则子分区下拉是空的
        if (this.selectedMainCategory && !this.categoryChildren.length) {
          this.nowCategory = this.categoryMap.Get(this.selectedMainCategory) || this.nowCategory
          const c = this.nowCategory.children
          if (c) {
            for (let i = 0; i < c.length; i++) {
              this.categoryChildren.push(c[i].name)
            }
          }
        }
      })
    },

    getMainCategory(value) {
      this.categoryChildren = []
      this.selectedSubCategory = null
      this.nowCategory = this.categoryMap.Get(value)
      this.article.category = this.nowCategory.id

      const c = this.nowCategory.children
      if (c) {
        for (let i = 0; i < c.length; i++) {
          this.categoryChildren.push(c[i].name)
        }
      }
    },

    getArticleCategory(value) {
      const c = this.nowCategory.children
      for (let i = 0; i < c.length; i++) {
        if (c[i].name === value) {
          this.article.category = c[i].id
        }
      }
    },
  },
}
</script>
