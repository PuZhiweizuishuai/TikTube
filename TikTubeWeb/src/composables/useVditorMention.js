import { useMentionSuggest } from './useMentionSuggest'
import { isExactPrefix, mentionQuery, mentionRemainder } from '@/utils/mentions'

/**
 * 把 @用户 联想接到 Vditor（IR 编辑区）上。
 *
 * Vditor 没有暴露光标位置 API，所以沿用 Community 的做法：
 * 从 window.getSelection() 取光标所在块，算出「光标前文本」判断是否有 @ 前缀，
 * 选中候选人时用 insertValue / execCommand 补写用户名剩余部分。
 *
 * 两个评论编辑器（一级 VditorComponents、二级 VditorComment）共用这一份逻辑。
 *
 * @param {object}   options
 * @param {Function} options.getHolder 返回编辑器外层 DOM（含 contenteditable）
 * @param {Function} options.getEditor 返回 Vditor 实例
 * @param {Function} [options.onInsert] 插入后回调，用来把最新正文同步给父组件
 * @param {Function} [options.isAllowed] 是否允许使用 @ 联想；未登录时返回 false，
 *                                      输入框完全不弹候选、也不请求 suggest 接口
 */
export function useVditorMention({ getHolder, getEditor, onInsert, isAllowed = () => true }) {
  const suggest = useMentionSuggest()
  let mentionRoot = null
  let holderEl = null
  let bound = false

  function allow() {
    try {
      return !!isAllowed()
    } catch {
      return false
    }
  }

  /** 代码块里的 @ 不做提及；IR 根节点本身是 <pre class="vditor-reset">，不算代码块 */
  function inCodeBlock(node) {
    const el = node?.nodeType === Node.TEXT_NODE ? node.parentElement : node
    const code = el?.closest?.('pre, code')
    if (!code) return false
    return !code.classList?.contains('vditor-reset')
  }

  /** 光标所在的块级容器，读「光标前文本」时只回溯到这一块，避免跨段拼接 */
  function blockOf(node, root) {
    let current = node?.nodeType === Node.TEXT_NODE ? node.parentNode : node
    while (current && current.parentNode && current.parentNode !== root) {
      current = current.parentNode
    }
    return current || root
  }

  function caretContext() {
    const sel = window.getSelection()
    if (!sel || !sel.rangeCount || !mentionRoot) return null
    const range = sel.getRangeAt(0)
    if (!range.collapsed || !mentionRoot.contains(range.startContainer)) return null
    if (inCodeBlock(range.startContainer)) return null
    const block = blockOf(range.startContainer, mentionRoot)
    const pre = document.createRange()
    pre.selectNodeContents(block)
    pre.setEnd(range.startContainer, range.startOffset)
    return { text: pre.toString(), range, block }
  }

  function syncMention() {
    // 未登录用户不触发联想：既不弹浮层，也不打 /mentions/suggest，
    // 从源头减少这个「按前缀扫用户表」接口被匿名滥用的面
    if (!allow()) {
      suggest.close()
      return
    }
    if (!mentionRoot) return
    const ctx = caretContext()
    if (!ctx) {
      suggest.close()
      return
    }
    const trigger = mentionQuery(ctx.text)
    if (!trigger) {
      suggest.close()
      return
    }
    const rect = ctx.range.getBoundingClientRect()
    const box = rect && (rect.height || rect.width) ? rect : ctx.block.getBoundingClientRect()
    suggest.request(trigger.query, { left: box.left, top: box.top, bottom: box.bottom })
  }

  /** 把光标前 length 个字符整体替换（大小写不一致时补写会拼错，只能整体替换） */
  function replaceBackward(length, text) {
    const sel = window.getSelection()
    if (!sel || !sel.rangeCount || length <= 0) return false
    const range = sel.getRangeAt(0)
    const node = range.startContainer
    if (!range.collapsed || node.nodeType !== Node.TEXT_NODE || range.startOffset < length) {
      return false
    }
    const target = document.createRange()
    target.setStart(node, range.startOffset - length)
    target.setEnd(node, range.startOffset)
    sel.removeAllRanges()
    sel.addRange(target)
    return document.execCommand('insertText', false, text)
  }

  function insertMention(user) {
    if (!user?.username) return
    const typed = suggest.query.value
    const exact = isExactPrefix(user.username, typed)
    const text = exact ? `${mentionRemainder(user.username, typed)} ` : `${user.username} `
    const replaced = exact ? false : replaceBackward(typed.length, text)
    const editor = getEditor()
    if (!replaced) editor?.insertValue?.(text, true)
    suggest.close()
    editor?.focus?.()
    if (typeof onInsert === 'function') onInsert(editor?.getValue?.() ?? '')
  }

  function onKeydown(event) {
    if (!allow() || !suggest.open.value) return
    const action = suggest.handleKey(event)
    if (!action) return
    // 拦截 Enter/Tab/上下键/Esc，避免 Vditor 自己换行或移动光标
    event.preventDefault()
    event.stopPropagation()
    if (action === 'pick') insertMention(suggest.current())
    if (action === 'close') suggest.close()
  }

  function onDocumentPointer(event) {
    if (!suggest.open.value) return
    if (event.target?.closest?.('.mention-panel')) return
    suggest.close()
  }

  function pickMention(index) {
    insertMention(suggest.items.value[index])
  }

  /** Vditor 初始化完成（after 回调）后调用 */
  function bind() {
    holderEl = getHolder?.()
    if (!holderEl || bound) return
    mentionRoot =
      holderEl.querySelector('.vditor-ir .vditor-reset[contenteditable="true"]') ||
      holderEl.querySelector('[contenteditable="true"]')
    if (!mentionRoot) return
    mentionRoot.addEventListener('input', syncMention)
    mentionRoot.addEventListener('compositionend', syncMention)
    holderEl.addEventListener('keydown', onKeydown, true)
    document.addEventListener('mousedown', onDocumentPointer, true)
    bound = true
  }

  function unbind() {
    mentionRoot?.removeEventListener('input', syncMention)
    mentionRoot?.removeEventListener('compositionend', syncMention)
    holderEl?.removeEventListener('keydown', onKeydown, true)
    document.removeEventListener('mousedown', onDocumentPointer, true)
    mentionRoot = null
    holderEl = null
    bound = false
    suggest.close()
  }

  return {
    mentionOpen: suggest.open,
    mentionItems: suggest.items,
    mentionActive: suggest.active,
    mentionPosition: suggest.position,
    mentionLoading: suggest.loading,
    bindMention: bind,
    unbindMention: unbind,
    pickMention,
    setMentionActive: suggest.setActive,
  }
}
