(function () {
  var STORAGE_TOKEN = 'ACCESS_TOKEN'
  var STORAGE_REFRESH = 'REFRESH_TOKEN'
  var STORAGE_TENANT = 'TENANT_ID'
  var BrowserSessionCookie = 'JUMP_BROWSER_SESSION'
  var tokenStorage = window.localStorage

  function readBrowserSessionCookie() {
    var parts = document.cookie.split('; ')
    for (var i = 0; i < parts.length; i++) {
      if (parts[i].indexOf(BrowserSessionCookie + '=') === 0) {
        return parts[i].substring(BrowserSessionCookie.length + 1)
      }
    }
    return ''
  }

  function writeBrowserSessionCookie() {
    document.cookie = BrowserSessionCookie + '=' + Date.now() + '; path=/'
  }

  var AliveHeartbeatKey = 'JUMP_ALIVE_TAB'

  function writeHeartbeat() {
    try { localStorage.setItem(AliveHeartbeatKey, String(Date.now())) } catch (e) { /* ignore */ }
  }

  // 关掉最后一个 JUMP 页面后心跳停止；超过该窗口即视为「没人在线」，令牌作废
  function isHeartbeatStale() {
    try {
      var last = Number(localStorage.getItem(AliveHeartbeatKey) || 0)
      return !last || Date.now() - last > 12000
    } catch (e) {
      return true
    }
  }

  function clearSharedToken() {
    try {
      localStorage.removeItem(STORAGE_TOKEN)
      localStorage.removeItem(STORAGE_REFRESH)
    } catch (e) { /* ignore */ }
  }

  var config = window.LOGIN_CONFIG || {}
  var params = new URLSearchParams(window.location.search)
  var apiBase = config.apiBase || params.get('api') || ''
  var portalUrl = config.portalUrl || params.get('redirect') || '/index'

  var state = { loading: false }

  var els = {
    form: document.getElementById('loginForm'),
    account: document.getElementById('account'),
    password: document.getElementById('password'),
    errorBox: document.getElementById('errorBox'),
    submitBtn: document.getElementById('submitBtn'),
    btnText: document.querySelector('.btn-text'),
    btnLoading: document.querySelector('.btn-loading')
  }

  ;['PASSWORD', 'REMEMBER_ME', 'JUMP_LOGIN_REMEMBER', 'JUMP_LOGIN_ACCOUNT'].forEach(function (key) {
    try { localStorage.removeItem(key) } catch (e) { /* ignore */ }
  })
  // 两道校验：浏览器关闭过（Cookie 没了）或所有 JUMP 页面都关过（心跳停了）→ 要求重新登录
  if (!readBrowserSessionCookie() || isHeartbeatStale()) {
    clearSharedToken()
  }
  // 登录页自身也维持心跳：它开着说明「还有人在线」，允许同浏览器其它窗口免登复用
  writeHeartbeat()
  setInterval(writeHeartbeat, 5000)

  // kicked=1：本页签是被其它 JUMP 页签顶掉的。令牌已属于新持有者，
  // 这里绝不抢主（免登分支会反向顶掉对方造成互踢死循环），直接显示登录框
  var kicked = params.get('kicked') === '1'
  if (!kicked && tokenStorage.getItem(STORAGE_TOKEN)) {
    // 已登录误进登录页：本页签立即接管登录态（顶掉同浏览器其它 JUMP 页签），再回门户
    var kickId = getMyTabId()
    if (kickId) {
      try { localStorage.setItem(TabSessionKey, kickId + '|' + Date.now() + '|' + Math.random().toString(36).slice(2, 6)) } catch (e) { /* ignore */ }
    }
    window.location.href = portalUrl
  } else {
    // 真正重新登录：清门户会话，首进走星标默认（含各版快捷导航缓存，防串用户）
    ;[
      'portal_last_system',
      'portal_subsystem_cache',
      'portal_sso_done',
      'portal_quick_nav_cache_v1',
      'portal_quick_nav_cache_v2',
      'portal_quick_nav_cache_v3',
      'portal_main_boot_id'
    ].forEach(function (key) {
      try { sessionStorage.removeItem(key) } catch (e) { /* ignore */ }
    })
  }

  function resolveApiUrl(path) {
    var base = apiBase || window.location.origin
    return base.replace(/\/$/, '') + path
  }

  function showError(message) {
    if (!message) {
      els.errorBox.hidden = true
      els.errorBox.textContent = ''
      return
    }
    els.errorBox.hidden = false
    els.errorBox.textContent = message
  }

  function setLoading(loading) {
    state.loading = loading
    els.submitBtn.disabled = loading
    els.btnText.hidden = loading
    els.btnLoading.hidden = !loading
  }

  var TabSessionKey = 'JUMP_TAB_SESSION'

  function getMyTabId() {
    try {
      var id = sessionStorage.getItem(TabSessionKey)
      if (!id) {
        id = 'tab-' + Date.now() + '-' + Math.random().toString(36).slice(2, 8)
        sessionStorage.setItem(TabSessionKey, id)
      }
      return id
    } catch (e) {
      return ''
    }
  }

  function saveToken(data) {
    writeBrowserSessionCookie()
    tokenStorage.setItem(STORAGE_TOKEN, data.accessToken)
    tokenStorage.setItem(STORAGE_REFRESH, data.refreshToken)
    // JUMP 页签互斥：本登录页所在页签成为持有者，其它 JUMP 页签被顶回登录页
    var myId = getMyTabId()
    if (myId) {
      try { localStorage.setItem(TabSessionKey, myId + '|' + Date.now() + '|' + Math.random().toString(36).slice(2, 6)) } catch (e) { /* ignore */ }
    }
  }

  sessionStorage.setItem(STORAGE_TENANT, '1')
  try { localStorage.setItem(STORAGE_TENANT, '1') } catch (e) { /* ignore */ }
  if (!kicked) {
    // 非被顶状态的登录页：别的页签登录后本页签自动跟进门户（免登复用）
    window.addEventListener('storage', function (event) {
      if (event.key === STORAGE_TOKEN && event.newValue) {
        window.location.href = portalUrl
      }
    })
  }
  // kicked 页签故意不挂此监听：被顶后纹丝不动等用户输入，
  // 避免其它页签登录时把它带进门户、其加载后又抢主把人顶掉，造成观感混乱

  async function loginRequest(account, password) {
    var response = await fetch(resolveApiUrl('/admin-api/system/auth/login'), {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'tenant-id': (function(){try{return localStorage.getItem(STORAGE_TENANT) || sessionStorage.getItem(STORAGE_TENANT) || '1'}catch(e){return '1'}})()
      },
      body: JSON.stringify({
        loginType: 'auto',
        username: account,
        password: password,
        captchaVerification: ''
      })
    })
    var result = await response.json()
    if (!response.ok || result.code !== 0) {
      throw new Error(result.msg || '登录失败，请检查账号和密码')
    }
    return result.data
  }

  els.form.addEventListener('submit', async function (event) {
    event.preventDefault()
    if (state.loading) return

    var account = els.account.value.trim()
    var password = els.password.value
    if (!account) {
      showError('请输入工号/域账号')
      return
    }
    if (!password) {
      showError('请输入密码')
      return
    }

    setLoading(true)
    showError('')
    try {
      var token = await loginRequest(account, password)
      saveToken(token)
      window.location.href = portalUrl
    } catch (error) {
      showError(error.message || '登录失败')
      setLoading(false)
    }
  })
})()
