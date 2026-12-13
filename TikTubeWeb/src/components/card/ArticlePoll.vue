<!--
  稿件投票入口：稿件作者或管理员可为本稿件发起一个投票，展示与投票交互交给 PollCard。
  投票只挂在稿件上（评论级投票已下线），文本稿件既可以在投稿时就配好，也可以发布后在这里补建（一个稿件仅一个）。
-->
<template>
  <div v-if="poll || canCreate" class="article-poll mb-4">
    <PollCard v-if="poll" :poll="poll" @voted="poll = $event" />

    <v-card v-else variant="tonal" color="primary" rounded="lg">
      <v-card-text class="d-flex flex-wrap align-center py-2 px-4 ga-2">
        <v-icon size="20">mdi-poll</v-icon>
        <span class="text-body-2">为本稿件发起一个投票，和观众互动一下</span>
        <v-spacer />
        <v-btn size="small" variant="flat" color="primary" @click="openDialog">发起投票</v-btn>
      </v-card-text>
    </v-card>

    <v-dialog v-model="dialog" max-width="560">
      <v-card>
        <v-card-title class="text-subtitle-1">发起投票</v-card-title>
        <v-card-text>
          <PollComposer ref="composer" v-model="draft" />
        </v-card-text>
        <v-card-actions>
          <v-spacer />
          <v-btn variant="text" @click="dialog = false">取消</v-btn>
          <v-btn color="primary" :loading="creating" @click="create">发起</v-btn>
        </v-card-actions>
      </v-card>
    </v-dialog>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import http from '@/api/index'
import PollCard from '@/components/card/PollCard.vue'
import PollComposer from '@/components/card/PollComposer.vue'
import { useUserStore } from '@/stores/userStore'
import { useMessage } from '@/composables/useMessage'
import { defaultPollSetting } from '@/utils/poll'

const props = defineProps({
  articleId: { type: [Number, String], default: 0 },
  authorId: { type: [Number, String], default: 0 },
})

const { showMessage } = useMessage()
const userStore = useUserStore()

const poll = ref(null)
const dialog = ref(false)
const creating = ref(false)
const draft = ref(defaultPollSetting())
const composer = ref(null)

/** 稿件作者或管理员可发起（后端还有一次同样的校验），一个稿件一个投票 */
const canCreate = computed(
  () =>
    !poll.value &&
    userStore.isLogin &&
    (userStore.hasPermission('content:manage:any') ||
      (Number(props.authorId) > 0 &&
        Number(userStore.userData?.id) === Number(props.authorId)))
)

async function load() {
  const id = Number(props.articleId)
  if (!id) return
  try {
    const json = await http.get(`/poll/article/${id}`)
    poll.value = json?.status === 200 ? json.data || null : null
  } catch (e) {
    // 接口异常时不挡住稿件页其它内容
    console.error('[ArticlePoll] 加载投票失败:', e?.message || e)
    poll.value = null
  }
}

watch(() => props.articleId, load, { immediate: true })

function openDialog() {
  draft.value = defaultPollSetting()
  dialog.value = true
}

async function create() {
  const setting = composer.value?.validate()
  if (!setting) return
  creating.value = true
  try {
    const json = await http.post('/poll/article', {
      articleId: Number(props.articleId),
      ...setting,
    })
    if (json.status === 200 && json.data) {
      dialog.value = false
      poll.value = json.data
      showMessage('投票已发起', 'success')
    } else {
      showMessage(json.message || '发起投票失败', 'error')
    }
  } catch (e) {
    showMessage(e?.message || '发起投票失败', 'error')
  } finally {
    creating.value = false
  }
}
</script>
