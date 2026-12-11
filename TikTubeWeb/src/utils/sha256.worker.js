
/**
 * 文件指纹计算 Worker
 *
 * 协议（postMessage）：
 *   主线程 → Worker：{ id, file }              file 为 File/Blob
 *   Worker → 主线程：{ id, type: 'progress', loaded, total }
 *                   { id, type: 'done', hash }
 *                   { id, type: 'error', message }
 *
 * 用增量 SHA-256 分片读文件，常数内存，不占主线程。
 */
import { Sha256 } from './sha256.js'

const SLICE_SIZE = 4 * 1024 * 1024

self.onmessage = async (event) => {
  const { id, file } = event.data
  try {
    const hasher = new Sha256()
    let offset = 0
    const total = file.size
    while (offset < total) {
      const end = Math.min(offset + SLICE_SIZE, total)
      const buffer = await file.slice(offset, end).arrayBuffer()
      hasher.update(new Uint8Array(buffer))
      offset = end
      self.postMessage({ id, type: 'progress', loaded: offset, total })
    }
    self.postMessage({ id, type: 'done', hash: hasher.digest() })
  } catch (err) {
    self.postMessage({ id, type: 'error', message: (err && err.message) || String(err) })
  }
}
