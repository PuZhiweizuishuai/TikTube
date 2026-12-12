<!--
  投票展示卡片：评论投票与稿件投票共用。
  展示规则（showResults / canVote / voted / status）全部由服务端给出，前端不做权限判断：
  「投票后可见」的票数在服务端就已清零，这里只是不画进度条。
-->
<template>
  <v-card variant="tonal" color="primary" rounded="lg">
    <v-card-text class="py-3 px-4">
      <div class="d-flex align-center flex-wrap ga-2 mb-3">
        <v-icon size="20" class="me-1">mdi-poll</v-icon>
        <span class="text-subtitle-2 font-weight-medium">{{ poll.question }}</span>
        <v-chip size="x-small" variant="outlined">{{ pollModeText(poll) }}</v-chip>
        <v-spacer />
        <span class="text-caption text-medium-emphasis">
          {{ poll.showResults ? `${poll.totalVotes} 人参与` : '结果投票后可见' }}
        </span>
      </div>

      <!--
        选项始终是同一块：结果条叠在内部，是否可点由服务端给的 canVote 决定。
        这样「结果直接可见 + 当前用户还没投」时既能看到占比，也能正常投票，
        不会因为先命中结果分支就没有投票入口。
      -->
      <div
        v-for="option in poll.options || []"
        :key="option.id"
        class="poll-option mb-2"
        :class="{
          'poll-option--clickable': poll.canVote,
          'poll-option--selected': isSelected(option.id),
          'poll-option--busy': pending === option.id,
        }"
        :role="poll.canVote ? 'button' : undefined"
        :tabindex="poll.canVote ? 0 : undefined"
        @click="poll.canVote && choose(option)"
        @keydown.enter.prevent="poll.canVote && choose(option)"
      >
        <div class="poll-option__track">
          <div
            v-if="poll.showResults"
            class="poll-option__bar"
            :style="{ width: `${option.percent}%` }"
          />
          <div class="poll-option__label">
            <span class="text-body-2">
              <v-icon
                v-if="multiple && poll.canVote"
                :icon="isSelected(option.id) ? 'mdi-checkbox-marked' : 'mdi-checkbox-blank-outline'"
                size="15"
                class="me-1"
              />
              <v-icon
                v-else-if="myChoices.has(Number(option.id))"
                size="14"
                color="primary"
                class="me-1"
              >mdi-check-circle</v-icon>
              {{ option.content }}
            </span>
            <span v-if="poll.showResults" class="text-caption text-medium-emphasis">
              {{ option.count }} 票 · {{ option.percent }}%
            </span>
          </div>
        </div>
      </div>

      <div class="d-flex align-center flex-wrap ga-2 mt-2">
        <v-btn
          v-if="multiple && poll.canVote"
          color="primary"
          size="small"
          :disabled="!selected.length"
          :loading="submitting"
          @click="submit(selected)"
        >
          提交投票<span v-if="selected.length">（已选 {{ selected.length }} 项）</span>
        </v-btn>
        <v-btn
          v-if="!isLoggedIn && !poll.voted && poll.status === 0"
          size="small"
          variant="text"
          prepend-icon="mdi-login"
          @click="goLogin"
        >
          登录后参与投票
        </v-btn>
        <span class="text-caption text-medium-emphasis">{{ statusText }}</span>
        <v-spacer />
        <span class="text-caption text-medium-emphasis">{{ formatDeadline(poll.endTime) }}</span>
      </div>
    </v-card-text>
  </v-card>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import { useRoute, useRouter } from 'vue-router'
import http from '@/api/index'
import { useUserStore } from '@/stores/userStore'
import { useMessage } from '@/composables/useMessage'
import { formatDeadline, pollModeText } from '@/utils/poll'

const props = defineProps({
  poll: { type: Object, required: true },
})
const emit = defineEmits(['voted'])

const router = useRouter()
const route = useRoute()
const userStore = useUserStore()
const { showMessage } = useMessage()

const selected = ref([])
const submitting = ref(false)
const pending = ref(null)

const multiple = computed(() => Number(props.poll?.selectionMode) === 1)
const isLoggedIn = computed(() => userStore.isLogin)
const myChoices = computed(
  () => new Set((props.poll?.myOptionIds || []).map(Number))
)
const maxChoices = computed(() => Math.max(1, Number(props.poll?.maxChoices) || 1))

const statusText = computed(() => {
  const poll = props.poll
  if (poll.status !== 0) return '投票已结束'
  if (!isLoggedIn.value) return '登录后即可参与，一人一票'
  if (poll.voted) return '你已投票，感谢参与'
  if (!poll.canVote) return '当前不可投票'
  return multiple.value ? `请选择 1~${maxChoices.value} 项` : '点击选项参与投票，一人一票'
})

// 切换投票（例如刷新后）清空本地勾选，避免残留上一次的选择
watch(() => props.poll?.id, () => { selected.value = [] })

function isSelected(optionId) {
  return selected.value.includes(Number(optionId))
}

function choose(option) {
  if (!props.poll.canVote || submitting.value) return
  const id = Number(option.id)
  if (!multiple.value) {
    submit([id])
    return
  }
  if (isSelected(id)) {
    selected.value = selected.value.filter((item) => item !== id)
    return
  }
  if (selected.value.length >= maxChoices.value) {
    showMessage(`最多只能选择 ${maxChoices.value} 项`, 'warning')
    return
  }
  selected.value = [...selected.value, id]
}

async function submit(optionIds) {
  if (!optionIds?.length || submitting.value) return
  if (!multiple.value) pending.value = optionIds[0]
  submitting.value = true
  try {
    const json = await http.post('/poll/vote', { id: props.poll.id, optionIds })
    if (json.status === 200 && json.data) {
      selected.value = []
      emit('voted', json.data)
      showMessage('投票成功', 'success')
    } else {
      showMessage(json.message || '投票失败', 'error')
    }
  } catch (e) {
    showMessage(e?.message || '投票失败', 'error')
  } finally {
    submitting.value = false
    pending.value = null
  }
}

function goLogin() {
  router.push({ path: '/login', query: { redirect: route.fullPath } })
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
.poll-option--clickable {
  cursor: pointer;
}
.poll-option--clickable:hover .poll-option__track {
  background-color: rgba(var(--v-theme-primary), 0.1);
}
.poll-option--selected .poll-option__track {
  outline: 1px solid rgb(var(--v-theme-primary));
}
.poll-option--busy {
  opacity: 0.6;
  pointer-events: none;
}
</style>
