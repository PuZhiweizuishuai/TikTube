/**
 * 投稿表单草稿（表单元数据层）
 *
 * 分层设计（见 docs/项目分析与改进方案.md 第三节）：
 *   localStorage
 *   ├── tiktube:draft:{userId}:article:{draftId}:meta   ← 本模块（表单字段 + 段落结构）
 *   ├── tiktube:draft:{userId}:article:{draftId}:seg:{uid} ← Vditor cache（段落正文）
 *   └── tiktube:draft:{userId}:video:{draftId}:meta     ← 视频投稿表单
 *
 * 正文交给 Vditor 自带 cache（每次输入即写、自带防抖），这里只负责：
 *   - 表单字段（标题/简介/分区/标签/封面）
 *   - 段落数量、类型、排序、稳定 uid（缓存 key 用 uid 而不是 index，
 *     段落删除/重排后 key 不会错位）
 *
 * 安全：加密段落**只存 type 不存 password**，恢复后要求用户重新输入。
 * 草稿带 version + updatedAt，schema 不符或超过 30 天直接丢弃。
 */
import { readJSON, writeJSON, removeKey, removeKeysByPrefix } from '@/utils/storage'
import { useUserStore } from '@/stores/userStore'

/** 草稿结构版本，字段变更时 +1，旧版本读到即弃 */
const DRAFT_VERSION = 1
/** 草稿有效期：30 天 */
const DRAFT_MAX_AGE_MS = 30 * 24 * 60 * 60 * 1000

function currentUserId() {
  try {
    const store = useUserStore()
    return (store.userData && store.userData.id) || 0
  } catch {
    // Pinia 未激活（理论不该发生）时不写草稿，避免串号
    return 0
  }
}

/** meta 草稿 key：tiktube:draft:{userId}:{kind}:{draftId}:meta */
export function draftMetaKey(kind, draftId, userId = currentUserId()) {
  return `tiktube:draft:${userId}:${kind}:${draftId}:meta`
}

/**
 * 段落正文的 Vditor cache key。
 * 用稳定 uid 而非 index：段落删除后 index 会重排，key 会串内容。
 */
export function draftSegKey(draftId, uid, userId = currentUserId()) {
  return `tiktube:draft:${userId}:article:${draftId}:seg:${uid}`
}

/** 生成段落稳定 uid（同一草稿生命周期内不变） */
export function newSegmentUid() {
  return `${Date.now().toString(36)}-${Math.random().toString(36).slice(2, 8)}`
}

/**
 * 读取草稿。无草稿 / 版本不符 / 超过 30 天 / 结构非法 → 返回 null（并清理）。
 *
 * @param {'article'|'video'} kind
 * @param {string} draftId 新建态固定 'new'，编辑态用稿件 id（编辑态一般不读草稿）
 * @returns {object|null} 含 updatedAt 的草稿数据
 */
export function loadDraft(kind, draftId = 'new') {
  const key = draftMetaKey(kind, draftId)
  const raw = readJSON(key, null)
  if (!raw || typeof raw !== 'object' || Array.isArray(raw)) return null

  if (raw.version !== DRAFT_VERSION || typeof raw.updatedAt !== 'number') {
    removeKey(key)
    return null
  }
  if (Date.now() - raw.updatedAt > DRAFT_MAX_AGE_MS) {
    clearDraft(kind, draftId)
    return null
  }
  return raw
}

/**
 * 保存草稿（整体覆盖）。
 * data 中不要放密码；segments 只存 {uid, type, sort}。
 * 内部自动补 version / updatedAt。
 */
export function saveDraft(kind, draftId, data) {
  const key = draftMetaKey(kind, draftId)
  const payload = {
    ...data,
    version: DRAFT_VERSION,
    updatedAt: Date.now(),
  }
  if (Array.isArray(payload.segments)) {
    // 双保险：即便调用方误传，也绝不把密码落盘
    payload.segments = payload.segments.map((seg) => ({
      uid: seg.uid,
      type: seg.type,
      sort: seg.sort,
    }))
  }
  writeJSON(key, payload)
  return payload
}

/**
 * 清空草稿：meta + 该草稿的所有段落正文缓存。
 * 段落 uid 从 meta 里取；读不到 meta 时按前缀兜底扫一遍。
 */
export function clearDraft(kind, draftId = 'new') {
  const userId = currentUserId()
  const metaKey = draftMetaKey(kind, draftId, userId)
  const meta = readJSON(metaKey, null)
  if (meta && Array.isArray(meta.segments)) {
    meta.segments.forEach((seg) => {
      if (seg && seg.uid) removeKey(draftSegKey(draftId, seg.uid, userId))
    })
  } else {
    // meta 丢了但正文缓存还在（如中途清过 meta）：按前缀兜底
    removeKeysByPrefix(`tiktube:draft:${userId}:${kind}:${draftId}:seg:`)
  }
  removeKey(metaKey)
}

/** 登出时清掉该用户全部草稿（meta + 正文缓存） */
export function clearAllDraftsOfUser(userId) {
  if (!userId) return
  removeKeysByPrefix(`tiktube:draft:${userId}:`)
}

export default { loadDraft, saveDraft, clearDraft, draftMetaKey, draftSegKey, newSegmentUid }
