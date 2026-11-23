import { Message } from 'element-ui'
import store from '@/store'
import { DICT_TYPE, getDictDatas } from '@/utils/dict'
import {
  isMainBusinessPath,
  isPortalSubSystemHomePath,
  parsePortalClientId,
  portalPathAliasKey,
  portalTabsMatch
} from '@/utils/portalRoute'

/** 字典没配、也没有 default 行时的同时打开上限 */
export const DEFAULT_OPEN_MENU_LIMIT = 8

/**
 * 字典类型 portal_open_menu_limit
 * 字典标签：业务系统编号 clientId；统一门户填 main；未单配的系统共用填 default
 * 字典键值：正整数，表示该系统同时能打开的菜单数
 */
function parsePositiveInt(raw) {
  const text = String(raw == null ? '' : raw).trim()
  if (!/^\d+$/.test(text)) {
    return null
  }
  const n = parseInt(text, 10)
  return n > 0 ? n : null
}

function systemKeys(systemKey) {
  const keys = []
  const push = (value) => {
    const text = String(value || '').trim().toLowerCase()
    if (text && keys.indexOf(text) < 0) {
      keys.push(text)
    }
  }
  push(systemKey)
  if (systemKey === 'main') {
    push('统一门户')
    push('主系统')
  }
  const list = (store.state.portal && store.state.portal.systemList) || []
  const sys = list.find(item => item && (
    item.clientId === systemKey || item.mesClientId === systemKey || item.clientName === systemKey
  ))
  if (sys) {
    push(sys.clientId)
    push(sys.mesClientId)
    push(sys.clientName)
  }
  return keys
}

function systemTitle(systemKey) {
  if (!systemKey || systemKey === 'main') {
    return '统一门户'
  }
  const list = (store.state.portal && store.state.portal.systemList) || []
  const sys = list.find(item => item && (item.clientId === systemKey || item.mesClientId === systemKey))
  return (sys && (sys.clientName || sys.clientId)) || systemKey
}

/** 这个地址算哪个业务系统的菜单；首页、系统入口、个人中心不算菜单 */
export function openMenuSystemKey(path) {
  const normalized = path || ''
  if (!normalized || normalized === '/' || normalized === '/index') {
    return null
  }
  if (isPortalSubSystemHomePath(normalized)) {
    return null
  }
  const clientId = parsePortalClientId(normalized)
  if (clientId) {
    const rest = normalized
      .replace(new RegExp('^/portal/' + clientId), '')
      .replace(/\/index\/?$/, '')
      .replace(/\/$/, '')
    return rest ? clientId : null
  }
  return isMainBusinessPath(normalized) ? 'main' : null
}

export function resolveOpenMenuLimit(systemKey) {
  const rows = getDictDatas(DICT_TYPE.PORTAL_OPEN_MENU_LIMIT) || []
  const keys = systemKeys(systemKey)
  let fallback = null
  for (let i = 0; i < rows.length; i++) {
    const row = rows[i] || {}
    const label = String(row.label || '').trim().toLowerCase()
    const value = String(row.value || '').trim().toLowerCase()
    const countOnValue = parsePositiveInt(row.value)
    const countOnLabel = parsePositiveInt(row.label)
    const isDefault = label === 'default' || label === '*' || value === 'default' || value === '*'
    if (isDefault) {
      fallback = countOnValue || countOnLabel || fallback
      continue
    }
    if (countOnValue != null && keys.indexOf(label) >= 0) {
      return countOnValue
    }
    if (countOnLabel != null && keys.indexOf(value) >= 0) {
      return countOnLabel
    }
  }
  return fallback || DEFAULT_OPEN_MENU_LIMIT
}

function openMenusOf(systemKey) {
  const views = (store.state.tagsView && store.state.tagsView.visitedViews) || []
  return views.filter(view => openMenuSystemKey(view && view.path) === systemKey)
}

function isAlreadyOpen(route) {
  if (!route) {
    return false
  }
  const path = route.path || ''
  return openMenusOf(openMenuSystemKey(path)).some(view =>
    portalTabsMatch(view, route) || portalPathAliasKey(view.path) === portalPathAliasKey(path)
  )
}

let lastWarnAt = 0

/** 已达该业务系统上限时拦住新菜单，并提示。已打开的页签来回切不拦。 */
export function blockIfOpenMenuLimitReached(route) {
  const systemKey = openMenuSystemKey(route && route.path)
  if (!systemKey || isAlreadyOpen(route)) {
    return false
  }
  const limit = resolveOpenMenuLimit(systemKey)
  if (openMenusOf(systemKey).length < limit) {
    return false
  }
  const now = Date.now()
  if (now - lastWarnAt > 800) {
    lastWarnAt = now
    Message.warning(systemTitle(systemKey) + '最多同时打开 ' + limit + ' 个菜单，请先关闭不用的页签再打开新页面')
  }
  return true
}
