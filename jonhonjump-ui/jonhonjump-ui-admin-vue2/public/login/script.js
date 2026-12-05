/**
 * login 静态登录页 — 对接 JUMP 后端（与 Vue auth 存储键一致）
 * 登录态放 localStorage，同一浏览器的普通窗口共用一份。
 * 会话 Cookie 只表示浏览器还没关；关掉浏览器后再打开要重新登录。
 * 无痕窗口有自己的存储和 Cookie，算另一个浏览器。
 */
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
  var TabSessionKey = 'JUMP_TAB_SESSION'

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
  var portalUrl = config.portalUrl || params.get('redirect') || '/index'

  var state = { loading: false, showPassword: false }

  function getApiBase() {
    if (config.apiBase) {
      return String(config.apiBase).replace(/\/$/, '')
    }
    var qsApi = params.get('api')
    if (qsApi) {
      return qsApi.replace(/\/$/, '')
    }
    var loc = window.location
    var isLocalHost = loc.hostname === 'localhost' || loc.hostname === '127.0.0.1'
    if (isLocalHost && (loc.port === '80' || loc.port === '' || loc.port === '8080')) {
      return 'http://localhost:48080'
    }
    return loc.origin
  }

  function resolveApiUrl(path) {
    return getApiBase() + path
  }

  ;['PASSWORD', 'REMEMBER_ME'].forEach(function (key) {
    try { localStorage.removeItem(key) } catch (e) { /* ignore */ }
  })
  // 两道校验：浏览器关闭过（Cookie 没了）或所有 JUMP 页面都关过（心跳停了）→ 要求重新登录
  if (!readBrowserSessionCookie() || isHeartbeatStale()) {
    clearSharedToken()
  }
  // 登录页自身也维持心跳：它开着说明「还有人在线」，允许同浏览器其它窗口免登复用
  writeHeartbeat()
  setInterval(writeHeartbeat, 5000)

  document.addEventListener('DOMContentLoaded', function () {
    // kicked=1：本页签是被其它 JUMP 页签顶掉的。令牌已属于新持有者，
    // 这里绝不抢主（免登分支会反向顶掉对方造成互踢死循环），直接显示登录框
    var kicked = params.get('kicked') === '1'
    if (!kicked && tokenStorage.getItem(STORAGE_TOKEN)) {
      // 已登录误进登录页：本页签立即接管登录态（顶掉同浏览器其它 JUMP 页签），再回门户
      var myId = getMyTabId()
      if (myId) {
        try { localStorage.setItem(TabSessionKey, myId + '|' + Date.now() + '|' + Math.random().toString(36).slice(2, 6)) } catch (e) { /* ignore */ }
      }
      // 勿清 portal_last_system（否则刷新保持被毁掉）
      window.location.href = portalUrl
      return
    }
    // 真正要重新登录：清门户会话，首进走星标默认（含各版快捷导航缓存，防串用户）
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

    var els = {
      form: document.getElementById('login-form'),
      account: document.getElementById('username'),
      password: document.getElementById('password'),
      errorBox: document.getElementById('error-box'),
      loginBtn: document.getElementById('login-btn'),
      btnText: document.querySelector('#login-btn .btn-text'),
      btnLoader: document.querySelector('#login-btn .btn-loader'),
      toggleBtn: document.getElementById('toggle-password')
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

    if (els.toggleBtn) {
      els.toggleBtn.addEventListener('click', function () {
        state.showPassword = !state.showPassword
        els.password.type = state.showPassword ? 'text' : 'password'
        var eyeOpen = els.toggleBtn.querySelector('.eye-open')
        var eyeClosed = els.toggleBtn.querySelector('.eye-closed')
        if (eyeOpen) eyeOpen.style.display = state.showPassword ? 'none' : 'block'
        if (eyeClosed) eyeClosed.style.display = state.showPassword ? 'block' : 'none'
      })
    }

    els.form.addEventListener('submit', function (event) {
      event.preventDefault()
      if (state.loading) return
      var account = els.account.value.trim()
      var password = els.password.value
      showError('')
      var hasError = false
      if (!account) {
        shakeInput(els.account)
        hasError = true
      }
      if (!password) {
        shakeInput(els.password)
        hasError = true
      }
      if (hasError) {
        showError('请输入工号/域账号和密码')
        return
      }
      setLoading(true)
      loginRequest(account, password).then(function (token) {
        saveToken(token)
        window.location.href = token.mustChangePassword ? '/force-change-password' : portalUrl
      }).catch(function (error) {
        setLoading(false)
        showError(error.message || '登录失败，请检查账号和密码')
      })
    })

    function showError(message) {
      if (!els.errorBox) return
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
      els.loginBtn.disabled = loading
      els.loginBtn.classList.toggle('loading', loading)
      if (els.btnText) els.btnText.style.display = loading ? 'none' : 'inline'
      if (els.btnLoader) els.btnLoader.style.display = loading ? 'inline-flex' : 'none'
    }

    function shakeInput(input) {
      var group = input.closest('.input-group')
      if (!group) return
      group.classList.add('shake')
      setTimeout(function () { group.classList.remove('shake') }, 500)
    }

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

    function loginRequest(account, password) {
      var controller = typeof AbortController !== 'undefined' ? new AbortController() : null
      var timer = null
      var fetchPromise = fetch(resolveApiUrl('/admin-api/system/auth/login'), {
        method: 'POST',
        headers: {
          'Content-Type': 'application/json',
          // 优先读共享租户号：新开窗口 sessionStorage 为空，localStorage 里有默认值
          'tenant-id': (function () {
            try { return localStorage.getItem(STORAGE_TENANT) || sessionStorage.getItem(STORAGE_TENANT) || '1' } catch (e) { return '1' }
          })()
        },
        body: JSON.stringify({
          loginType: 'auto',
          username: account,
          password: password,
          captchaVerification: ''
        }),
        signal: controller ? controller.signal : undefined
      }).then(function (response) {
        return response.text().then(function (text) {
          var result
          try {
            result = JSON.parse(text)
          } catch (e) {
            throw new Error('无法连接登录服务，请确认后端已启动且 API 代理配置正确')
          }
          if (!response.ok || result.code !== 0) {
            throw new Error(result.msg || '登录失败，请检查账号和密码')
          }
          return result.data
        })
      })
      if (!controller) {
        return fetchPromise
      }
      var timeoutPromise = new Promise(function (_, reject) {
        timer = setTimeout(function () {
          try { controller.abort() } catch (e) { /* ignore */ }
          reject(new Error('登录超时（15秒），请检查网络或后端是否正常'))
        }, 15000)
      })
      return Promise.race([fetchPromise, timeoutPromise]).then(function (data) {
        if (timer) clearTimeout(timer)
        return data
      }, function (err) {
        if (timer) clearTimeout(timer)
        throw err
      })
    }
  })
})()
