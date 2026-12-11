<template>
    <div :id="idName" />
</template>
    
<script>
  import Vditor from 'vditor'
  import 'vditor/dist/index.css'
  import { useVditorTheme } from '@/composables/useVditorTheme'
  
  export default {
    name: 'ArticleTextEdit',
    setup() {
      return { vditorTheme: useVditorTheme() }
    },
    props: {
      idname: {
        type: String,
        default: 'Vditor',
      },
      placeholder: {
        type: String,
        default: '请自觉遵守互联网相关的政策法规，严禁发布色情、暴力、反动的言论。',
      },
      uploadurl: {
        type: String,
        default: 'http://127.0.0.1:8080/uploads/file',
      },
      markdown: {
        type: String,
        default: '',
      },
      // 默认开缓存：草稿场景是主路径，不需要的调用方显式关
      cache: {
        type: Boolean,
        default: true,
      },
      // cache.id 直接就是 localStorage 的 key，必须由调用方给全局唯一值
      // （含 userId + 稿件 + 段落 uid），默认值会导致多段落互相覆盖
      cacheid: {
        type: String,
        default: '',
      },
      height: {
        type: Number,
        default: 500,
      },
      hide: {
        type: Boolean,
        default: false,
      },
      uploadsize: {
        type: Number,
        default: 20 * 1024 * 1024,
      },
    },
    data() {
      return {
        idName: this.idname,
        cacheId: this.cacheid,
        cacheEnable: this.cache,
        markdownStr: this.markdown,
        maxHeight: this.height,
        hideBar: this.hide,
        contentEditor: null,
        defaultPlaceholder: '请自觉遵守互联网相关的政策法规，严禁发布色情、暴力、反动的言论。',
        emojis: {
          0: '😀',
          1: '😁',
          2: '😂',
          3: '😃',
          4: '😄',
          5: '😅',
          6: '😆',
          7: '😉',
          8: '😊',
          9: '😋',
          10: '😎',
          11: '😍',
          12: '😘',
          13: '😗',
          14: '😙',
          15: '😚',
          16: '☺',
          17: '😇',
          18: '😐',
          19: '😑',
          20: '😶',
          21: '😏',
          22: '😣',
          23: '😥',
          24: '😮',
          25: '😯',
          26: '😪',
          27: '😫',
          28: '😴',
          29: '😌',
          30: '😛',
          31: '😜',
          32: '😝',
          33: '😒',
          34: '😓',
          35: '😔',
          36: '😕',
          37: '😲',
          38: '😷',
          39: '😖',
          40: '😞',
          41: '😟',
          42: '😤',
          43: '😢',
          44: '😭',
          45: '😦',
          46: '😧',
          47: '😨',
          48: '😬',
          49: '😰',
          50: '😱',
          51: '😳',
          52: '😵',
          53: '😡',
          54: '😠',
          doge: '/emoji/doge.png',
          huaji: '/emoji/huaji.gif',
          trollface: '/emoji/trollface.png',
          '+1': '👍',
          '-1': '👎',
          heart: '❤',
        },
      }
    },
    mounted() {
      this.contentEditor = new Vditor(this.idName, {
        theme: this.vditorTheme.themeName.value,
        // cdn: '/vditor',
        // theme: {
        //   path: '/vditor/dist/css/content-theme'
        // },
        toolbarConfig: {
          pin: false,
          hide: this.hideBar,
        },
        height: this.maxHeight,
        hint: {
          emojiPath: '/emoji',
          emoji: this.emojis,
        },
        cache: {
          enable: this.cacheEnable && !!this.cacheId,
          id: this.cacheId,
        },
        // minHeight: this.minHeight,
        placeholder: this.placeholder, // '请自觉遵守互联网相关的政策法规，严禁发布色情、暴力、反动的言论。',
        upload: {
          max: this.uploadsize,
          withCredentials: true,
          headers: {
            
          },
          accept: 'image/*, .wav, .mp4, .zip, .rar, .7z, .docx, .dox, .ppt, .pptx, .xls, .xlsx, .pdf, .apk, .mp3, .txt',
          url: this.uploadurl,
  
          filename(name) {
            return name.replace(/[^(a-zA-Z0-9\u4e00-\u9fa5\.)]/g, '')
              .replace(/[\?\\/:|<>\*\[\]\(\)\$%\{\}@~]/g, '')
              .replace('/\\s/g', '')
          }
        },
        after: () => {
          // setTheme 依赖 vditor 内部实例，只有 after 之后才存在
          this.vditorTheme.bind(this.contentEditor)
          // 条件 setValue（关键坑）：
          //  - cache.enable 时 Vditor 初始化已用缓存填充，getValue() 就是草稿内容；
          //    此时若父组件没给新值再 setValue 一遍是空操作，但绝不能 setValue('')，
          //    因为 setValue('') 会 clearCache()，直接把草稿清掉。
          //  - 服务端/父组件有值（编辑态、程序回填）→ 以它为准，盖掉缓存。
          //  - 两者都为空 → 什么都不做。
          const cached = this.contentEditor.getValue()
          const incoming = this.markdownStr || ''
          if (incoming && incoming !== cached) {
            this.contentEditor.setValue(incoming)
          }
          this.$emit('after', true)
        },
        // 实时同步：每次输入即 emit，替代「只在 blur 同步」，
        // 关页面/切 Tab 前的最后一次编辑不会丢
        input: (value) => {
          this.$emit('vditor-input', value)
        },
        blur: () => {
          this.$emit('vditor-input', this.contentEditor.getValue())
        },
      })
    },
    methods: {
      setTextValue(value) {
        this.contentEditor.setValue(value)
      },
      /** 供父组件在投稿成功后清草稿（注意：destroy() 也会 clearCache，卸载时别调 destroy） */
      clearCache() {
        if (this.contentEditor && this.contentEditor.clearCache) {
          this.contentEditor.clearCache()
        }
      },
      call(value) {
        console.log(value)
      },
    },
  }
  </script>
    