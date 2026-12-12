/**
 * @用户（@提及）的前端规则层，与后端 utils/MentionUtil.java 保持同一套约定。
 *
 * 正文里的 @用户名 中，用户名由中英文/数字/下划线/连字符组成，长度 2~30；
 * 含空格或标点的用户名无法安全切分，不参与 @（候选列表也不返回）。
 * 前置字符判断用来排除 a@b.com 这类邮箱片段。
 *
 * 渲染策略：先批量把「用户名 → 用户」解析出来（带缓存 + 微批合并），
 * 只有真正存在的用户才包成 /user/{id} 链接，随手写的 @ 保持纯文本。
 */
import http from '@/api/index'

const NAME_SOURCE = '[\\p{L}\\p{N}_-]{2,30}'

/** 单个用户名是否可被 @（与后端一致） */
export const MENTION_NAME_RE = new RegExp(`^${NAME_SOURCE}$`, 'u')

/** 正文中的提及：$1 前置字符，$2 用户名 */
const LINK_RE = new RegExp(`(^|[^\\p{L}\\p{N}_@-])@(${NAME_SOURCE})`, 'gu')

/** 光标前同一段落里的触发片段：@ 后面跟 0~30 个用户名字符 */
const TRIGGER_RE = new RegExp(`(?:^|[^\\p{L}\\p{N}_@-])@([\\p{L}\\p{N}_-]{0,30})$`, 'u')

/** @是否出现在光标所在行末尾；返回已输入的用户名前缀 */
export function mentionQuery(textBeforeCaret) {
  const text = String(textBeforeCaret || '')
  const line = text.slice(text.lastIndexOf('\n') + 1)
  const match = line.match(TRIGGER_RE)
  return match ? { query: match[1] } : null
}

/** 用户名是否以已输入前缀开头（区分大小写，保证补写剩余部分不会拼错） */
export function isExactPrefix(name, query) {
  return !query || String(name || '').startsWith(query)
}

/** 用户名去掉已输入前缀后的剩余部分 */
export function mentionRemainder(name, query) {
  if (!query) return name
  const value = String(name || '')
  return value.toLowerCase().startsWith(String(query).toLowerCase())
    ? value.slice(query.length)
    : value
}

/** 收集正文里所有被 @ 的用户名（去重） */
export function collectMentionNames(text) {
  const source = String(text || '')
  if (!source.includes('@')) return []
  const names = new Set()
  for (const match of source.matchAll(new RegExp(LINK_RE.source, 'gu'))) {
    names.add(match[2])
  }
  return [...names]
}

// ---------------------------------------------------------------------------
// 用户名 → 用户 解析（缓存 + 微批合并，多个评论卡片同一帧渲染只发一次请求）
// ---------------------------------------------------------------------------

/** key: 小写用户名；value: 用户对象，null 表示确认不存在 */
const userCache = new Map()
let queue = new Map()
let waiters = []
let timer = 0

const cacheKey = (name) => String(name || '').toLowerCase()

export function cachedMentionUser(name) {
  return userCache.get(cacheKey(name)) || null
}

export function resolveMentionUsers(names) {
  let added = false
  for (const raw of names) {
    const name = String(raw || '')
    const key = cacheKey(name)
    if (!name || userCache.has(key) || queue.has(key)) continue
    queue.set(key, name)
    added = true
  }
  if (!added) return Promise.resolve()
  const promise = new Promise((resolve) => waiters.push(resolve))
  if (!timer) timer = setTimeout(flushMentionQueue, 30)
  return promise
}

async function flushMentionQueue() {
  timer = 0
  const entries = [...queue.entries()]
  queue = new Map()
  const pending = waiters
  waiters = []
  let found = []
  let ok = false
  try {
    const json = await http.get('/mentions/resolve', { names: entries.map(([, n]) => n).join(',') })
    found = Array.isArray(json?.data) ? json.data : []
    ok = true
  } catch {
    // 网络失败不写缓存，下次渲染会重试
  }
  const byName = new Map()
  for (const user of found) byName.set(cacheKey(user.username), user)
  for (const [key] of entries) {
    const user = byName.get(key)
    if (user) userCache.set(key, user)
    else if (ok) userCache.set(key, null)
  }
  pending.forEach((resolve) => resolve())
}

/**
 * 把正文里的 @用户名 渲染成指向用户主页的 markdown 链接。
 * 解析是异步的，调用方拿到结果后再交给 Markdown 渲染组件。
 */
export async function buildMentionMarkdown(text) {
  const source = String(text || '')
  const names = collectMentionNames(source)
  if (!names.length) return source
  await resolveMentionUsers(names)
  const byName = new Map()
  for (const name of names) {
    const user = cachedMentionUser(name)
    if (user?.id) byName.set(cacheKey(name), user)
  }
  if (!byName.size) return source
  return source.replace(new RegExp(LINK_RE.source, 'gu'), (match, prefix, name) => {
    const user = byName.get(cacheKey(name))
    return user ? `${prefix}[@${name}](/user/${user.id})` : match
  })
}
