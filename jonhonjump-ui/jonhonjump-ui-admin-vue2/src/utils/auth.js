const AccessTokenKey = 'ACCESS_TOKEN'
const RefreshTokenKey = 'REFRESH_TOKEN'

/**
 * 同浏览器共享登录态：Token 存 localStorage，同一 Chrome 的普通窗口共用一份登录。
 *
 * 生命周期 = 「有 JUMP 页面活着」：
 * - 会话 Cookie（JUMP_BROWSER_SESSION）：浏览器进程关闭即消失；
 * - 心跳标记（JUMP_ALIVE_TAB）：每个 JUMP 页面每 5 秒写一次时间戳。
 *   重新打开 JUMP 时心跳已过期（>12 秒）说明所有 JUMP 页面都关过了——
 *   即使用户没关浏览器，也要求重新登录（关掉最后一个 JUMP 标签页 = 退出）。
 * 两道检查任一不通过都清令牌走登录。
 * 无痕窗口有自己的 localStorage 和 Cookie，天然独立互不影响。
 */
const BrowserSessionCookie = 'JUMP_BROWSER_SESSION'
const AliveHeartbeatKey = 'JUMP_ALIVE_TAB'
const HEARTBEAT_INTERVAL_MS = 5 * 1000
const HEARTBEAT_STALE_MS = 12 * 1000

function readBrowserSessionCookie() {
  const parts = document.cookie.split('; ')
  for (let i = 0; i < parts.length; i++) {
    if (parts[i].indexOf(BrowserSessionCookie + '=') === 0) {
      return parts[i].substring(BrowserSessionCookie.length + 1)
    }
  }
  return ''
}

function writeBrowserSessionCookie() {
  // 无 Max-Age/Expires：会话 Cookie，浏览器进程关闭即消失
  document.cookie = BrowserSessionCookie + '=' + Date.now() + '; path=/'
}

function writeHeartbeat() {
  try { localStorage.setItem(AliveHeartbeatKey, String(Date.now())) } catch (e) { /* ignore */ }
}

function isHeartbeatStale() {
  try {
    const last = Number(localStorage.getItem(AliveHeartbeatKey) || 0)
    // 从未写过心跳（首次上电）视为过期：必须有一个页面活着且持续心跳
    return !last || Date.now() - last > HEARTBEAT_STALE_MS
  } catch (e) {
    return true
  }
}

function clearLoginStorage() {
  try {
    localStorage.removeItem(AccessTokenKey)
    localStorage.removeItem(RefreshTokenKey)
  } catch (e) { /* 隐私模式等存储禁用场景忽略 */ }
}

// 模块加载即校验（两道）：浏览器关闭过（Cookie 没了）或
// 所有 JUMP 页面都关过（心跳停了）→ 清残留令牌，要求重新登录。
// 若这个页签还留着旧版 sessionStorage 令牌，说明浏览器没关，收成全窗口共用的一份。
if (!readBrowserSessionCookie() || isHeartbeatStale()) {
  let legacyToken = ''
  let legacyRefresh = ''
  try {
    legacyToken = sessionStorage.getItem(AccessTokenKey) || ''
    legacyRefresh = sessionStorage.getItem(RefreshTokenKey) || ''
  } catch (e) { /* ignore */ }
  clearLoginStorage()
  if (legacyToken) {
    try {
      localStorage.setItem(AccessTokenKey, legacyToken)
      if (legacyRefresh) {
        localStorage.setItem(RefreshTokenKey, legacyRefresh)
      }
    } catch (e) { /* ignore */ }
    writeBrowserSessionCookie()
  }
}

// 本页面开始心跳；页面卸载时最后一次心跳已在周期内写好，
// 「关掉最后一个 JUMP 标签页」由 12 秒过期窗口识别
writeHeartbeat()
setInterval(writeHeartbeat, HEARTBEAT_INTERVAL_MS)

// ========== JUMP 页签互斥 ==========
// 同一浏览器只允许一个 JUMP 页签在线：新登录/新页签接管时宣告持有者 ID，
// 其它 JUMP 页签收到宣告（storage 事件）即清登录态回登录页（被顶掉）。
// 登录页静默写 token 不触发宣告的场景由 installTabSessionGuard 的「无主即宣告」兜底。

