import {login, logout, getInfo, socialLogin, smsLogin} from '@/api/login'
import {setToken, removeToken, removeTenantId, removeVisitTenantId, removeUsername, setUsername} from '@/utils/auth'
import { resolveUserAvatar, loadRoleAvatarConfig } from '@/utils/defaultAvatar'
import { getMyCamstarUsername } from '@/api/system/subSystemUsers'
import { clearCamstarCookie, ensureLocalCamstarCookie, saveCamstarUsername, getCamstarUsername } from '@/utils/camstarCookie'

function applyLoginSession(commit, tokenRes, username) {
  // 清门户菜单内存
  commit('portal/RESET_PORTAL', null, { root: true })
  setToken(tokenRes)
  if (username) {
    setUsername(username)
  }
  // 登录即写 Camstar Cookie（子系统页面用，不依赖 OAuth SSO）
  ensureLocalCamstarCookie()
  return Promise.resolve()
}

/**
 * Camstar 身份预取：仅填充空的全局兜底（主登录工号）。
 * 多叶子身份以 my-list / 切换系统 refreshCamstarCookieForSystem 为准；
 * 迟到的预取不得把已种好的 5501_工号 盖回 5500_工号。
 */
function prefetchCamstarUsername() {
  getMyCamstarUsername().then(res => {
    const name = res && res.data
    if (name && !getCamstarUsername()) {
      saveCamstarUsername(name)
    }
  }).catch(() => {})
}

function normalizePermissions(permissions) {
  if (!permissions) {
    return []
  }
  const list = Array.isArray(permissions) ? permissions : Object.values(permissions)
  return list.filter(permission => permission && String(permission).trim())
}

