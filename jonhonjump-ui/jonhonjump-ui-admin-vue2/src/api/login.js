import request from '@/utils/request'
import { getRefreshToken } from '@/utils/auth'
import service from '@/utils/request'

// 登录方法
export function login(username, password, captchaVerification, socialType, socialCode, socialState, loginType) {
  const data = {
    username,
    password,
    captchaVerification,
    loginType: loginType || 'auto',
    // 社交相关
    socialType,
    socialCode,
    socialState
  }
  return request({
    url: '/system/auth/login',
    method: 'post',
    data: data,
    headers: {
      isEncrypt: false
    }
  })
}

// 获取用户详细信息
// includeMenus: 是否拉主系统整棵菜单树（默认 false，门户先出；进主系统再 true）
// redisOnly: 仅 Redis，未命中不打库（后台预热）
export function getInfo(includeMenus = false, redisOnly = false) {
  return request({
    url: '/system/auth/get-permission-info',
    method: 'get',
    // 全局请求：路由切换时不取消（登录态/门户初始化依赖）
    isGlobal: true,
    // 用 0/1，避免 axios/qs 把 false 丢掉导致「无参数」走全量菜单
    params: {
      includeMenus: includeMenus ? 1 : 0,
      redisOnly: redisOnly ? 1 : 0
    }
  })
}

/** 探测权限版本是否仍有效（菜单/角色变更后静默重拉菜单） */
export function checkPermission(rbacVersion) {
  return request({
    url: '/system/auth/check-permission',
    method: 'get',
    isGlobal: true,
    params: { rbacVersion },
    headers: { isSilent: true }
  })
}

/** 主系统进程启动标识；重启/发版后变化，供门户自动重连子系统 */
export function getBootId() {
  return request({
    url: '/system/auth/get-boot-id',
    method: 'get',
    isGlobal: true,
    // 发版窗口主系统可能短暂不可用 / 旧 Token 失效：静默探测，勿弹全局错误或重登框
    headers: { isSilent: true, isToken: false }
  })
}

// 退出方法
export function logout() {
  return request({
    url: '/system/auth/logout',
    method: 'post',
    // isSilent：退出时令牌很可能已被后端踢掉（同账号他处登录）/已过期，
    // logout 401 不许弹「重新登录」确认框、不进刷新链——退出流程必须直达清理，
    // 否则用户点「退出」会被一个过期确认框卡住，表现为退不出来
    headers: { isSilent: true }
  })
}

// 社交授权的跳转
export function socialAuthRedirect(type, redirectUri) {
  return request({
    url: '/system/auth/social-auth-redirect?type=' + type + '&redirectUri=' + redirectUri,
    method: 'get'
  })
}

// 社交快捷登录，使用 code 授权码
export function socialLogin(type, code, state) {
  return request({
    url: '/system/auth/social-login',
    method: 'post',
    data: {
      type,
      code,
      state
    }
  })
}

// 获取登录验证码
export function sendSmsCode(mobile, scene) {
  return request({
    url: '/system/auth/send-sms-code',
    method: 'post',
    data: {
      mobile,
      scene
    }
  })
}

// 短信验证码登录
export function smsLogin(mobile, code) {
  return request({
    url: '/system/auth/sms-login',
    method: 'post',
    data: {
      mobile,
      code
    }
  })
}

// 刷新访问令牌
export function refreshToken() {
  return service({
    url: '/system/auth/refresh-token?refreshToken=' + getRefreshToken(),
    method: 'post'
  })
}

// ========== OAUTH 2.0 相关 ==========

export function getAuthorize(clientId) {
  return request({
    url: '/system/oauth2/authorize?clientId=' + clientId,
    method: 'get'
  })
}

export function authorize(responseType, clientId, redirectUri, state,
  autoApprove, checkedScopes, uncheckedScopes) {
  // 构建 scopes
  const scopes = {}
  for (const scope of checkedScopes) {
    scopes[scope] = true
  }
  for (const scope of uncheckedScopes) {
    scopes[scope] = false
  }
  // 发起请求
  return service({
    url: '/system/oauth2/authorize',
    headers: {
      'Content-type': 'application/x-www-form-urlencoded'
    },
    params: {
      response_type: responseType,
      client_id: clientId,
      redirect_uri: redirectUri,
      state: state,
      auto_approve: autoApprove,
      scope: JSON.stringify(scopes)
    },
    method: 'post'
  })
}

// 获取验证图片  以及token
export function reqGet(data) {
  return request({
    url: 'system/captcha/get',
    method: 'post',
    data
  })
}

// 滑动或者点选验证
export function reqCheck(data) {
  return request({
    url: '/system/captcha/check',
    method: 'post',
    data
  })
}

export class socialBindLogin {
}
