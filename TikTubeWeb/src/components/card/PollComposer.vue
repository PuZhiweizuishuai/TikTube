<!--
  投票配置编辑器：评论/稿件发起对话框、文本投稿页共用。
  只负责表单与校验，不负责提交；父组件通过 ref.validate() 拿到可直接提交的 payload。
-->
<template>
  <div class="poll-composer">
    <v-text-field
      v-model="model.question"
      label="投票问题"
      placeholder="例如：你最喜欢本期的哪一段？"
      counter="100"
      maxlength="100"
      density="comfortable"
      hide-details="auto"
    />

    <div class="text-caption text-medium-emphasis mt-3 mb-1">选项（2~8 个，内容不可重复）</div>
    <div
      v-for="(_, index) in model.options"
      :key="index"
      class="d-flex align-center ga-2 mb-2"
    >
      <v-text-field
        v-model="model.options[index]"
        :label="`选项 ${index + 1}`"
        maxlength="50"
        counter="50"
        density="comfortable"
        hide-details
      />
      <v-btn
        v-if="model.options.length > 2"
        icon="mdi-close"
        size="small"
        variant="text"
        :aria-label="`删除选项 ${index + 1}`"
        @click="removeOption(index)"
      />
    </div>
    <v-btn
      v-if="model.options.length < 8"
      size="small"
      variant="text"
      prepend-icon="mdi-plus"
      class="mt-1"
      @click="model.options.push('')"
    >
      添加选项
    </v-btn>

    <div class="d-flex ga-3 flex-wrap mt-4">
      <v-select
        v-model="model.selectionMode"
        :items="modeItems"
        label="投票方式"
        density="comfortable"
        hide-details
        style="min-width: 160px"
      />
      <v-select
        v-if="Number(model.selectionMode) === 1"
        v-model="model.maxChoices"
        :items="maxChoiceItems"
        label="最多可选"
        density="comfortable"
        hide-details
        style="min-width: 140px"
      />
      <v-select
        v-model="model.resultVisibility"
        :items="visibilityItems"
        label="结果可见性"
        density="comfortable"
        hide-details
        style="min-width: 190px"
      />
    </div>

    <div class="d-flex align-center ga-3 flex-wrap mt-3">
      <v-switch
        v-model="deadlineEnabled"
        label="设置截止时间"
        color="primary"
        density="compact"
        hide-details
        class="flex-shrink-0"
      />
      <v-text-field
        v-if="deadlineEnabled"
        v-model="deadlineLocal"
        type="datetime-local"
        label="截止时间"
        density="comfortable"
        hide-details
        style="min-width: 220px"
      />
      <span v-else class="text-caption text-medium-emphasis">不设置则长期开放</span>
    </div>

    <div v-if="showErrors && errorMessage" class="text-caption text-error mt-2">
      {{ errorMessage }}
    </div>
  </div>
</template>

<script setup>
import { computed, ref, watch } from 'vue'
import {
  endTimeMillis,
  localInputFromMillis,
  normalizePollSetting,
} from '@/utils/poll'

const model = defineModel({ type: Object, required: true })
const emit = defineEmits(['update:valid'])

const modeItems = [
  { title: '单项选择', value: 0 },
  { title: '多项选择', value: 1 },
]
const visibilityItems = [
  { title: '所有人可直接查看结果', value: 0 },
  { title: '投票后才可查看结果', value: 1 },
]

const showErrors = ref(false)
const deadlineEnabled = ref(!!model.value.endTime)
const deadlineLocal = ref(localInputFromMillis(model.value.endTime))

const checked = computed(() => normalizePollSetting(model.value))
const errorMessage = computed(() => checked.value.message)

const maxChoiceItems = computed(() => {
  const count = Math.max(2, (model.value.options || []).filter((o) => String(o || '').trim()).length)
  return Array.from({ length: Math.min(count, 8) }, (_, i) => ({ title: `${i + 1} 项`, value: i + 1 }))
})

watch(checked, (value) => emit('update:valid', value.ok), { immediate: true })
watch(deadlineEnabled, (enabled) => {
  if (!enabled) {
    deadlineLocal.value = ''
    model.value.endTime = 0
  }
})
watch(deadlineLocal, (value) => {
  model.value.endTime = endTimeMillis(value)
})

function removeOption(index) {
  model.value.options.splice(index, 1)
  // 选项减少后，最多可选数不能还停在更大的值上
  const max = Math.max(1, maxChoiceItems.value.length)
  if (Number(model.value.maxChoices) > max) model.value.maxChoices = max
}

/** 父组件提交前调用：显示校验提示并返回归一化 payload */
function validate() {
  showErrors.value = true
  const result = checked.value
  return result.ok ? result.setting : null
}

defineExpose({ validate })
</script>
