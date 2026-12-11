/**
 * 视频分片上传客户端
 *
 * 对接后端五个接口（见 docs/项目分析与改进方案.md 第二节）：
 *   POST /api/upload/video/init      创建会话（带 hash 可能秒传）
 *   GET  /api/upload/video/status/{} 查询已收分片（续传依据）
 *   POST /api/upload/video/chunk     上传单片（幂等，同 index 覆盖）
 *   POST /api/upload/video/complete  合并入库
 *   POST /api/upload/video/abort     取消并清理
 *
 * 灰度策略：<= 32MB 走旧接口 `POST /api/upload/video`（单请求），
 * > 32MB 走分片。出问题可调大 CHUNK_THRESHOLD 一键回退到旧行为。
 *
 * 进度：小文件用 XHR upload.onprogress；大文件 = 文件指纹阶段（0~50%）
 * + 分片上传阶段（50%~100%）映射到 FilePond 的 progress 回调。
 *
 * 续传：init 成功后把 uploadId 按「userId + 文件指纹」写进 localStorage
 * （走 utils/storage.js 统一入口），中断后重新选择同一文件即可从
 * status 返回的 uploadedChunks 之后继续；完成/取消/过期（24h）即清理。
 */
import http from '@/api/index'
import { readJSON, writeJSON, STORAGE_KEYS } from '@/utils/storage'
import { Sha256 } from '@/utils/sha256'

/** 单个分片大小（后端默认值，限制 1MB~32MB） */
const CHUNK_SIZE = 8 * 1024 * 1024
/** 并发上传的分片数 */
const CONCURRENCY = 3
/** 单片失败重试次数（指数退避） */
const MAX_RETRIES = 3
/** 小于等于该大小走旧的单请求接口 */
const CHUNK_THRESHOLD = 32 * 1024 * 1024
/** 与后端 upload_task 的 TTL 对齐：超过 24h 的本地续传记录视为过期 */
const RESUME_TTL = 24 * 60 * 60 * 1000
/** 单个分片请求超时（8MB，给慢网留足余量） */
const CHUNK_TIMEOUT = 180 * 1000

/* ------------------------------------------------ 文件指纹（秒传 + 完整性） ------------------------------------------------ */

/**
 * 计算文件 SHA-256。优先在 Web Worker 里增量算，Worker 不可用时退回主线程分片算。
 *
 * @param {File} file
 * @param {(hashed: number, total: number) => void} [onProgress]
 * @returns {Promise<string>} 64 位小写十六进制
 */
export function hashFile(file, onProgress) {
  return new Promise((resolve, reject) => {
    let settled = false
    const finish = (fn, value) => {
      if (settled) return
      settled = true
      fn(value)
    }

    let worker = null
    try {
      worker = new Worker(new URL('./sha256.worker.js', import.meta.url), { type: 'module' })
    } catch {
      worker = null
    }

    if (!worker) {
      hashFileOnMainThread(file, onProgress).then(
        (hash) => finish(resolve, hash),
        (err) => finish(reject, err)
      )
      return
    }

    const timer = setTimeout(() => {
      worker.terminate()
      // Worker 启动异常（如 CSP 限制）时不至于卡死
      hashFileOnMainThread(file, onProgress).then(
        (hash) => finish(resolve, hash),
        (err) => finish(reject, err)
      )
    }, 5000)

    worker.onmessage = (event) => {
      const msg = event.data
      if (msg.type === 'progress') {
        if (onProgress) onProgress(msg.loaded, msg.total)
      } else if (msg.type === 'done') {
        clearTimeout(timer)
        worker.terminate()
        finish(resolve, msg.hash)
      } else if (msg.type === 'error') {
        clearTimeout(timer)
        worker.terminate()
        finish(reject, new Error(msg.message || '文件指纹计算失败'))
      }
    }
    worker.onerror = () => {
      clearTimeout(timer)
      worker.terminate()
      hashFileOnMainThread(file, onProgress).then(
        (hash) => finish(resolve, hash),
        (err) => finish(reject, err)
      )
    }
    worker.postMessage({ id: 1, file })
  })
}

