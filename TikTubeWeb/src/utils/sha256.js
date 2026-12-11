/**
 * 增量 SHA-256（FIPS 180-4）
 *
 * 为什么不用 crypto.subtle：它只有一次性 digest(buffer)，
 * 大文件必须整个读进内存；分片上传要的是「边读边算、常数内存」，
 * 所以自己实现一个增量版本，放在 Web Worker 里跑（见 sha256.worker.js）。
 *
 * 正确性已与 node:crypto 对拍（空串 / 55·56·64 字节边界 / 多块随机数据）。
 */

const K = new Uint32Array([
  0x428a2f98, 0x71374491, 0xb5c0fbcf, 0xe9b5dba5, 0x3956c25b, 0x59f111f1, 0x923f82a4, 0xab1c5ed5,
  0xd807aa98, 0x12835b01, 0x243185be, 0x550c7dc3, 0x72be5d74, 0x80deb1fe, 0x9bdc06a7, 0xc19bf174,
  0xe49b69c1, 0xefbe4786, 0x0fc19dc6, 0x240ca1cc, 0x2de92c6f, 0x4a7484aa, 0x5cb0a9dc, 0x76f988da,
  0x983e5152, 0xa831c66d, 0xb00327c8, 0xbf597fc7, 0xc6e00bf3, 0xd5a79147, 0x06ca6351, 0x14292967,
  0x27b70a85, 0x2e1b2138, 0x4d2c6dfc, 0x53380d13, 0x650a7354, 0x766a0abb, 0x81c2c92e, 0x92722c85,
  0xa2bfe8a1, 0xa81a664b, 0xc24b8b70, 0xc76c51a3, 0xd192e819, 0xd6990624, 0xf40e3585, 0x106aa070,
  0x19a4c116, 0x1e376c08, 0x2748774c, 0x34b0bcb5, 0x391c0cb3, 0x4ed8aa4a, 0x5b9cca4f, 0x682e6ff3,
  0x748f82ee, 0x78a5636f, 0x84c87814, 0x8cc70208, 0x90befffa, 0xa4506ceb, 0xbef9a3f7, 0xc67178f2,
])

function rotr(x, n) {
  return (x >>> n) | (x << (32 - n))
}

export class Sha256 {
  constructor() {
    this.h = new Uint32Array([
      0x6a09e667, 0xbb67ae85, 0x3c6ef372, 0xa54ff53a, 0x510e527f, 0x9b05688c, 0x1f83d9ab, 0x5be0cd19,
    ])
    /** 不足 64 字节的尾部暂存 */
    this.buf = new Uint8Array(64)
    this.bufLen = 0
    /** 已喂入的总字节数 */
    this.size = 0
    /** 消息调度复用数组，避免每块分配 */
    this.w = new Uint32Array(64)
  }

  /**
   * 喂入一段数据
   * @param {Uint8Array} data
   */
  update(data) {
    this.size += data.length
    let off = 0

    // 先填满上次剩下的块
    if (this.bufLen > 0) {
      const take = Math.min(64 - this.bufLen, data.length)
      this.buf.set(data.subarray(0, take), this.bufLen)
      this.bufLen += take
      off = take
      if (this.bufLen === 64) {
        this._block(this.buf, 0)
        this.bufLen = 0
      }
    }

    // 整块直接压进去
    while (off + 64 <= data.length) {
      this._block(data, off)
      off += 64
    }

    // 余下的留到下一次
    if (off < data.length) {
      this.buf.set(data.subarray(off), 0)
      this.bufLen = data.length - off
    }
  }

  /**
   * 输出 64 位小写十六进制摘要
   * @returns {string}
   */
  digest() {
    const bitLen = this.size * 8
    this.buf[this.bufLen++] = 0x80
    if (this.bufLen > 56) {
      this.buf.fill(0, this.bufLen)
      this._block(this.buf, 0)
      this.bufLen = 0
    }
    this.buf.fill(0, this.bufLen, 56)
    // 64 位大端比特长度（2GB 文件 ≈ 1.7e10 bit，远小于 2^53，Number 精度够）
    const hi = Math.floor(bitLen / 0x100000000)
    const lo = bitLen >>> 0
    this.buf[56] = hi >>> 24
    this.buf[57] = hi >>> 16
    this.buf[58] = hi >>> 8
    this.buf[59] = hi
    this.buf[60] = lo >>> 24
    this.buf[61] = lo >>> 16
    this.buf[62] = lo >>> 8
    this.buf[63] = lo
    this._block(this.buf, 0)

    let out = ''
    for (let i = 0; i < 8; i++) {
      out += this.h[i].toString(16).padStart(8, '0')
    }
    return out
  }

  /** 压缩一个 64 字节块 */
  _block(p, off) {
    const w = this.w
    for (let i = 0; i < 16; i++) {
      const j = off + i * 4
      w[i] = (p[j] << 24) | (p[j + 1] << 16) | (p[j + 2] << 8) | p[j + 3]
    }
    for (let i = 16; i < 64; i++) {
      const x = w[i - 15]
      const y = w[i - 2]
      const s0 = rotr(x, 7) ^ rotr(x, 18) ^ (x >>> 3)
      const s1 = rotr(y, 17) ^ rotr(y, 19) ^ (y >>> 10)
      w[i] = (w[i - 16] + s0 + w[i - 7] + s1) | 0
    }

    let a = this.h[0]
    let b = this.h[1]
    let c = this.h[2]
    let d = this.h[3]
    let e = this.h[4]
    let f = this.h[5]
    let g = this.h[6]
    let h = this.h[7]

    for (let i = 0; i < 64; i++) {
      const S1 = rotr(e, 6) ^ rotr(e, 11) ^ rotr(e, 25)
      const ch = (e & f) ^ (~e & g)
      const t1 = (h + S1 + ch + K[i] + w[i]) | 0
      const S0 = rotr(a, 2) ^ rotr(a, 13) ^ rotr(a, 22)
      const maj = (a & b) ^ (a & c) ^ (b & c)
      const t2 = (S0 + maj) | 0
      h = g
      g = f
      f = e
      e = (d + t1) | 0
      d = c
      c = b
      b = a
      a = (t1 + t2) | 0
    }

    this.h[0] = (this.h[0] + a) | 0
    this.h[1] = (this.h[1] + b) | 0
    this.h[2] = (this.h[2] + c) | 0
    this.h[3] = (this.h[3] + d) | 0
    this.h[4] = (this.h[4] + e) | 0
    this.h[5] = (this.h[5] + f) | 0
    this.h[6] = (this.h[6] + g) | 0
    this.h[7] = (this.h[7] + h) | 0
  }
}
