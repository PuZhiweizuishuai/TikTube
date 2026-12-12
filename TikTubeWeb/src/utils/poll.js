/**
 * 投票配置与展示的共享规则层。
 * 发起对话框（评论/稿件）与文本投稿页的投票设置使用同一套默认值、校验与日期换算，
 * 避免三处各写一份导致前后端口径不一致。
 */

const pad = (n) => String(n).padStart(2, '0')

/** 新建投票的默认配置 */
export function defaultPollSetting() {
  return {
    question: '',
    options: ['', ''],
    selectionMode: 0, // 0 单选，1 多选
    maxChoices: 2,
    endTime: 0, // 毫秒时间戳，0 表示不限
    resultVisibility: 0, // 0 直接可见，1 投票后可见
  }
}

/** datetime-local 输入值 → 毫秒时间戳（按浏览器本地时区解析） */
export function endTimeMillis(localValue) {
  if (!localValue) return 0
  const value = new Date(localValue).getTime()
  return Number.isFinite(value) ? value : 0
}

/** 毫秒时间戳 → datetime-local 输入值 */
export function localInputFromMillis(ms) {
  if (!ms) return ''
  const d = new Date(ms)
  if (Number.isNaN(d.getTime())) return ''
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}T${pad(d.getHours())}:${pad(d.getMinutes())}`
}

/** 截止时间展示文案 */
export function formatDeadline(ms) {
  if (!ms) return '不限时间'
  const d = new Date(ms)
  if (Number.isNaN(d.getTime())) return '不限时间'
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())} ${pad(d.getHours())}:${pad(d.getMinutes())} 截止`
}

/**
 * 校验并归一化投票配置，返回可直接提交给后端的 payload。
 * @returns {{ok:boolean, message:string, setting:object}}
 */
export function normalizePollSetting(source) {
  const src = source || {}
  const question = String(src.question || '').trim()
  const filled = (Array.isArray(src.options) ? src.options : [])
    .map((o) => String(o || '').trim())
    .filter(Boolean)
  const options = [...new Set(filled)]
  const selectionMode = Number(src.selectionMode) === 1 ? 1 : 0
  const maxChoices =
    selectionMode === 0
      ? 1
      : Math.max(1, Math.min(Number(src.maxChoices) || 2, options.length || 2))
  const endTime = Number(src.endTime) || 0
  const resultVisibility = Number(src.resultVisibility) === 1 ? 1 : 0

  let message = ''
  if (!question) message = '请填写投票问题'
  else if (question.length > 100) message = '投票问题不能超过 100 个字符'
  else if (options.length < 2) message = '至少需要 2 个选项'
  else if (options.length > 8) message = '最多 8 个选项'
  else if (options.length !== filled.length) message = '选项内容不能重复'
  else if (options.some((o) => o.length > 50)) message = '单个选项不能超过 50 个字符'
  else if (endTime > 0 && endTime <= Date.now()) message = '截止时间必须晚于当前时间'

  return {
    ok: !message,
    message,
    setting: { question, options, selectionMode, maxChoices, endTime, resultVisibility },
  }
}

/** 投票卡片顶部的类型标签 */
export function pollModeText(poll) {
  if (!poll) return ''
  return Number(poll.selectionMode) === 1
    ? `多选 · 最多选 ${poll.maxChoices || 1} 项`
    : '单选'
}
