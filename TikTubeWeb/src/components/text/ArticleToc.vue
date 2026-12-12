<!--
  文章正文目录
  ---------------------------------------------------------------------------
  标题来自 TextView 在每段 Markdown 渲染完成后从正文 DOM 里扫出来的 h1~h6
  （Vditor 会给标题写 id="vditorAnchor-xxx"，这里直接用该 id 定位）。

  两个细节：
  1. 跳转自己接管：不写 location.hash，避免触发 Vditor 全局的 onhashchange
     （它按 html.scrollTop 定位，不会避让吸顶导航）
  2. 高亮跟随滚动：以「标题顶边越过导航下方一点」为界，取最后一个越过的标题
-->
<template>
  <nav class="article-toc" aria-label="文章目录">
    <ul v-if="headings.length" class="article-toc__list">
      <li
        v-for="(item, index) in headings"
        :key="`${index}-${item.id}`"
        class="article-toc__item"
        :class="{ 'article-toc__item--active': index === activeIndex }"
      >
        <a
          :href="`#${item.id}`"
          class="article-toc__link"
          :style="{ paddingInlineStart: `${12 + (item.level - 1) * 12}px` }"
          :title="item.text"
          @click.prevent="goTo(index)"
        >
          {{ item.text }}
        </a>
      </li>
    </ul>

    <p v-else class="article-toc__empty">正文没有分节标题</p>
  </nav>
</template>

<script setup>
import { onBeforeUnmount, onMounted, ref, watch } from 'vue'

const props = defineProps({
  /** [{ id, text, level }]，按文档顺序 */
  headings: { type: Array, default: () => [] },
  /** 吸顶导航高度（px）：跳转与高亮都要避开它 */
  offset: { type: Number, default: 80 },
})

const activeIndex = ref(0)
let rafId = 0

function headingEl(item) {
  if (!item || !item.id) return null
  return document.getElementById(item.id)
}

/** 标题顶边越过「导航下方一点」就算当前章节，最后一个越过的即当前 */
function syncActive() {
  const list = props.headings
  if (!list.length) return
  const line = props.offset + 24
  let active = 0
  for (let i = 0; i < list.length; i++) {
    const el = headingEl(list[i])
    if (!el) continue
    if (el.getBoundingClientRect().top <= line) {
      active = i
    } else {
      break
    }
  }
  activeIndex.value = active
}

function goTo(index) {
  const el = headingEl(props.headings[index])
  if (!el) return
  const reduce = window.matchMedia('(prefers-reduced-motion: reduce)').matches
  const top = el.getBoundingClientRect().top + window.scrollY - props.offset - 8
  window.scrollTo({ top: Math.max(top, 0), behavior: reduce ? 'auto' : 'smooth' })
  activeIndex.value = index
}

function onScroll() {
  if (rafId) return
  rafId = requestAnimationFrame(() => {
    rafId = 0
    syncActive()
  })
}

onMounted(() => {
  window.addEventListener('scroll', onScroll, { passive: true })
  window.addEventListener('resize', onScroll)
  syncActive()
})

onBeforeUnmount(() => {
  window.removeEventListener('scroll', onScroll)
  window.removeEventListener('resize', onScroll)
  if (rafId) cancelAnimationFrame(rafId)
})

watch(() => props.headings, syncActive, { deep: true })
</script>

<style scoped>
.article-toc__list {
  margin: 0;
  padding: 0;
  list-style: none;
}

.article-toc__link {
  display: block;
  padding-block: 5px;
  padding-inline-end: 8px;
  border-inline-start: 2px solid transparent;
  border-radius: 0 6px 6px 0;
  font-size: 0.8125rem;
  line-height: 1.4;
  color: rgba(var(--v-theme-on-surface), var(--v-medium-emphasis-opacity));
  text-decoration: none;
  overflow: hidden;
  display: -webkit-box;
  -webkit-line-clamp: 2;
  line-clamp: 2;
  -webkit-box-orient: vertical;
  word-break: break-word;
  transition:
    color var(--app-transition-fast) var(--app-easing),
    background-color var(--app-transition-fast) var(--app-easing),
    border-color var(--app-transition-fast) var(--app-easing);
}

.article-toc__link:hover {
  color: rgb(var(--v-theme-on-surface));
  background-color: rgba(var(--v-theme-on-surface), 0.05);
}

.article-toc__item--active .article-toc__link {
  border-inline-start-color: rgb(var(--v-theme-primary));
  background-color: rgba(var(--v-theme-primary), 0.08);
  color: rgb(var(--v-theme-primary));
  font-weight: 600;
}

.article-toc__empty {
  margin: 0;
  font-size: 0.8125rem;
  color: rgba(var(--v-theme-on-surface), var(--v-medium-emphasis-opacity));
}
</style>
