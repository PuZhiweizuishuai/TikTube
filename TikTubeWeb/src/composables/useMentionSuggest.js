import { ref } from 'vue'
import http from '@/api/index'

/**
 * @提及 联想的状态机：只负责「候选列表 + 高亮项 + 位置」，不关心编辑器类型。
 * 交互与 Community 一致：打 @ 立刻拉一次热门用户，继续输入按前缀防抖过滤；
 * 上下键移动、Enter/Tab 选中、Esc 关闭；请求带序号，慢响应不会覆盖新一轮结果。
 */
export function useMentionSuggest() {
  const open = ref(false)
  const loading = ref(false)
  const items = ref([])
  const active = ref(0)
  /** 当前已输入的前缀，插入时用它算「用户名剩余部分」 */
  const query = ref('')
  const position = ref({ left: 0, top: 0, bottom: 0 })

  let timer = 0
  let requestId = 0

  function close() {
    if (timer) {
      clearTimeout(timer)
      timer = 0
    }
    requestId += 1
    open.value = false
    items.value = []
    active.value = 0
    query.value = ''
  }

  function request(keyword, anchor) {
    query.value = keyword || ''
    if (anchor) position.value = anchor
    const current = ++requestId
    if (timer) clearTimeout(timer)
    timer = setTimeout(() => {
      timer = 0
      load(query.value, current)
    }, keyword ? 150 : 0)
  }

  async function load(keyword, current) {
    loading.value = true
    try {
      const json = await http.get('/mentions/suggest', { keyword })
      if (current !== requestId) return
      items.value = Array.isArray(json?.data) ? json.data : []
      active.value = 0
      // 没候选也展开，用户才知道 @ 功能在生效
      open.value = true
    } catch {
      if (current !== requestId) return
      items.value = []
      open.value = false
    } finally {
      if (current === requestId) loading.value = false
    }
  }

  function move(step) {
    if (!items.value.length) return
    const total = items.value.length
    active.value = (active.value + step + total) % total
  }

  function setActive(index) {
    const total = items.value.length
    if (!total) return
    active.value = Math.max(0, Math.min(index, total - 1))
  }

  function current() {
    return items.value[active.value] || null
  }

  /** @returns {'move'|'pick'|'close'|null} null 表示不拦截，交给编辑器 */
  function handleKey(event) {
    if (!open.value || event.isComposing || event.keyCode === 229) return null
    switch (event.key) {
      case 'ArrowDown':
        move(1)
        return 'move'
      case 'ArrowUp':
        move(-1)
        return 'move'
      case 'Enter':
      case 'Tab':
        return items.value.length ? 'pick' : 'close'
      case 'Escape':
        return 'close'
      default:
        return null
    }
  }

  return {
    open,
    loading,
    items,
    active,
    query,
    position,
    request,
    close,
    current,
    handleKey,
    move,
    setActive,
  }
}
