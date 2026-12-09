import axios from 'axios'
import {Message, MessageBox, Notification} from 'element-ui'
import store from '@/store'
import {getAccessToken, getRefreshToken, getTenantId, setToken, getVisitTenantId, isLogoutInProgress, markLogoutInProgress} from '@/utils/auth'
import errorCode from '@/utils/errorCode'
import {getTenantEnable} from "@/utils/ruoyi";
import { redirectToLogin } from "@/utils/switchUser";
import {refreshToken} from "@/api/login";
import { ApiEncrypt } from '@/utils/encrypt'
import { bizUserPreviewAdapter, isBizUserPreview } from '@/mock/bizUserPreview'

// 需要忽略的提示。忽略后，自动 Promise.reject('error')
const ignoreMsgs = [
  "无效的刷新令牌", // 刷新令牌被删除时，不用提示
  "刷新令牌已过期" // 使用刷新令牌，刷新获取新的访问令牌时，结果因为过期失败，此时需要忽略。否则，会导致继续 401，无法跳转到登出界面
]

/** 对方接口失败时不要把整页 HTML 错误页铺进提示框 */
function plainApiError(msg) {
  const text = msg == null ? '' : String(msg)
  if (!/<!doctype|<html|<head|<title/i.test(text)) {
    return text.length > 300 ? text.slice(0, 300) + '…' : text
  }
  const title = ((text.match(/<title>([^<]*)<\/title>/i) || [])[1] || '').trim()
  const status = (text.match(/HTTP\s+(\d+)/) || [])[1]
  if (status === '404' || title.indexOf('无法找到资源') >= 0) {
    return '对方系统没有这个接口（HTTP 404），请核对接口地址是否已在对方系统发布'
  }
  return '对方系统返回了错误页面' + (status ? '（HTTP ' + status + '）' : '') + (title ? '：' + title : '')
}

// 是否显示重新登录
export let isRelogin = { show: false };
// Axios 无感知刷新令牌，参考 https://www.dashingdog.cn/article/11 与 https://segmentfault.com/a/1190000020210980 实现
// 请求队列
let requestList = []
// 是否正在刷新中
let isRefreshToken = false
// 多个窗口共用一个刷新令牌，同一时刻只允许一个窗口去换新令牌
const RefreshLockKey = 'JUMP_TOKEN_REFRESHING'

function sleep(ms) {
  return new Promise(resolve => setTimeout(resolve, ms))
}

async function refreshAccessTokenShared() {
  const previous = getAccessToken()
  const lockAt = Number(localStorage.getItem(RefreshLockKey) || 0)
  if (lockAt && Date.now() - lockAt < 15000) {
    for (let i = 0; i < 40; i++) {
      await sleep(200)
      const current = getAccessToken()
      if (current && current !== previous) {
        return current
      }
      if (!localStorage.getItem(RefreshLockKey)) {
        break
      }
    }
  }
  localStorage.setItem(RefreshLockKey, String(Date.now()))
  try {
    const refreshTokenRes = await refreshToken()
    // 刷新令牌只是续命，不宣告持有：被顶页签的在途请求若抢主，会把新持有者顶掉
    setToken(refreshTokenRes.data, { claimOwnership: false })
    return getAccessToken()
  } finally {
    try { localStorage.removeItem(RefreshLockKey) } catch (e) { /* ignore */ }
  }
}

/**
 * 页面级 GET 请求登记：路由切换时统一取消。
 * 背景：页面很慢/打不开时，用户关掉页面，但浏览器里这些 XHR 仍在跑，
 * 同域 6 个连接被占满后，新页面的请求全部排队，表现为「关掉卡住的页面后，其它页面也打不开」。
 * 只取消 GET；POST/PUT/DELETE 不取消，避免「提交后立刻切页」把写请求打断。
 * isGlobal: true 的请求（登录态/门户入口/快捷导航）不参与取消。
 */
const pendingPageGets = new Set()

function isGlobalRequest(config) {
  return !!(config && (config.isGlobal === true || (config.headers && config.headers.isGlobal === true)))
}

export function cancelPendingPageRequests() {
  pendingPageGets.forEach(source => {
    try {
      source.cancel('route-change')
    } catch (e) {
      // ignore
    }
  })
  pendingPageGets.clear()
}

function trackPageGet(config) {
  if (!config || config.method !== 'get' || isGlobalRequest(config) || config.cancelToken) {
    return
  }
  const source = axios.CancelToken.source()
  config.cancelToken = source.token
  config.__pageCancelSource = source
  pendingPageGets.add(source)
}

function untrackPageGet(config) {
  const source = config && config.__pageCancelSource
  if (source) {
    pendingPageGets.delete(source)
  }
}

