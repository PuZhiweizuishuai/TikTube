<!--
  评论投票卡片
  挂在评论上：有投票时展示选项与结果；自己的一级评论还没有投票时可以发起。
  投票一人一票，后端唯一索引兜底，重复投会返回错误。
-->
<template>
  <div v-if="poll || canCreate" class="comment-poll mt-2">
    <!-- 已有投票 -->
    <v-card v-if="poll" variant="tonal" color="primary" class="rounded-lg">
      <v-card-text class="py-2 px-3">
        <div class="d-flex align-center mb-2">
          <v-icon size="18" class="me-2">mdi-poll</v-icon>
          <span class="text-body-2 font-weight-medium">{{ poll.question }}</span>
          <v-spacer />
          <span class="text-caption text-medium-emphasis">{{ poll.totalVotes }} 人参与</span>
        </div>

        <div
          v-for="option in poll.options"
          :key="option.id"
          class="poll-option mb-2"
        >
          <!-- 已投票或已结束：展示结果 -->
          <template v-if="showResult">
            <div class="poll-option__track">
              <div class="poll-option__bar" :style="{ width: option.percent + '%' }"></div>
              <div class="poll-option__label">
                <span class="text-body-2">
                  <v-icon
                    v-if="poll.votedOptionId === option.id"
                    size="14"
                    color="primary"
                    class="me-1"
                  >mdi-check-circle</v-icon>
                  {{ option.content }}
                </span>
                <span class="text-caption text-medium-emphasis">
                  {{ option.count }} 票 · {{ option.percent }}%
                </span>
              </div>
            </div>
          </template>
          <!-- 未投票：可点击选项 -->
          <template v-else>
            <v-btn
              block
              variant="outlined"
              size="small"
              class="justify-start"
              :loading="voting === option.id"
              @click="vote(option.id)"
            >
              {{ option.content }}
            </v-btn>
          </template>
        </div>

        <div class="text-caption text-medium-emphasis">
          <template v-if="poll.status !== 0">投票已结束</template>
          <template v-else-if="!poll.votedOptionId">点击选项参与投票</template>
          <template v-else>你已投票</template>
        </div>
      </v-card-text>
    </v-card>

    <!-- 发起投票（只能在自己的一级评论上发起，且仅一个） -->
    <v-btn
      v-else
      size="x-small"
      variant="text"
      prepend-icon="mdi-poll"
      class="px-1"
      @click="dialog = true"
    >
      发起投票
    </v-btn>

    <v-dialog v-model="dialog" max-width="520">
      <v-card>
        <v-card-title class="text-subtitle-1">发起投票</v-card-title>
        <v-card-text>
          <v-text-field
            v-model="question"
            label="投票问题"
            counter="100"
            maxlength="100"
            placeholder="例如：你最喜欢哪一段？"
          />
          <div
            v-for="(opt, index) in options"
            :key="index"
            class="d-flex align-center ga-2 mt-2"
          >
            <v-text-field
              v-model="options[index]"
              :label="`选项 ${index + 1}`"
              maxlength="50"
              counter="50"
              hide-details
            />
            <v-btn
              v-if="options.length > 2"
              icon="mdi-close"
              size="small"
              variant="text"
              @click="options.splice(index, 1)"
            />
          </div>
          <v-btn
            v-if="options.length < 8"
            size="small"
            variant="text"
            prepend-icon="mdi-plus"
            class="mt-2"
            @click="options.push('')"
          >
            添加选项
          </v-btn>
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
import { useUserStore } from '@/stores/userStore'
import { useMessage } from '@/composables/useMessage'

const props = defineProps({
  /** 一级评论（含可选的 poll 字段） */
  comment: {
    type: Object,
    default: null,
  },
})

const emit = defineEmits(['refresh'])

const { showMessage } = useMessage()
const userStore = useUserStore()

// 本地副本：投票后用后端返回的最新视图覆盖（不直接改 props，避免 no-mutating-props）
const localPoll = ref(props.comment?.poll || null)
watch(
  () => props.comment?.poll,
  (value) => {
    localPoll.value = value || null
  }
)

const poll = computed(() => localPoll.value)
/** 展示结果：已投票或投票已结束 */
const showResult = computed(
  () => !!poll.value && (poll.value.status !== 0 || !!poll.value.votedOptionId)
)
/** 只能在自己的一级评论上发起投票 */
const canCreate = computed(
  () =>
    !poll.value &&
    userStore.isLogin &&
    props.comment?.type === 1 &&
    props.comment?.userId === userStore.userData?.id
)

const voting = ref(null)
const dialog = ref(false)
const creating = ref(false)
const question = ref('')
const options = ref(['', ''])

async function vote(optionId) {
  if (!poll.value || voting.value) return
  voting.value = optionId
  try {
    const json = await http.post('/poll/vote', {
      id: poll.value.id,
      votedOptionId: optionId,
    })
    if (json.status === 200 && json.data) {
      // 用后端返回的最新视图覆盖本地，票数与百分比都在后端算好
      localPoll.value = json.data
    } else {
      showMessage(json.message || '投票失败', 'error')
    }
  } catch (e) {
    showMessage(e?.message || '投票失败', 'error')
  } finally {
    voting.value = null
  }
}

async function create() {
  const q = question.value.trim()
  const opts = options.value.map((o) => (o || '').trim()).filter(Boolean)
  if (!q) {
    showMessage('请填写投票问题', 'warning')
    return
  }
  if (opts.length < 2) {
    showMessage('至少需要 2 个选项', 'warning')
    return
  }
  creating.value = true
  try {
    const json = await http.post('/poll', {
      commentId: props.comment.id,
      question: q,
      options: opts,
    })
    if (json.status === 200 && json.data) {
      dialog.value = false
      question.value = ''
      options.value = ['', '']
      emit('refresh')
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

<style scoped>
.poll-option__track {
  position: relative;
  border-radius: 8px;
  background-color: rgba(var(--v-theme-on-surface), 0.06);
  overflow: hidden;
  min-height: 34px;
  display: flex;
  align-items: center;
}
.poll-option__bar {
  position: absolute;
  inset: 0 auto 0 0;
  background-color: rgba(var(--v-theme-primary), 0.18);
  transition: width 0.3s ease;
}
.poll-option__label {
  position: relative;
  z-index: 1;
  width: 100%;
  display: flex;
  align-items: center;
  justify-content: space-between;
  padding: 0 10px;
}
</style>