const user = {
  state: {
    id: 0, // 用户编号
    name: '',
    avatar: '',
    rawAvatar: '',
    roles: [],
    permissions: [],
    /** 登录时权限版本；与服务端比对决定是否提示重登 */
    permRbacVersion: null,
    mustChangePassword: false
  },

  mutations: {
    SET_ID: (state, id) => {
      state.id = id
    },
    SET_NAME: (state, name) => {
      state.name = name
    },
    SET_NICKNAME: (state, nickname) => {
      state.nickname = nickname
    },
    SET_AVATAR: (state, avatar) => {
      state.avatar = avatar
    },
    SET_RAW_AVATAR: (state, rawAvatar) => {
      state.rawAvatar = rawAvatar
    },
    SET_ROLES: (state, roles) => {
      state.roles = roles
    },
    SET_PERMISSIONS: (state, permissions) => {
      state.permissions = permissions
    },
    SET_PERM_RBAC_VERSION: (state, version) => {
      state.permRbacVersion = version == null ? null : Number(version)
    },
    SET_MUST_CHANGE_PASSWORD: (state, value) => {
      state.mustChangePassword = !!value
    }
  },

  actions: {
    // 登录
    Login({ commit }, userInfo) {
      const username = userInfo.username.trim()
      const password = userInfo.password
      const captchaVerification = userInfo.captchaVerification
      const socialCode = userInfo.socialCode
      const socialState = userInfo.socialState
      const socialType = userInfo.socialType
      const loginType = userInfo.loginType || 'auto'
      return new Promise((resolve, reject) => {
        login(username, password, captchaVerification, socialType, socialCode, socialState, loginType).then(res => {
          res = res.data;
          return applyLoginSession(commit, res, username).then(resolve)
        }).catch(error => {
          reject(error)
        })
      })
    },

    // 社交登录
    SocialLogin({ commit }, userInfo) {
      const code = userInfo.code
      const state = userInfo.state
      const type = userInfo.type
      return new Promise((resolve, reject) => {
        socialLogin(type, code, state).then(res => {
          res = res.data;
          return applyLoginSession(commit, res, null).then(resolve)
        }).catch(error => {
          reject(error)
        })
      })
    },

    // 短信登录
    SmsLogin({ commit }, userInfo) {
      const mobile = userInfo.mobile.trim()
      const mobileCode = userInfo.mobileCode
      return new Promise((resolve, reject) => {
        smsLogin(mobile,mobileCode).then(res => {
          res = res.data;
          return applyLoginSession(commit, res, mobile).then(resolve)
        }).catch(error => {
          reject(error)
        })
      })
    },
    // 获取用户信息（默认轻量：不含主系统菜单树）
    GetInfo({ commit, state }, options = {}) {
      const includeMenus = options && options.includeMenus === true
      const redisOnly = options && options.redisOnly === true
      return new Promise((resolve, reject) => {
        getInfo(includeMenus, redisOnly).then(res => {
          // redisOnly 未命中时 data 可能为 null
          if (!res || res.data == null) {
            if (redisOnly) {
              resolve(null)
              return
            }
            res = {
              data: {
                roles: [],
                menus: [],
                permissions: [],
                user: {
                  id: '',
                  avatar: '',
                  userName: '',
                  nickname: ''
                }
              }
            }
          }

          res = res.data
          const user = res.user || {}
          const roles = res.roles && res.roles.length > 0 ? res.roles : ['ROLE_DEFAULT']
          commit('SET_ROLES', roles)
          commit('SET_PERMISSIONS', normalizePermissions(res.permissions))
          commit('SET_PERM_RBAC_VERSION', res.rbacVersion != null ? res.rbacVersion : 0)
          commit('SET_MUST_CHANGE_PASSWORD', res.mustChangePassword === true)
          commit('SET_ID', user.id)
          commit('SET_NAME', user.userName || user.username)
          commit('SET_NICKNAME', user.nickname)
          commit('SET_RAW_AVATAR', user.avatar || '')
          commit('SET_AVATAR', resolveUserAvatar(user.avatar, roles))
          const uname = user.userName || user.username
          if (uname) {
            setUsername(uname)
          }
          // 刷新会话时补种 Camstar Cookie（对齐 4200 登录后 setCookie）
          ensureLocalCamstarCookie()
          // 后台预取 Camstar 侧用户名（车间_工号）作为全局兜底值；不阻塞 GetInfo
          prefetchCamstarUsername()
          resolve(res)
          loadRoleAvatarConfig().then(() => {
            commit('SET_AVATAR', resolveUserAvatar(user.avatar, roles))
          }).catch(() => {})
        }).catch(error => {
          reject(error)
        })
      })
    },

    /**
     * 加载主系统菜单树并注入路由。
     * - redisOnly / background：仅 Redis，未命中返回 null（不打库）
     * - preferRedis：先 Redis，未命中再打库写回（后台懒加载用）
     */
    LoadMainMenus({ dispatch, commit, rootState }, options = {}) {
      const background = !!(options && options.background)
      const redisOnly = background || !!(options && options.redisOnly)
      const preferRedis = !!(options && options.preferRedis)
      const force = !!(options && options.force)
      // 管理端改菜单后必须 force：否则内存里已有 defaultRoutes 会永久短路，全部应用仍显示已删菜单
      if (!force && rootState.permission.defaultRoutes && rootState.permission.defaultRoutes.length) {
        return Promise.resolve(rootState.permission.defaultRoutes)
      }
      const applyMenus = (userInfo, { addLiveRoutes }) => {
        if (!userInfo || !userInfo.menus || !userInfo.menus.length) {
          commit('permission/CLEAR_MENU_TREES', null, { root: true })
          commit('portal/SET_MAIN_SIDEBAR_ROUTERS', [], { root: true })
          return null
        }
        return dispatch('GenerateRoutes', userInfo.menus).then(accessRoutes => {
          if (addLiveRoutes) {
            const router = require('@/router').default
            router.addRoutes(accessRoutes)
          }
          dispatch('portal/ensureMainSidebarCached', null, { root: true })
          return accessRoutes
        })
      }
      if (force) {
        // 强制从库重建侧栏树，不重复 addRoutes，避免当前页（如菜单管理）白屏
        return dispatch('GetInfo', { includeMenus: true, redisOnly: false }).then(info =>
          applyMenus(info, { addLiveRoutes: false })
        )
      }
      if (preferRedis) {
        return dispatch('GetInfo', { includeMenus: true, redisOnly: true }).then(cached => {
          const applied = applyMenus(cached, { addLiveRoutes: true })
          if (applied) {
            return applied
          }
          return dispatch('GetInfo', { includeMenus: true, redisOnly: false }).then(info =>
            applyMenus(info, { addLiveRoutes: true })
          )
        })
      }
      return dispatch('GetInfo', { includeMenus: true, redisOnly }).then(info =>
        applyMenus(info, { addLiveRoutes: true })
      )
    },

    /**
     * 退出系统（即使后端失败也清本地登录态，避免现场换人后仍残留 Token）。
     * @param {object} [payload]
     * @param {boolean} [payload.keepSharedState=false] 被其它 JUMP 页签顶掉时用：
     *        不调后端 logout（令牌已被新持有者接管，调了会把对方的登录也注销）、
     *        不清共享令牌/租户号/Camstar Cookie——那些现在属于新持有页签。
     *        只清本页签的内存态和页签缓存，然后跳登录页。
     */
    LogOut({ commit }, payload) {
      const keepSharedState = !!(payload && payload.keepSharedState)
      const cleanup = () => {
        commit('SET_ROLES', [])
        commit('SET_PERMISSIONS', [])
        commit('SET_PERM_RBAC_VERSION', null)
        commit('SET_ID', 0)
        commit('SET_NAME', '')
        commit('SET_NICKNAME', '')
        commit('portal/RESET_PORTAL', null, { root: true })
        commit('tagsView/CLEAR_WARM_IFRAME_VIEWS', null, { root: true })
        commit('tagsView/DEL_ALL_VISITED_VIEWS', null, { root: true })
        commit('tagsView/DEL_ALL_CACHED_VIEWS', null, { root: true })
        if (!keepSharedState) {
          removeToken()
          removeTenantId()
          removeVisitTenantId()
          removeUsername()
          // 清 Camstar 会话残留：现场换人后不得再带上一账号的 Cookie 打开子系统
          clearCamstarCookie()
        }
      }
      if (keepSharedState) {
        // 被顶：令牌属于新持有者，绝不能碰后端会话，本地内存态直接清
        cleanup()
        return Promise.resolve()
      }
      // 即使后端 logout 失败也必须完成清理并 resolve，
      // 否则 switchUser / 401 重登的 finally 跳转永远不会执行
      return logout().finally(cleanup)
    }
  }
}

export default user
