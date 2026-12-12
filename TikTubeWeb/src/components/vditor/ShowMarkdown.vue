<template>
  <div>
    <div ref="markdownView" class="markdown-view" />
  </div>
</template>
  
  <script>
import Vditor from 'vditor'
import 'vditor/dist/index.css'
export default {
  name: 'ShowMarkdown',
  // 渲染是异步的（Vditor.preview 返回 Promise），渲染完成后通知父级，
  // 详情页据此收集正文标题生成右侧目录
  emits: ['rendered'],
  props: {
    markdown: {
      type: String,
      default: '',
    },
    speech: {
      type: Boolean,
      default: false,
    },
    anchor: {
      type: Number,
      default: 1,
    },
  },
  data() {
    return {
      markdownText: this.markdown,
      speechValue: this.speech,
      anchorNum: this.anchor,
    }
  },
  mounted() {
    this.previevMarkdown()
  },
  watch: {
    markdown(value) {
      this.markdownText = value
      this.previevMarkdown()
    },
  },
  methods: {
    previevMarkdown() {
      const rendered = Vditor.preview(this.$refs.markdownView, this.markdownText, {
        speech: {
          enable: this.speech,
        },
        // cdn: '/vditor',
        // theme: {
        //   path: '/vditor/dist/css/content-theme'
        // },
        emojiPath: '/emoji',
        anchor: this.anchorNum,
      })
      // 无论渲染成功与否都要通知，失败时目录退化为空即可，不影响正文
      if (rendered && typeof rendered.then === 'function') {
        rendered.then(
          () => this.$emit('rendered'),
          () => this.$emit('rendered')
        )
      } else {
        this.$emit('rendered')
      }
    },
  },
}
</script>
  