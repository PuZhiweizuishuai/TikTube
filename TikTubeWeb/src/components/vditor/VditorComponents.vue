<template>
  <div :id="idName" ref="holderRef" />
  <MentionSuggest
    :open="mentionOpen"
    :items="mentionItems"
    :active="mentionActive"
    :position="mentionPosition"
    :loading="mentionLoading"
    @select="pickMention"
    @update:active="setMentionActive"
  />
</template>
  
  <script>
import Vditor from 'vditor'
import 'vditor/dist/index.css'
import { getCurrentInstance, ref, shallowRef } from 'vue'
import MentionSuggest from '@/components/common/MentionSuggest.vue'
import { useVditorTheme } from '@/composables/useVditorTheme'
import { useVditorMention } from '@/composables/useVditorMention'
import { useUserStore } from '@/stores/userStore'

export default {
  name: 'VditorComponents',
  components: { MentionSuggest },
  // 根节点是 fragment（编辑器容器 + @联想浮层），不声明 emits 时父组件的
  // @vditor-input / @after 会留在 $attrs 里无法自动继承，Vue 会报
  // "Extraneous non-emits event listeners" 警告
  emits: ['vditor-input', 'after'],
  setup() {
    const instance = getCurrentInstance()
    const userStore = useUserStore()
    const holderRef = ref(null)
    // Vditor 实例不能被 Vue 深度代理，用 shallowRef
    const editorRef = shallowRef(null)
    const mention = useVditorMention({
      getHolder: () => holderRef.value,
      getEditor: () => editorRef.value,
      onInsert: (value) => instance.proxy.$emit('vditor-input', value),
      // 未登录用户不能在输入框使用 @ 功能（后端 suggest 接口同样拒绝未登录）
      isAllowed: () => userStore.isLogin,
    })
    return { holderRef, editorRef, ...mention, vditorTheme: useVditorTheme() }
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
    cache: {
      type: Boolean,
      default: false,
    },
    cacheid: {
      type: String,
      default: 'Vditor',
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
  beforeUnmount() {
    this.unbindMention()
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
      toolbar: [
        'emoji',
        'headings',
        'bold',
        'italic',
        'strike',
        '|',
        'line',
        'quote',
        'list',
        'edit-mode',
        {
          name: 'more',
          toolbar: [
            'insert-after',
            'fullscreen',
            // 'preview',
            'info',
            'help',
          ],
        },
      ],
      fullscreen: {
        index: 10000,
      },
      height: this.maxHeight,
      hint: {
        emojiPath: '/emoji',
        emoji: this.emojis,
      },
      cache: {
        enable: this.cacheEnable,
        id: this.cacheId,
      },
      // minHeight: this.minHeight,
      placeholder: this.placeholder, // '请自觉遵守互联网相关的政策法规，严禁发布色情、暴力、反动的言论。',
      // upload: {
      //   max: this.uploadsize,
      //   withCredentials: true,
      //   headers: {
      //     'X-XSRF-TOKEN': this.$cookies.get('XSRF-TOKEN')
      //   },
      //   accept: 'image/*, .wav, .mp4, .zip, .rar, .7z, .docx, .dox, .ppt, .pptx, .xls, .xlsx, .pdf, .apk, .mp3, .txt',
      //   url: this.uploadurl,

      //   filename(name) {
      //     return name.replace(/[^(a-zA-Z0-9\u4e00-\u9fa5\.)]/g, '')
      //       .replace(/[\?\\/:|<>\*\[\]\(\)\$%\{\}@~]/g, '')
      //       .replace('/\\s/g', '')
      //   }
      // },
      after: () => {
        // setTheme 依赖 vditor 内部实例，只有 after 之后才存在
        this.vditorTheme.bind(this.contentEditor)
        this.contentEditor.setValue(this.markdownStr)
        // 编辑器 DOM 就绪后再绑定 @用户 联想
        this.editorRef = this.contentEditor
        this.bindMention()
        this.$emit('after', true)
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
    call(value) {
      console.log(value)
    },
  },
}
</script>
  