const TabSessionKey = 'JUMP_TAB_SESSION'

/** 本页签的会话 ID（sessionStorage 页签唯一） */
function getMyTabId() {
  try {
    let id = sessionStorage.getItem(TabSessionKey)
    if (!id) {
      id = 'tab-' + Date.now() + '-' + Math.random().toString(36).slice(2, 8)
      sessionStorage.setItem(TabSessionKey, id)
    }
    return id
  } catch (e) {
    return ''
  }
}

/** 读取当前持有者 ID（localStorage，全浏览器共享） */
function getSessionOwnerId() {
  try {
    return String(localStorage.getItem(TabSessionKey) || '')
  } catch (e) {
    return ''
  }
}

/**
 * 挂载页签互斥监听。被顶页签的处置（清登录态回登录页）由回调决定，
 * 这里只负责判定——auth.js 不 import 路由，保持工具层纯净。
 */
export function installTabSessionGuard(onKicked) {
  window.addEventListener('storage', (event) => {
    if (event.key !== TabSessionKey) {
      return
    }
    const owner = String((event.newValue || '').split('|')[0] || '')
    const myId = getMyTabId()
    if (owner && myId && owner !== myId) {
      try { onKicked() } catch (e) { /* ignore */ }
    }
  })
}

/**
 * 声明本页签持有登录态。值带 nonce 保证同值重写也触发 storage 事件。
 * 注意：本页签不触发自己的事件；其它 JUMP 页签收到即被顶。
 */
function declareTabOwnership() {
  const myId = getMyTabId()
  if (!myId) {
    return
  }
  try {
    localStorage.setItem(TabSessionKey, myId + '|' + Date.now() + '|' + Math.random().toString(36).slice(2, 6))
  } catch (e) { /* ignore */ }
}

/**
 * 每个进入 JUMP 且已登录的页签立即接管登录态（最后打开者持有）：
 * - 已有有效令牌（免登进入门户）：无条件宣告本页签持有——其它 JUMP 页签被顶掉；
 * - 持有者已是自己（本页签刷新）：重写无副作用（自己不触发自己的 storage 事件）。
 * 结果：同一浏览器同一时刻只有一个「登录着的 JUMP 页签」。
 */
function ensureTabOwnership() {
  if (getAccessToken()) {
    declareTabOwnership()
  }
}

// 清理旧版按页签隔离的残留（sessionStorage 令牌 / 旧的记住密码）
try { sessionStorage.removeItem(AccessTokenKey) } catch (e) { /* ignore */ }
try { sessionStorage.removeItem(RefreshTokenKey) } catch (e) { /* ignore */ }
;['PASSWORD', 'REMEMBER_ME'].forEach(key => {
  try { localStorage.removeItem(key) } catch (e) { /* ignore */ }
})

// ========== Token 相关 ==========

export function getAccessToken() {
  return localStorage.getItem(AccessTokenKey)
}

export function getRefreshToken() {
  return localStorage.getItem(RefreshTokenKey)
}

/**
 * @param {object} token
 * @param {object} [options]
 * @param {boolean} [options.claimOwnership=true] 是否宣告本页签持有登录。
 *        刷新令牌（request.js 401 续命链路）必须传 false：
 *        被顶页签的在途请求刷新令牌时若抢主，会反把新持有者顶掉（乒乓翻盘）。
 */
export function setToken(token, options) {
  writeBrowserSessionCookie()
  writeHeartbeat()
  localStorage.setItem(AccessTokenKey, token.accessToken)
  localStorage.setItem(RefreshTokenKey, token.refreshToken)
  if (!options || options.claimOwnership !== false) {
    // 新登录/免登接管 = 本页签持有登录态：顶掉同浏览器的其它 JUMP 页签
    declareTabOwnership()
  }
}