/** Worker 不可用时的兜底：主线程分片算，每片之间让出事件循环避免卡 UI */
async function hashFileOnMainThread(file, onProgress) {
  const hasher = new Sha256()
  const SLICE = 4 * 1024 * 1024
  let offset = 0
  while (offset < file.size) {
    const end = Math.min(offset + SLICE, file.size)
    const buffer = await file.slice(offset, end).arrayBuffer()
    hasher.update(new Uint8Array(buffer))
    offset = end
    if (onProgress) onProgress(offset, file.size)
    // 让出一帧，避免长任务阻塞渲染
    await new Promise((r) => setTimeout(r, 0))
  }
  return hasher.digest()
}

/* ------------------------------------------------ 续传记录 ------------------------------------------------ */

function resumeStore() {
  return readJSON(STORAGE_KEYS.UPLOAD_TASKS, {}) || {}
}

function fingerprint(userId, file) {
  return `${userId}:${file.name}:${file.size}:${file.lastModified || 0}`
}

/** 清掉超过 24h 的续传记录（后端会话此时已被清理任务删除） */
function pruneResumeStore() {
  const store = resumeStore()
  const now = Date.now()
  let changed = false
  for (const key of Object.keys(store)) {
    const entry = store[key]
    if (!entry || !entry.updatedAt || now - entry.updatedAt > RESUME_TTL) {
      delete store[key]
      changed = true
    }
  }
  if (changed) writeJSON(STORAGE_KEYS.UPLOAD_TASKS, store)
  return store
}

function saveResume(key, entry) {
  const store = pruneResumeStore()
  store[key] = { ...entry, updatedAt: Date.now() }
  writeJSON(STORAGE_KEYS.UPLOAD_TASKS, store)
}

function clearResume(key) {
  const store = resumeStore()
  if (key in store) {
    delete store[key]
    writeJSON(STORAGE_KEYS.UPLOAD_TASKS, store)
  }
}

/* ------------------------------------------------ 分片上传主流程 ------------------------------------------------ */

/**
 * 启动一次视频上传（自动选择旧接口或分片通道）。
 *
 * @param {File} file
 * @param {object} options
 * @param {number} options.userId 当前登录用户 ID（续传记录按用户隔离）
 * @param {(loaded: number, total: number) => void} [options.onProgress] 0~1 进度
 * @returns {{ promise: Promise<object>, abort: () => void }}
 *          promise resolve 为后端响应信封（{status, data:[FileTableEntity]}）
 */
export function uploadVideoFile(file, options) {
  const { userId, onProgress } = options
  if (!file || !(file instanceof File)) {
    return {
      promise: Promise.reject(new Error('没有可上传的文件')),
      abort: () => {},
    }
  }
  if (file.size <= CHUNK_THRESHOLD) {
    return uploadLegacy(file, onProgress)
  }
  return uploadChunked(file, userId, onProgress)
}

/* ---------------------------------------------- 小文件：旧单请求通道 ---------------------------------------------- */

function uploadLegacy(file, onProgress) {
  const xhr = new XMLHttpRequest()
  let aborted = false

  const promise = new Promise((resolve, reject) => {
    const form = new FormData()
    // 字段名与 FileController 的 @RequestParam("file[]") 保持一致
    form.append('file[]', file, file.name)

    xhr.open('POST', '/api/upload/video', true)
    xhr.withCredentials = true
    xhr.timeout = 300 * 1000
    xhr.upload.onprogress = (e) => {
      if (onProgress && e.lengthComputable) onProgress(e.loaded, e.total)
    }
    xhr.onload = () => {
      let json = null
      try {
        json = JSON.parse(xhr.responseText)
      } catch {
        reject(new Error('服务器响应异常，请重试'))
        return
      }
      resolve(json)
    }
    xhr.onerror = () => reject(new Error(aborted ? '上传已取消' : '网络异常，上传失败'))
    xhr.ontimeout = () => reject(new Error('上传超时，请检查网络后重试'))
    xhr.onabort = () => {
      aborted = true
      reject(new Error('上传已取消'))
    }
    xhr.send(form)
  })

  return {
    promise,
    abort: () => {
      aborted = true
      try {
        xhr.abort()
      } catch {
        /* 已结束 */
      }
    },
  }
}

