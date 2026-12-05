/**
 * 多窗口会话协调：登录态整个浏览器共用（localStorage），退出/切换用户时
 * 用 localStorage 事件把所有普通窗口一起带回登录页。
 */
import { removeToken, removeUsername } from '@/utils/auth'
import { clearCamstarCookie } from '@/utils/camstarCookie'
import { destroySessionGuard } from '@/utils/sessionGuard'

const FORCE_LOGIN_KEY = 'portal_force_login_home'

function buildLoginHomeUrl() {
  return `/login/?redirect=${encodeURIComponent('/index')}`
}

/**
 * 广播强制回登录页。所有普通窗口一起退出；
 * 接收端 removeToken 会顺带清掉浏览器会话 Cookie，
 * 让每个窗口下次打开都要求重新登录。
 */
export function broadcastForceLoginHome() {
  try {
    localStorage.setItem(FORCE_LOGIN_KEY, JSON.stringify({
      kickAll: true,
      t: Date.now()
    }))
  } catch (e) { /* ignore */ }
}

function parseBroadcast(newValue) {
  try {
    const parsed = JSON.parse(newValue)
    return parsed && typeof parsed === 'object' ? parsed : null
  } catch (e) {
    return null
  }
}

export function installPortalLogoutBroadcast(router) {
  window.addEventListener('storage', (event) => {
    if (event.key !== FORCE_LOGIN_KEY || !event.newValue) {
      return
    }
    const msg = parseBroadcast(event.newValue)
    // 消息解析失败（旧格式/异常）时保守起见全踢，兼容“现场换人”安全需求
    const kickAll = !msg || !!msg.kickAll
    if (!kickAll) {
      return
    }
    // 登录态整个浏览器共用：所有普通窗口一起清理并回登录页
    try {
      destroySessionGuard()
      removeToken()
      removeUsername()
      clearCamstarCookie()
    } catch (e) { /* ignore */ }
    // 公共页面继续使用；会话凭证仍按退出通知清理。
    const route = router && router.currentRoute
    if (route && route.meta && route.meta.publicPage) return
    try {
      const topWin = window.top && window.top !== window.self ? window.top : window
      topWin.location.href = buildLoginHomeUrl()
    } catch (e) {
      window.location.href = buildLoginHomeUrl()
    }
  })
}
