import { defineStore } from 'pinia'
import http from '@/api/index'
import { STORAGE_KEYS, readJSON, removeKey, writeJSON } from '@/utils/storage'
import { checkPower, checkVip, getPermissions } from '@/utils/check-power'
import { clearAllDraftsOfUser } from '@/composables/useDraft'

/**
 * 从持久化镜像中恢复用户信息。
 * 抽成模块级函数，state() 初始化与 hydrate() 共用同一套校验规则，
 * 保证「首次创建即 rehydrate」，不会出现 store 与 localStorage 不一致的窗口期。
 */
function readUser() {
  const cached = readJSON(STORAGE_KEYS.USER, null)
  // 脏数据（非对象 / 没有 id）一律视为未登录，并顺手清理
  if (!cached || typeof cached !== 'object' || Array.isArray(cached) || !cached.id) {
    return null
  }
  return cached
}

export const useUserStore = defineStore('user', {
  state: () => ({
    userData: readUser(),
  }),

  getters: {
    getUserData: (state) => state.userData,
    isLogin: (state) => !!state.userData?.id,
    /** 展示用角色：'admin' | 'vip' | 'user' | undefined */
    role: (state) => checkPower(state.userData),
    isAdmin: (state) => checkPower(state.userData) === 'admin',
    isVip: (state) => checkVip(state.userData),
    permissions: (state) => Array.from(getPermissions(state.userData)),
    roles: (state) => (Array.isArray(state.userData?.roles) ? state.userData.roles : []),
    /** 是否拥有指定权限码 */
    hasPermission: (state) => (code) => getPermissions(state.userData).has(code),
  },

  actions: {
    /**
     * 显式重新同步（退出登录后、或需要强制以 localStorage 为准时调用）。
     * 正常业务不需要调用 —— state 初始化时已经做过一次。
     */
    hydrate() {
      this.userData = readUser()
    },

    setUserData(data) {
      if (!data || typeof data !== 'object' || !data.id) {
        this.deleteUserData()
        return
      }
      this.userData = data
      writeJSON(STORAGE_KEYS.USER, data)
    },

    /**
     * 从后端刷新当前用户的角色与权限。
     * 管理员调整角色后，用户刷新页面即可生效，不需要重新登录。
     */
    async refreshPermissions() {
      if (!this.isLogin) {
        return
      }
      try {
        const json = await http.get('/user/permissions')
        if (json?.data) {
          this.setUserData({
            ...this.userData,
            roles: json.data.roles || [],
            permissions: json.data.permissions || [],
          })
        }
      } catch {
        /* 刷新失败沿用本地缓存，后端接口仍会按最新权限鉴权 */
      }
    },

    deleteUserData() {
      // 登出前先记住用户 ID，顺带清掉该用户的全部草稿（meta + 正文缓存），
      // 避免同浏览器多账号串稿
      const userId = this.userData && this.userData.id
      this.userData = null
      removeKey(STORAGE_KEYS.USER)
      if (userId) {
        try {
          clearAllDraftsOfUser(userId)
        } catch {
          /* 草稿清理失败不影响登出 */
        }
      }
    },
  },
})