/* ---------------------------------------------- 大文件：分片通道 ---------------------------------------------- */

function uploadChunked(file, userId, onProgress) {
  const controller = {
    aborted: false,
    uploadId: null,
    xhrs: new Set(),
    resumeKey: fingerprint(userId || 0, file),
    abort() {
      if (this.aborted) return
      this.aborted = true
      for (const xhr of this.xhrs) {
        try {
          xhr.abort()
        } catch {
          /* ignore */
        }
      }
      this.xhrs.clear()
      if (this.uploadId) {
        // 服务端清理分片目录，失败也没关系（定时任务会兜底回收）
        http.post('/upload/video/abort', { uploadId: this.uploadId }, { timeout: 10000 }).catch(() => {})
      }
      clearResume(this.resumeKey)
    },
  }

  const report = (loaded, total) => {
    if (onProgress) onProgress(loaded, total || 1)
  }

  const promise = (async () => {
    // 1. 文件指纹：init 靠它做秒传，complete 靠它做完整性校验。
    //    进度条前半段（0~50%）留给指纹计算。
    const hash = await hashFile(file, (hashed) => report(hashed / 2, file.size))
    if (controller.aborted) throw new Error('上传已取消')

    // 2. 有续传记录先问服务端要到哪了，拿不到就当新会话
    let session = null
    const saved = pruneResumeStore()[controller.resumeKey]
    if (saved && saved.uploadId) {
      session = await fetchResumableSession(saved.uploadId)
      if (controller.aborted) throw new Error('上传已取消')
      if (session) {
        controller.uploadId = session.uploadId
        // 会话存活 → 续传；把 hash 补给 complete 用（服务端存的可能为空）
        session.hash = hash
      } else {
        clearResume(controller.resumeKey)
      }
    }

    // 3. 没有可续传会话则 init（hash 命中已有文件会直接秒传）
    if (!session) {
      const json = await http.post(
        '/upload/video/init',
        {
          filename: file.name,
          size: file.size,
          chunkSize: CHUNK_SIZE,
          hash,
        },
        { timeout: 30000 }
      )
      if (controller.aborted) throw new Error('上传已取消')
      if (json.status !== 200) throw new Error(json.message || '创建上传任务失败')
      if (json.instant) {
        // 秒传命中，服务端已复制好文件记录
        clearResume(controller.resumeKey)
        return json
      }
      controller.uploadId = json.uploadId
      session = {
        uploadId: json.uploadId,
        chunkSize: json.chunkSize,
        totalChunks: json.totalChunks,
        uploadedChunks: json.uploadedChunks || [],
        hash,
      }
      saveResume(controller.resumeKey, {
        uploadId: session.uploadId,
        chunkSize: session.chunkSize,
        totalChunks: session.totalChunks,
      })
    }

    // 4. 上传缺失分片（进度条后半段 50%~100%）
    //    会话已完结（上次 complete 成功但响应没收到）时分片目录已被清理，
    //    不能再补传，直接走 complete 的幂等重放拿结果。
    const done = new Set(session.uploadedChunks || [])
    const pending = []
    if (!session.completed) {
      for (let i = 0; i < session.totalChunks; i++) {
        if (!done.has(i)) pending.push(i)
      }
    }

    let uploadedBytes = 0

    await runWithConcurrency(pending, CONCURRENCY, async (index) => {
      const blob = sliceChunk(file, session.chunkSize, index)
      await uploadChunkWithRetry(controller, session.uploadId, index, blob, (loaded) => {
        // 单片内细粒度进度：已完成字节 + 当前片已传字节，映射到后 50%
        report(file.size / 2 + (uploadedBytes + loaded) / 2, file.size)
      })
      if (controller.aborted) throw new Error('上传已取消')
      uploadedBytes += chunkByteSize(file, session.chunkSize, index)
      report(file.size / 2 + uploadedBytes / 2, file.size)
    })

    if (controller.aborted) throw new Error('上传已取消')

    // 5. 合并入库（幂等，重复调用只会合并一次）
    const json = await http.post(
      '/upload/video/complete',
      { uploadId: session.uploadId, hash: session.hash },
      { timeout: 300 * 1000 }
    )
    clearResume(controller.resumeKey)
    if (json.status !== 200) throw new Error(json.message || '文件合并入库失败')
    return json
  })()

  return {
    promise,
    abort: () => controller.abort(),
  }
}