axios.defaults.headers['Content-Type'] = 'application/json;charset=utf-8'
// 创建axios实例
const service = axios.create({
  // axios中请求配置有baseURL选项，表示请求URL公共部分
  baseURL: process.env.VUE_APP_BASE_API + '/admin-api/', // 此处的 /admin-api/ 地址，原因是后端的基础路径为 /admin-api/
  // 超时
  timeout: 30000,
  // 跨域请求携带 Cookie（与 4200 一致，便于同站/带凭证接口）
  withCredentials: true,
})
// request拦截器
service.interceptors.request.use(config => {
  if (isBizUserPreview()) {
    config.adapter = bizUserPreviewAdapter
  }
  // 页面级 GET 登记（路由切换时统一取消，避免慢页面占满连接池拖死后续页面）
  trackPageGet(config)
  // 是否静默失败（工作台等场景：无权限时不弹全局错误）
  if ((config.headers || {}).isSilent === true) {
    config.isSilent = true
  }
  // 是否需要设置 token
  const isToken = (config.headers || {}).isToken === false
  if (getAccessToken() && !isToken) {
    config.headers['Authorization'] = 'Bearer ' + getAccessToken() // 让每个请求携带自定义token 请根据实际情况自行修改
  }
  // 设置租户
  if (getTenantEnable()) {
    const tenantId = getTenantId();
    if (tenantId) {
      config.headers['tenant-id'] = tenantId;
    }
    // 只有登录时，才设置 visit-tenant-id 访问租户
    const visitTenantId = getVisitTenantId()
    if (config.headers.Authorization && visitTenantId) {
      config.headers['visit-tenant-id'] = visitTenantId
    }
  }
  // get请求映射params参数
  if (config.method === 'get' && config.params) {
    let url = config.url + '?';
    for (const propName of Object.keys(config.params)) {
      const value = config.params[propName];
      const part = encodeURIComponent(propName) + '='
      if (value !== null && typeof(value) !== "undefined") {
        if (typeof value === 'object') {
          for (const key of Object.keys(value)) {
            let params = propName + '[' + key + ']';
            const subPart = encodeURIComponent(params) + '='
            url += subPart + encodeURIComponent(value[key]) + "&";
          }
        } else {
          url += part + encodeURIComponent(value) + "&";
        }
      }
    }
    url = url.slice(0, -1);
    config.params = {};
    config.url = url;
  }
  // 是否 API 加密
  if ((config.headers || {}).isEncrypt) {
    try {
      // 加密请求数据
      if (config.data) {
        config.data = ApiEncrypt.encryptRequest(config.data)
        // 设置加密标识头
        config.headers[ApiEncrypt.getEncryptHeader()] = 'true'
      }
    } catch (error) {
      console.error('请求数据加密失败:', error)
      throw error
    }
  }
  return config
}, error => {
    console.log(error)
    Promise.reject(error)
})

