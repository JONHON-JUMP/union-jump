/**
 * 单活跃业务页签协调：登录态改为浏览器共享（localStorage）后，
 * 业务系统的共享 Cookie（Nancal_Cam_SessionId，域不分端口）在同一时刻只能属于一个系统。
 * 两个页签分别开业务系统 A/B 时，后打开的会改写共享 Cookie，先打开的页签再用就是别人身份。
 *
 * 语义（与用户确认的“顶掉”方案）：
 * - 进入子系统业务路由（/portal/xxx）时向 localStorage 宣告接管；
 * - 其它页签若自己正显示业务页，提示后自动关闭该业务页签（iframe 随 closePortalTab
 *   真正卸载，后台请求停发），退回门户首页——浏览器里同一时刻只剩一个业务页签；
 * - 纯门户首页 / 主系统管理页不发业务 Cookie，不参与、不受影响；
 * - 同一窗口不会收到自己的 storage 事件，宣告方天然不自伤。
 */
import { MessageBox } from 'element-ui'
import {
  isPortalSystemPath,
  isPortalSubSystemHomePath,
  parsePortalClientId,
  portalTabsMatch,
  portalPathAliasKey
} from '@/utils/portalRoute'

const BUSINESS_TAKEOVER_KEY = 'portal_business_tab_takeover'

/** 从已登记页签里找当前路由对应的原始对象（closePortalTab 按它匹配并保留其它帧） */
function findRegisteredTab(store, route) {
  const views = (store.state.tagsView && store.state.tagsView.visitedViews) || []
  return views.find(view => view && (
    portalTabsMatch(view, route)
    || portalPathAliasKey(view.path) === portalPathAliasKey(route.path)
  )) || null
}

/** 兜底构造：登记表里暂时没有（瞬态）时，用当前路由信息构造一个可关闭的页签对象 */
function buildFallbackTab(route) {
  return {
    path: route.path,
    fullPath: route.fullPath || route.path,
    title: (route.meta && (route.meta.menuTitle || route.meta.title)) || '业务页面',
    name: route.name
  }
}

/** 当前路由是否子系统业务页（要占用共享业务 Cookie 的页面） */
export function isBusinessPortalRoute(path) {
  if (!path || !isPortalSystemPath(path) || isPortalSubSystemHomePath(path)) {
    return false
  }
  const clientId = parsePortalClientId(path)
  if (!clientId) {
    return false
  }
  // /portal/<clientId> 首层视为系统入口而非业务页
  const rest = String(path).replace(new RegExp('^/portal/' + clientId + '/?'), '')
  return rest.length > 0
}

/**
 * 进入业务页时宣告接管。label 仅用于被顶页签的提示文案（当前系统名/菜单名）。
 */
export function declareBusinessTakeover(label) {
  try {
    localStorage.setItem(BUSINESS_TAKEOVER_KEY, JSON.stringify({
      label: String(label || ''),
      t: Date.now(),
      nonce: Math.random().toString(36).slice(2)
    }))
  } catch (e) { /* ignore */ }
}

function parseTakeover(newValue) {
  try {
    const parsed = JSON.parse(newValue)
    return parsed && typeof parsed === 'object' ? parsed : null
  } catch (e) {
    return null
  }
}

/**
 * 挂载顶掉监听。store/router 来自 main.js（与 installPortalLogoutBroadcast 同期安装）。
 * 安装时若本页签已落在业务路由（刷新/直链），补发一次宣告：
 * 时机早于 App.vue 的 $route watch 首触发、或 watch 触发早于本安装的瞬间，由这里兜底。
 */
export function installBusinessTabGuard(store, router) {
  window.addEventListener('storage', (event) => {
    if (event.key !== BUSINESS_TAKEOVER_KEY || !event.newValue) {
      return
    }
    const msg = parseTakeover(event.newValue)
    if (!msg) {
      return
    }
    const opener = msg.label ? ('「' + msg.label + '」') : '新的业务系统'
    // 直接顶掉（用户已确认该语义）：提示 + 关闭本页签的业务页，iframe 一并卸载。
    // dock 上可能并存多个业务页签：closePortalTab 会落到下一个页签，若那还是业务页，
    // 它的 iframe 仍持有共享 Cookie 身份——连锁关到落在非业务页为止（上限防死循环）。
    MessageBox.alert(
      opener + '已在其它页签打开。为避免两个系统共用同一登录身份互相干扰，本页签的业务页面已自动关闭。',
      '业务系统已切换',
      { confirmButtonText: '知道了', type: 'warning' }
    ).catch(() => { /* alert 关闭即忽略 */ })
    closeBusinessTabsCascade(store, router)
  })
  // 补宣告：安装完成时可能已经在业务页（watch immediate 触发早于本行执行的窗口期）
  const current = router.currentRoute
  if (current && isBusinessPortalRoute(current.path)) {
    declareBusinessTakeover(
      (current.meta && (current.meta.menuTitle || current.meta.title)) || '')
  }
  // 路由后续每次变化都补一道宣告（与 App.vue 的 watch 双保险，重复宣告无害：
  // 自己不触发自己的 storage 事件，别的页签只会重弹一次已收敛的顶掉流程）
  router.afterEach(to => {
    if (to && isBusinessPortalRoute(to.path)) {
      declareBusinessTakeover((to.meta && (to.meta.menuTitle || to.meta.title)) || '')
    }
  })
}

/** 连续关闭当前页签组里的业务页签，直到当前路由不再是业务页（回门户首页/管理页） */
function closeBusinessTabsCascade(store, router) {
  const MAX_STEPS = 6 // dock 上业务页签再多也足够收敛；上限防异常态死循环
  const sleep = ms => new Promise(resolve => setTimeout(resolve, ms))
  const run = async () => {
    for (let i = 0; i < MAX_STEPS; i++) {
      const route = router.currentRoute
      if (!route || !isBusinessPortalRoute(route.path)) {
        return
      }
      // 登记表优先（closePortalTab 按它精确匹配并保留其它帧）；
      // 瞬态查不到时退化为构造对象——宁可多关一次，不能漏关（Cookie 安全优先）
      const tab = findRegisteredTab(store, route) || buildFallbackTab(route)
      await store.dispatch('portal/closePortalTab', { tab, active: true }).catch(() => {})
      await sleep(0) // 让 closePortalTab 的路由跳转落地后再判定是否仍是业务页
    }
    // 超出上限仍在业务页（异常态）：直接回门户首页兜底
    if (router.currentRoute && isBusinessPortalRoute(router.currentRoute.path)) {
      router.push('/index').catch(() => {})
    }
  }
  return run()
}