export function removeToken() {
  clearLoginStorage()
  // 登录态已清：浏览器会话标记一并去掉，让「下次打开」也走全新登录
  document.cookie = BrowserSessionCookie + '=; path=/; Max-Age=0'
  try { localStorage.removeItem(AliveHeartbeatKey) } catch (e) { /* ignore */ }
  try { localStorage.removeItem(TabSessionKey) } catch (e) { /* ignore */ }
}

/** 供「被顶页签」处理回调内二次确认：本页签已不是持有者 */
export function isTabSessionLost() {
  const owner = getSessionOwnerId()
  const myId = getMyTabId()
  // 持有者被清（登出）或已易主：都算失守
  return !owner || (myId && owner !== myId)
}

// 用户主动退出/切换用户进行中：期间在途请求的 401 不再弹「登录状态已过期」框。
// 那些请求的过期是退出本身造成的，用户刚确认过退出，再弹一遍纯属打扰。
// 标记放在 auth.js：request.js / switchUser.js 都已依赖它，不引入新的模块环。
let logoutInProgress = false

export function markLogoutInProgress() {
  logoutInProgress = true
  // 页面即将跳转，给在途响应留一点返回时间；超时兜底复位
  setTimeout(() => { logoutInProgress = false }, 10000)
}

export function isLogoutInProgress() {
  return logoutInProgress
}

// 模块加载即认主：刷新后持有者缺失时补位；有主则等 storage 事件或后续 setToken
ensureTabOwnership()

// ========== 账号相关（现场模式不记住密码） ==========

const UsernameKey = 'USERNAME'
const PasswordKey = 'PASSWORD'
const RememberMeKey = 'REMEMBER_ME'
const LoginTypeKey = 'LOGIN_TYPE'

export function getUsername() {
  return sessionStorage.getItem(UsernameKey)
}

export function setUsername(username) {
  sessionStorage.setItem(UsernameKey, username)
}

export function removeUsername() {
  sessionStorage.removeItem(UsernameKey)
}

export function getPassword() {
  return undefined
}

export function setPassword() {
  // 现场模式不保存密码
}

export function removePassword() {
  sessionStorage.removeItem(PasswordKey)
  localStorage.removeItem(PasswordKey)
}

export function getRememberMe() {
  return false
}

export function setRememberMe() {
  // 现场模式不支持记住我
}

export function removeRememberMe() {
  sessionStorage.removeItem(RememberMeKey)
  localStorage.removeItem(RememberMeKey)
}

export function getLoginType() {
  return sessionStorage.getItem(LoginTypeKey)
}

export function setLoginType(loginType) {
  sessionStorage.setItem(LoginTypeKey, loginType)
}

export function removeLoginType() {
  sessionStorage.removeItem(LoginTypeKey)
}

// ========== 租户相关 ==========
// 租户号随登录态共享：静态登录页写入 localStorage，门户各窗口统一读取

const TenantIdKey = 'TENANT_ID'
const TenantNameKey = 'TENANT_NAME'
const VisitTenantIdKey = 'VISIT_TENANT_ID'

export function getTenantName() {
  return sessionStorage.getItem(TenantNameKey)
}

export function setTenantName(username) {
  sessionStorage.setItem(TenantNameKey, username)
}

export function removeTenantName() {
  sessionStorage.removeItem(TenantNameKey)
}

export function getTenantId() {
  return localStorage.getItem(TenantIdKey) || sessionStorage.getItem(TenantIdKey)
}

export function setTenantId(tenantId) {
  try { localStorage.setItem(TenantIdKey, tenantId) } catch (e) { /* ignore */ }
  sessionStorage.setItem(TenantIdKey, tenantId)
}

export function removeTenantId() {
  try { localStorage.removeItem(TenantIdKey) } catch (e) { /* ignore */ }
  sessionStorage.removeItem(TenantIdKey)
}

export function getVisitTenantId() {
  return sessionStorage.getItem(VisitTenantIdKey)
}

export function setVisitTenantId(tenantId) {
  sessionStorage.setItem(VisitTenantIdKey, tenantId)
}

export function removeVisitTenantId() {
  sessionStorage.removeItem(VisitTenantIdKey)
}