// 响应拦截器
service.interceptors.response.use(async res => {
  untrackPageGet(res.config)
  let { data } = res
  // 未设置状态码则默认成功状态
  // 二进制数据则直接返回，例如说 Excel 导出
  if (
    res.request.responseType === 'blob' ||
    res.request.responseType === 'arraybuffer'
  ) {
    // 注意：如果导出的响应为 json，说明可能失败了，不直接返回进行下载
    if (res.data.type !== 'application/json') {
      return res.data
    }
    data = await new Response(res.data).json()
  }

  // 检查是否需要解密响应数据
  const encryptHeader = ApiEncrypt.getEncryptHeader()
  const isEncryptResponse =
    res.headers[encryptHeader] === 'true' ||
    res.headers[encryptHeader.toLowerCase()] === 'true'
  if (isEncryptResponse && typeof data === 'string') {
    try {
      // 解密响应数据
      data = ApiEncrypt.decryptResponse(data)
      res.data = data;
    } catch (error) {
      console.error('响应数据解密失败:', error)
      throw new Error('响应数据解密失败: ' + error.message)
    }
  }

  const code = data.code || 200;
  // 获取错误信息。对方接口 404 时后端有时会带上整页 HTML，这里收成一句，避免错误页源码铺满提示框
  const msg = plainApiError(data.msg || errorCode[code] || errorCode['default'])

  if (ignoreMsgs.indexOf(msg) !== -1) { // 如果是忽略的错误码，直接返回 msg 异常
    return Promise.reject(msg)
  } else if (code === 1002000013) {
    if (window.location.pathname.indexOf('/force-change-password') !== 0) {
      window.location.href = '/force-change-password'
    }
    return Promise.reject(msg)
  } else if (code === 401) {
    // 静默探测（如 boot-id）：发版窗口勿触发全局重登弹窗
    if (res.config && res.config.isSilent) {
      return Promise.reject('error')
    }
    // 如果未认证，并且未进行刷新令牌，说明可能是访问令牌过期了
    if (!isRefreshToken) {
      isRefreshToken = true;
      // 1. 如果获取不到刷新令牌，则只能执行登出操作
      if (!getRefreshToken()) {
        return handleAuthorized();
      }
      // 2. 进行刷新访问令牌
      try {
        // 2.1 刷新成功，则回放队列的请求 + 当前请求
        await refreshAccessTokenShared()
        requestList.forEach(cb => cb())
        return service(res.config)
      } catch (e) {// 为什么需要 catch 异常呢？刷新失败时，请求因为 Promise.reject 触发异常。
        // 2.2 刷新失败，只回放队列的请求
        requestList.forEach(cb => cb())
        // 提示是否要登出。即不回放当前请求！不然会形成递归
        return handleAuthorized();
      } finally {
        requestList = []
        isRefreshToken = false
      }
    } else {
      // 添加到队列，等待刷新获取到新的令牌
      return new Promise(resolve => {
        requestList.push(() => {
          res.config.headers['Authorization'] = 'Bearer ' + getAccessToken() // 让每个请求携带自定义token 请根据实际情况自行修改
          resolve(service(res.config))
        })
      })
    }
  } else if (code === 500) {
    Message({
      message: msg,
      type: 'error'
    })
    return Promise.reject(new Error(msg))
  } else if (code === 501) {
    Message({
      type: 'error',
      duration: 0,
      message: msg
    })
    return Promise.reject(new Error(msg))
  } else if (code === 901) {
    Message({
      type: 'error',
      duration: 0,
      dangerouslyUseHTMLString: true,
      message: '<div>演示模式，无法进行写操作</div>',
    })
    return Promise.reject(new Error(msg))
  } else if (code !== 200) {
    if (msg === '无效的刷新令牌') { // hard coding：忽略这个提示，直接登出
      console.log(msg)
    } else if (!res.config.isSilent) {
      Notification.error({
        title: msg
      })
    }
    return Promise.reject('error')
  } else {
    return res.data
  }
}, error => {
    untrackPageGet(error.config)
    if (axios.isCancel(error)) {
      // 路由切换时主动取消的页面级 GET：静默，不弹「系统接口超时」等全局错误
      return Promise.reject(error)
    }
    console.log('err' + error)
    let {message} = error;
    if (message === "Network Error") {
      message = "后端接口连接异常";
    } else if (message.includes("timeout")) {
      message = "系统接口请求超时";
    } else if (message.includes("Request failed with status code")) {
      message = "系统接口" + message.substr(message.length - 3) + "异常";
    }
    if (!(error.config && error.config.isSilent)) {
      Message({
        message: message,
        type: 'error',
        duration: 5 * 1000
      })
    }
    return Promise.reject(error)
  }
)

export function getBaseHeader() {
  const headers = {
    'Authorization': "Bearer " + getAccessToken(),
    'tenant-id': getTenantId(),
  }
  // 如果已登录且存在访问租户ID，添加 visit-tenant-id 请求头
  const visitTenantId = getVisitTenantId()
  if (getAccessToken() && visitTenantId) {
    headers['visit-tenant-id'] = visitTenantId
  }

  return headers
}

function handleAuthorized() {
  if (isLogoutInProgress()) {
    // 用户刚确认过退出/切换用户/本页签已被顶：期间在途请求的 401 是退出本身造成的，静默拒绝。
    // 故意不再导航：退出流程自己正带着正确的参数跳登录页
    // （被顶页签需要 kicked=1，这里抢跳会把它带进普通登录页 → 免登抢主 → 互踢死循环）
    return Promise.reject('正在退出登录')
  }
  if (!isRelogin.show) {
    isRelogin.show = true;
    MessageBox.confirm('登录状态已过期或该账号已在其他设备登录，重新登录后将进入门户默认首页', '系统提示', {
        confirmButtonText: '重新登录',
        cancelButtonText: '取消',
        type: 'warning',
        closeOnClickModal: false
      }
    ).then(() => {
      isRelogin.show = false;
      // 用户已确认重新登录：LogOut 期间在途 401 静默，不再弹第二遍
      markLogoutInProgress();
      store.dispatch('LogOut').then(() => {
        redirectToLogin('/index');
      }).catch(() => {
        redirectToLogin('/index');
      })
    }).catch(() => {
      isRelogin.show = false;
    });
  }
  return Promise.reject('无效的会话，或者会话已过期，请重新登录。')
}

export default service