/** 查询会话是否还能续传；不可续传（不存在/已结束）返回 null */
async function fetchResumableSession(uploadId) {
  try {
    const json = await http.get(`/upload/video/status/${uploadId}`, null, { timeout: 15000 })
    if (json.status !== 200) return null
    // taskStatus：0 上传中 / 1 合并中（可直接 complete）/ 2 完成（幂等重放）
    if (json.taskStatus === 3 || json.taskStatus === 4) return null
    return {
      uploadId: json.uploadId,
      chunkSize: json.chunkSize,
      totalChunks: json.totalChunks,
      uploadedChunks: json.uploadedChunks || [],
      // 2=已完成，让上层直接走 complete 拿结果
      completed: json.taskStatus === 2,
    }
  } catch {
    return null
  }
}

function sliceChunk(file, chunkSize, index) {
  const start = index * chunkSize
  const end = Math.min(start + chunkSize, file.size)
  return file.slice(start, end)
}

function chunkByteSize(file, chunkSize, index) {
  const start = index * chunkSize
  return Math.min(chunkSize, file.size - start)
}

function uploadChunkWithRetry(controller, uploadId, index, blob, onChunkProgress) {
  let attempt = 0
  return new Promise((resolve, reject) => {
    const run = () => {
      if (controller.aborted) {
        reject(new Error('上传已取消'))
        return
      }
      const xhr = new XMLHttpRequest()
      controller.xhrs.add(xhr)
      const form = new FormData()
      form.append('uploadId', uploadId)
      form.append('index', String(index))
      form.append('chunk', blob, `chunk-${index}`)

      xhr.open('POST', '/api/upload/video/chunk', true)
      xhr.withCredentials = true
      xhr.timeout = CHUNK_TIMEOUT
      xhr.upload.onprogress = (e) => {
        if (onChunkProgress && e.lengthComputable) onChunkProgress(e.loaded)
      }
      xhr.onload = () => {
        controller.xhrs.delete(xhr)
        let json = null
        try {
          json = JSON.parse(xhr.responseText)
        } catch {
          retryOrReject('服务器响应异常')
          return
        }
        if (json.status === 200) {
          resolve(json)
        } else {
          retryOrReject(json.message || '分片上传失败')
        }
      }
      xhr.onerror = () => {
        controller.xhrs.delete(xhr)
        retryOrReject('网络异常')
      }
      xhr.ontimeout = () => {
        controller.xhrs.delete(xhr)
        retryOrReject('分片上传超时')
      }
      xhr.onabort = () => {
        controller.xhrs.delete(xhr)
        reject(new Error('上传已取消'))
      }
      xhr.send(form)
    }

    const retryOrReject = (message) => {
      if (controller.aborted) {
        reject(new Error('上传已取消'))
        return
      }
      attempt++
      if (attempt <= MAX_RETRIES) {
        // 指数退避：1s / 2s / 4s
        setTimeout(run, 1000 * Math.pow(2, attempt - 1))
      } else {
        reject(new Error(`分片 ${index} 上传失败（已重试 ${MAX_RETRIES} 次）：${message}`))
      }
    }

    run()
  })
}

/** 简单并发池：同时最多 limit 个任务，任一失败即整体失败 */
async function runWithConcurrency(items, limit, worker) {
  let cursor = 0
  let failed = null

  const runner = async () => {
    while (cursor < items.length && !failed) {
      const current = items[cursor++]
      try {
        await worker(current)
      } catch (err) {
        failed = err
        return
      }
    }
  }

  const lanes = []
  for (let i = 0; i < Math.min(limit, items.length); i++) lanes.push(runner())
  await Promise.all(lanes)
  if (failed) throw failed
}

export default { uploadVideoFile, hashFile }
