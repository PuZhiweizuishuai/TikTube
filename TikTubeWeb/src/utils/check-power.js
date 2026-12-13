/**
 * 角色 / 权限判断
 *
 * 权限码由后端 RBAC 返回，前端只用于 UI 的显示隐藏与路由守卫；
 * 真正的鉴权必须由后端接口独立完成。
 */

/** 当前用户拥有的权限码集合 */
export function getPermissions(userInfo) {
  return new Set(Array.isArray(userInfo?.permissions) ? userInfo.permissions : [])
}

/** 是否拥有指定权限码 */
export function hasPermission(userInfo, code) {
  if (!code) {
    return false
  }
  return getPermissions(userInfo).has(code)
}

/** 当前生效的角色列表 */
export function getRoles(userInfo) {
  return Array.isArray(userInfo?.roles) ? userInfo.roles : []
}

/**
 * 展示用角色：admin | vip | user | undefined
 * 只影响界面样式，不代表实际接口权限。
 */
export function checkPower(userInfo) {
  if (!userInfo?.roles && !userInfo?.permissions) {
    return undefined
  }
  if (hasPermission(userInfo, 'admin:access')) {
    return 'admin'
  }
  // 公开资料接口不返回权限码，这里用管理员角色兜底，保证他人主页的角色徽标正确
  if (getRoles(userInfo).some((role) => role.roleCode === 'ROLE_ADMIN')) {
    return 'admin'
  }
  if (getRoles(userInfo).some((role) => role.roleCode === 'ROLE_VIP')) {
    return 'vip'
  }
  if (getRoles(userInfo).length > 0) {
    return 'user'
  }
  return undefined
}

/** 是否拥有生效中的 VIP 角色 */
export function checkVip(userInfo) {
  return getRoles(userInfo).some((role) => role.roleCode === 'ROLE_VIP')
}

export default {
  checkPower,
  checkVip,
  hasPermission,
  getPermissions,
  getRoles,
}
