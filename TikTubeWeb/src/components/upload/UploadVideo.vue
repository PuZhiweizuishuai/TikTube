<template>
  <div class="upload-form">
    <!-- 视频文件（支持多 P） -->
    <UploadSectionCard
      class="mb-4"
      icon="mdi-movie-open-outline"
      title="视频文件"
      hint="可一次选择多个视频作为分 P，上传完成后可调整播放顺序；第一个分 P 为默认播放"
      :done="uploadDone"
    >
      <template #actions>
        <v-chip
          v-if="parts.length"
          size="small"
          variant="tonal"
          color="primary"
          prepend-icon="mdi-format-list-numbered"
        >
          共 {{ parts.length }} P
        </v-chip>
      </template>

      <FilePondUpdate
        ref="videoUploadTool"
        @video="videoUploadSuccess"
        @file-selected="fileAdd"
        @progress="videoUploadProgress"
      />

      <!-- 分 P 列表：上传中的先占位，完成后补齐时长/分辨率/大小 -->
      <div v-if="parts.length" class="part-list mt-4">
        <div v-for="(part, index) in parts" :key="part.key" class="part-item">
          <v-avatar
            :color="part.status === 'error' ? 'error' : part.status === 'done' ? 'primary' : 'surface-variant'"
            variant="tonal"
            size="34"
            rounded="lg"
          >
            <span class="text-caption font-weight-bold">P{{ index + 1 }}</span>
          </v-avatar>

          <div class="part-item__body">
            <!-- 分 P 标题：默认取文件名（去后缀），投稿人可自定义，播放列表按它展示 -->
            <v-text-field
              v-model="part.title"
              class="part-item__title"
              density="compact"
              variant="outlined"
              hide-details
              :maxlength="100"
              placeholder="分 P 标题，留空则展示文件名"
              prepend-inner-icon="mdi-format-title"
            />
            <div class="part-item__file" :title="part.name">
              <v-icon size="12" class="mr-1">mdi-file-video-outline</v-icon>{{ part.name || '视频文件' }}
            </div>
            <div class="part-item__meta">
              <template v-if="part.status === 'uploading'">
                <v-chip size="x-small" variant="tonal" color="primary" prepend-icon="mdi-cloud-upload-outline">
                  上传中 {{ part.progress }}%
                </v-chip>
              </template>
              <template v-else-if="part.status === 'error'">
                <v-chip size="x-small" variant="tonal" color="error" prepend-icon="mdi-alert-circle-outline">
                  上传失败，请删除后重新选择
                </v-chip>
              </template>
              <template v-else>
                <v-chip size="x-small" variant="tonal" prepend-icon="mdi-clock-outline">
                  {{ (part.record.duration || 0).toFixed(1) }} 秒
                </v-chip>
                <v-chip size="x-small" variant="tonal" prepend-icon="mdi-resize">
                  {{ part.record.width || 0 }}x{{ part.record.height || 0 }}
                </v-chip>
                <v-chip size="x-small" variant="tonal" prepend-icon="mdi-harddisk">
                  {{ formatFileSize(part.record.size || 0) }}
                </v-chip>
              </template>
            </div>
            <v-progress-linear
              v-if="part.status === 'uploading'"
              class="mt-2"
              :model-value="part.progress"
              color="primary"
              height="4"
              rounded
            />
          </div>

          <div class="part-item__actions">
            <v-btn
              icon="mdi-arrow-up"
              size="x-small"
              variant="text"
              title="上移"
              :disabled="index === 0"
              @click="movePart(index, -1)"
            />
            <v-btn
              icon="mdi-arrow-down"
              size="x-small"
              variant="text"
              title="下移"
              :disabled="index === parts.length - 1"
              @click="movePart(index, 1)"
            />
            <v-btn
              icon="mdi-delete-outline"
              size="x-small"
              variant="text"
              color="error"
              title="移除该分 P"
              @click="removePart(index)"
            />
          </div>
        </div>
      </div>
    </UploadSectionCard>

    <!-- 封面图 -->
    <UploadSectionCard
      class="mb-4"
      icon="mdi-image-outline"
      title="封面图"
      hint="必填。视频卡片的封面，建议 16:9、2MB 以内"
      :done="!!article.imgUrl"
    >
      <CoverUploadPanel
        ref="coverPanel"
        v-model:img-url="article.imgUrl"
        v-model:image-id="article.imageId"
        empty-message="请先选择视频封面，然后上传！"
        @notify="showMessage"
      >
        <template #extra>
          <v-btn
            class="mb-3"
            block
            variant="tonal"
            color="primary"
            prepend-icon="mdi-image-frame"
            :disabled="!videoFile"
            @click="openThumbnailCapture"
          >
            {{ videoFile ? '从视频截取封面' : '上传视频后可截取封面' }}
          </v-btn>
        </template>
      </CoverUploadPanel>
    </UploadSectionCard>

    <!-- 基本信息 -->
    <UploadSectionCard
      class="mb-4"
      icon="mdi-information-outline"
      title="基本信息"
      hint="分区决定稿件出现在哪个频道，标题和简介会展示在视频卡片上"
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
          @update:model-value="getVideoCategory"
        ></v-select>
      </div>

      <v-text-field
        v-model="article.title"
        class="mt-4"
        placeholder="为你的视频添加一个吸引人的标题"
        label="标题"
        counter="100"
        :rules="[(v) => !!v || '标题不能为空', (v) => (v && v.length <= 100) || '标题不能超过100个字符']"
        prepend-inner-icon="mdi-format-title"
      ></v-text-field>

      <v-textarea
        v-model="article.describe"
        label="简介"
        auto-grow
        rows="5"
        counter="1000"
        placeholder="填写更全面的视频信息，让更多人找到你的视频"
        prepend-inner-icon="mdi-text-box-outline"
        :rules="[(v) => !v || v.length <= 1000 || '简介不能超过1000个字符']"
      ></v-textarea>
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
        placeholder="添加标签让更多人找到你的视频（最多6个）"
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

    <UploadSubmitBar
      :missing="missingLabels"
      :ready="isFormValid"
      :submitting="isSubmitting"
      :submit-text="editCode !== -1 ? '保存修改' : '立即投稿'"
      @submit="publis"
    />

    <!-- 视频缩略图截取弹窗 -->
    <VideoThumbnailCapture
      :file="videoFile"
      :show="showThumbnailCapture"
      @close="showThumbnailCapture = false"
      @thumbnail-selected="thumbnailSelected"
    />

    <!-- 消息提示：统一由 useMessage + AppSnackbar 承载 -->
    <AppSnackbar :state="toast" />
  </div>
</template>

<script>
import FilePondUpdate from '@/components/upload/FilepondUpload.vue'
import VideoThumbnailCapture from '@/components/upload/VideoThumbnailCapture.vue'
import UploadSectionCard from '@/components/upload/UploadSectionCard.vue'
import CoverUploadPanel from '@/components/upload/CoverUploadPanel.vue'
import UploadSubmitBar from '@/components/upload/UploadSubmitBar.vue'
import StringUtils from '@/utils/string-utils'
import AppSnackbar from '@/components/common/AppSnackbar.vue'
import { useMessage } from '@/composables/useMessage'
import { loadDraft, saveDraft, clearDraft } from '@/composables/useDraft'
export default {
  components: {
    FilePondUpdate,
    VideoThumbnailCapture,
    UploadSectionCard,
    CoverUploadPanel,
    UploadSubmitBar,
    AppSnackbar,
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
        // 保留 video 字段：后端提交 DTO 仍要求单个 video 非空，提交时用第一 P 填充
        video: {},
        imageId: '',
      },
      /**
       * 分 P 列表（顺序即 P 序）。每项：
       * { key, fileId(FilePond 文件 id), file(本地 File，编辑态/草稿恢复时为 null),
       *   name(原始文件名), title(自定义标题，留空则播放列表展示文件名),
       *   status: 'uploading' | 'done' | 'error', progress, record(后端 file_table 记录) }
       */
      parts: [],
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
      showThumbnailCapture: false,
      editCode: -1,
      /** 草稿写入防抖计时器 */
      draftTimer: null,
    }
  },
  computed: {
    /** 截取封面用的本地视频文件：优先用第一 P（草稿/编辑态恢复的记录没有本地文件） */
    videoFile() {
      const first = this.parts[0]
      return first && first.file instanceof File ? first.file : null
    },
    /** 所有分 P 都已上传完成（没有上传中/失败的项） */
    uploadDone() {
      return this.parts.length > 0 && this.parts.every((part) => part.status === 'done' && part.record)
    },
    basicDone() {
      return this.article.category !== -1 && !!(this.article.title || '').trim()
    },
    tagDone() {
      return this.article.tag.length > 0 && this.article.tag.length <= 6
    },
    isFormValid() {
      return this.uploadDone && this.basicDone && this.tagDone && !!this.article.imgUrl
    },
    /** 右侧「发布检查清单」的数据源 */
    checklist() {
      return [
        { key: 'video', label: '上传视频', done: this.uploadDone },
        { key: 'cover', label: '上传封面', done: !!this.article.imgUrl },
        { key: 'category', label: '选择分区', done: this.article.category !== -1 },
        { key: 'title', label: '填写标题', done: !!(this.article.title || '').trim() },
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
    // 表单字段一变就防抖写草稿；已上传的视频/封面记录（id）也一起存，
    // 刷新后回填可继续投稿（文件本身在服务端，不依赖本地句柄）
    article: {
      deep: true,
      handler() {
        this.scheduleDraftSave()
      },
    },
    // 分 P 的上传结果、顺序变化也要进草稿
    parts: {
      deep: true,
      handler() {
        this.scheduleDraftSave()
      },
    },
  },
  created() {
    this.getCategory()
    // 判断编辑状态
    this.editCode = parseInt(this.$route.query.edit) || -1

    if (this.editCode && this.editCode !== -1) {
      this.editVideo()
    } else {
      // 新建态：恢复表单草稿（视频文件句柄无法持久化，只能恢复文字/封面等字段）
      const draft = loadDraft('video', 'new')
      if (draft) {
        this.restoreDraft(draft)
      }
    }
  },
  methods: {
    /** 回填草稿：只恢复表单字段与已入库的视频/封面记录，不恢复本地文件句柄 */
    restoreDraft(draft) {
      this.article.title = draft.title || ''
      this.article.describe = draft.describe || ''
      this.article.imgUrl = draft.imgUrl || ''
      this.article.imageId = draft.imageId || ''
      this.article.tag = Array.isArray(draft.tag) ? [...draft.tag] : []
      this.article.category = typeof draft.category === 'number' ? draft.category : -1
      this.selectedMainCategory = draft.selectedMainCategory || null
      this.selectedSubCategory = draft.selectedSubCategory || null
      // 分 P 记录是服务端的 file_table 行，能恢复则恢复（顺序即 P 序）；
      // 本地文件句柄刷新后必然丢失，只影响「从视频截取封面」
      const savedParts = Array.isArray(draft.videos)
        ? draft.videos
        : draft.video && draft.video.id
          ? [draft.video]
          : []
      this.parts = savedParts.filter((record) => record && record.id).map((record, index) => ({
        key: `part-${record.id}`,
        fileId: null,
        file: null,
        name: record.fileOriginalName || `P${index + 1}`,
        title: this.partDefaultTitle(record),
        status: 'done',
        progress: 100,
        record,
      }))
      this.syncArticleVideo()
      const savedAt = new Date(draft.updatedAt).toLocaleString()
      this.showSuccessMessage(
        `已恢复上次未提交的草稿（保存于 ${savedAt}）` +
          (this.parts.length ? '' : '；视频文件需要重新选择')
      )
    },

    /** 把当前表单写进草稿（含已入库的分 P 记录，便于刷新后继续投稿） */
    persistDraft() {
      saveDraft('video', 'new', {
        title: this.article.title,
        describe: this.article.describe,
        imgUrl: this.article.imgUrl,
        imageId: this.article.imageId,
        tag: [...this.article.tag],
        category: this.article.category,
        selectedMainCategory: this.selectedMainCategory,
        selectedSubCategory: this.selectedSubCategory,
        videos: this.parts
          .filter((part) => part.record && part.record.id)
          .map((part) => this.draftPartRecord(part)),
      })
    },

    /** 草稿只留展示与提交需要的字段，避免把播放 key 之类的数据写进 localStorage */
    draftPartRecord(part) {
      return {
        id: part.record.id,
        type: part.record.type,
        fileOriginalName: part.record.fileOriginalName,
        title: (part.title || '').trim(),
        duration: part.record.duration,
        width: part.record.width,
        height: part.record.height,
        size: part.record.size,
      }
    },

    /** 把第一 P 同步到 article.video（后端提交 DTO 仍要求该字段非空） */
    syncArticleVideo() {
      const first = this.parts[0]
      this.article.video = first && first.record ? first.record : {}
    },

    /** 文件名去掉后缀当分 P 标题；已保存过自定义标题时优先用它 */
    partDefaultTitle(record) {
      if (record && typeof record.title === 'string' && record.title.trim()) {
        return record.title.trim()
      }
      return this.baseName(record ? record.fileOriginalName : '')
    },

    /** 去掉扩展名：a.b.mp4 → a.b */
    baseName(name) {
      const text = (name || '').trim()
      const dot = text.lastIndexOf('.')
      return dot > 0 ? text.substring(0, dot) : text
    },

    /** 500ms 防抖写草稿 */
    scheduleDraftSave() {
      if (this.editCode !== -1) return // 编辑态以服务端为准，不写草稿
      if (this.draftTimer) clearTimeout(this.draftTimer)
      this.draftTimer = setTimeout(() => {
        this.draftTimer = null
        this.persistDraft()
      }, 500)
    },

    /** 投稿成功后清空草稿 */
    discardDraft() {
      if (this.draftTimer) {
        clearTimeout(this.draftTimer)
        this.draftTimer = null
      }
      clearDraft('video', 'new')
    },

    editVideo() {
      this.httpGet(`/article/edit/${this.editCode}`, (json) => {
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

          // 处理视频数据：接口返回的是稿件关联的全部文件（含封面），
          // 只取 type===0 的视频，后端已按 sort 排好序，顺序即 P 序
          const records = (editData.video || []).filter((item) => item.type === 0)
          this.parts = records.map((record, index) => ({
            key: `part-${record.id}`,
            fileId: null,
            file: null,
            name: record.fileOriginalName || `P${index + 1}`,
            title: this.partDefaultTitle(record),
            status: 'done',
            progress: 100,
            record,
          }))
          this.syncArticleVideo()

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

          this.showSuccessMessage('稿件数据加载成功，可以进行编辑')
        } else {
          this.showErrorMessage('无法加载稿件数据')
          this.$router.push('/studio/upload')
        }
      })
    },
    /** 文件被选中：立刻占一个分 P 位，保证 P 序 = 选择顺序（上传是异步完成的） */
    fileAdd(selected) {
      if (!selected) return
      if (this.parts.length >= 100) {
        this.showErrorMessage('分 P 数量不能超过 100')
        return
      }
      const file = selected.file instanceof File ? selected.file : null
      const name = selected.name || (file && file.name) || '视频文件'
      this.parts.push({
        key: `part-${selected.fileId ?? Date.now()}-${Math.random().toString(36).slice(2, 6)}`,
        fileId: selected.fileId ?? null,
        file,
        name,
        // 默认用文件名（去后缀）当标题，投稿人可改成任意名字
        title: this.baseName(name),
        status: 'uploading',
        progress: 0,
        record: null,
      })
    },

    videoUploadProgress({ fileId, loaded, total }) {
      const part = this.parts.find((item) => item.fileId === fileId)
      if (!part || !total) return
      part.progress = Math.min(100, Math.round((loaded / total) * 100))
    },

    /** 移除一个分 P（上传中的同时取消掉 FilePond 任务） */
    removePart(index) {
      const [removed] = this.parts.splice(index, 1)
      if (removed && removed.status === 'uploading' && this.$refs.videoUploadTool) {
        this.$refs.videoUploadTool.cancelFile(removed.fileId)
      }
      this.syncArticleVideo()
    },

    /** 调整分 P 顺序：delta = -1 上移，1 下移 */
    movePart(index, delta) {
      const target = index + delta
      if (target < 0 || target >= this.parts.length) return
      const [part] = this.parts.splice(index, 1)
      this.parts.splice(target, 0, part)
      this.syncArticleVideo()
    },

    // 打开视频截图组件
    openThumbnailCapture() {
      if (!this.videoFile) {
        this.showErrorMessage('请先选择本地视频文件后再截取封面')
        return
      }

      // 确保视频文件类型正确
      if (this.videoFile instanceof File) {
        const fileType = this.videoFile.type
        if (!fileType.startsWith('video/')) {
          this.showErrorMessage('选择的文件不是视频格式')
          return
        }
      }

      this.showThumbnailCapture = true
    },
    thumbnailSelected(file) {
      if (file) {
        // 截取到的画面直接交给封面组件上传
        this.$refs.coverPanel.upload(file)
      }
    },

    publis() {
      if (!this.parts.length) {
        this.showErrorMessage('你还没有上传视频')
        return
      }
      if (!this.uploadDone) {
        this.showErrorMessage('还有分 P 正在上传或上传失败，请处理后再投稿')
        return
      }
      if (
        !this.article.title ||
        !this.article.imgUrl ||
        this.article.tag.length === 0 ||
        this.article.category === -1
      ) {
        this.showErrorMessage('标题，封面，标签，分区不能为空')
        return
      }
      if (this.article.tag.length > 6) {
        this.showErrorMessage('标签不能超过6个')
        return
      }

      this.isSubmitting = true

      // 根据是否为编辑模式选择不同的API端点
      const apiEndpoint =
        this.editCode && this.editCode !== -1 ? `/article/video/update` : '/article/video'

      // videos 的顺序即 P 序；标题跟随本次编辑，留空则后端存空串（播放列表回退文件名）
      const videos = this.parts.map((part) => ({
        id: part.record.id,
        title: (part.title || '').trim(),
      }))
      const payload = {
        ...this.article,
        video: videos[0],
        videos,
      }

      this.httpPost(apiEndpoint, payload, (json) => {
        this.isSubmitting = false

        if (json.status === 200) {
          // 投稿成功 → 草稿立即清掉，刷新后不再回填
          this.discardDraft()
          this.showSuccessMessage(
            this.editCode !== -1 ? '更新成功' : '投稿成功，等待审核通过后你就可以看到你的视频了'
          )
          this.$router.push('/studio')
        } else if (json.status === 4002) {
          this.showErrorMessage(StringUtils.dataErrorMessage(json.data))
        } else {
          this.showErrorMessage(json.message || '提交失败')
        }
      })
    },

    formatFileSize(bytes) {
      if (bytes === 0) return '0 B'
      const k = 1024
      const sizes = ['B', 'KB', 'MB', 'GB']
      const i = Math.floor(Math.log(bytes) / Math.log(k))
      return parseFloat((bytes / Math.pow(k, i)).toFixed(2)) + ' ' + sizes[i]
    },

    videoUploadSuccess(value) {
      const part = this.parts.find((item) => item.fileId === value.fileId)
      if (value.status !== 200) {
        if (part) {
          part.status = 'error'
          part.progress = 0
        }
        this.showErrorMessage('视频上传失败：' + (value.message || '请重试'))
        return
      }

      const record = (value.data || []).find((item) => item.type === 0)
      if (!part || !record) {
        // 列表项已被移除（用户删除）或响应里没有视频记录，丢弃结果即可
        if (part) {
          part.status = 'error'
          part.progress = 0
        }
        return
      }

      part.record = record
      part.status = 'done'
      part.progress = 100
      part.name = record.fileOriginalName || part.name
      // 标题被清空过就用文件名补上，用户改过的标题不动
      if (!(part.title || '').trim()) {
        part.title = this.baseName(part.name)
      }
      this.syncArticleVideo()
      // 第一 P 的文件名自动补标题（标题已填写时不覆盖）
      if (this.parts[0] === part) {
        this.setTitle(record.fileOriginalName)
      }
      if (this.uploadDone) {
        this.showSuccessMessage(
          this.parts.length > 1 ? `共 ${this.parts.length} 个分 P 上传成功` : '上传视频成功'
        )
      }
    },

    setTitle(title) {
      if (!this.article.title) {
        if (title.length > 50) {
          this.article.title = title.substring(0, 50)
        } else {
          this.article.title = title
        }
      }
    },

    getCategory() {
      this.httpGet('/category/list', (json) => {
        for (let i = 0; i < json.data.length; i++) {
          const name = json.data[i].name
          this.category.push(name)
          this.categoryMap.Set(name, json.data[i])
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

    getVideoCategory(value) {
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

<style scoped>
.part-list {
  display: flex;
  flex-direction: column;
  gap: 8px;
}

.part-item {
  display: flex;
  align-items: center;
  gap: 12px;
  padding: 10px 12px;
  border: 1px solid rgb(var(--v-theme-outline));
  background-color: rgb(var(--v-theme-surface-sunken));
  border-radius: var(--app-radius-md);
}

.part-item__body {
  flex: 1 1 auto;
  min-width: 0;
}

.part-item__file {
  display: flex;
  align-items: center;
  margin-top: 4px;
  font-size: 0.75rem;
  color: rgba(var(--v-theme-on-surface), var(--v-medium-emphasis-opacity));
  overflow: hidden;
  text-overflow: ellipsis;
  white-space: nowrap;
}

.part-item__meta {
  display: flex;
  flex-wrap: wrap;
  align-items: center;
  gap: 6px;
  margin-top: 6px;
}

.part-item__actions {
  display: flex;
  align-items: center;
  flex: 0 0 auto;
}
</style>
