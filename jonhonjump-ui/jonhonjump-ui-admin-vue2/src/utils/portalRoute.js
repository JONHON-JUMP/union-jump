/** portal 路径中的 client_id 段（与 sub_system.client_id 一致） */
export const PORTAL_CLIENT_ID_RE = '[a-zA-Z][a-zA-Z0-9_-]*'

/** 静态 PortalFrame / 未命中菜单名时的占位标题，不能当真实菜单名用 */
const GENERIC_PORTAL_TITLES = {
  '业务页': true,
  '外部系统': true,
  '业务系统': true,
  'no-name': true
}

export function isGenericPortalTitle(title) {
  const t = String(title || '').trim()
  if (!t) {
    return true
  }
  if (GENERIC_PORTAL_TITLES[t]) {
    return true
  }
  // filterSubSystemRouter 改写后的内部 name，不能展示
  return /^SubMenu\d+_/i.test(t) || /Sub\d+_\d+$/i.test(t)
}

/** 子页签标题：优先识别「查看参数 / 新增版本」等动作，不用站点 title（如「接口管理平台」） */
const CHILD_ACTION_TITLE = {
  param: '查看参数',
  params: '查看参数',
  parameter: '查看参数',
  parameters: '查看参数',
  preview: '预览',
  detail: '详情',
  version: '新增版本',
  versions: '新增版本',
  addversion: '新增版本',
  newversion: '新增版本',
  createversion: '新增版本'
}

const CHILD_SEGMENT_IGNORE = {
  api: true,
  apply: true,
  index: true,
  list: true,
  html: true
}

function normalizeActionKey(s) {
  return String(s || '').toLowerCase().replace(/[_-]/g, '')
}

function titleFromActionKey(raw) {
  const k = normalizeActionKey(raw)
  if (!k || CHILD_SEGMENT_IGNORE[k]) {
    return ''
  }
  if (CHILD_ACTION_TITLE[k]) {
    return CHILD_ACTION_TITLE[k]
  }
  if (/version|版本/.test(k)) {
    return '新增版本'
  }
  if (/param|参数/.test(k)) {
    return '查看参数'
  }
  if (k === 'add' || k === 'create' || k === 'new') {
    return '新增'
  }
  return ''
}

function siteTitlesOf(systemList, parentTitle) {
  const names = [parentTitle, '接口管理平台']
  ;(systemList || []).forEach(sys => {
    if (sys && sys.name) {
      names.push(sys.name)
    }
    if (sys && sys.systemName) {
      names.push(sys.systemName)
    }
  })
  return names.filter(Boolean)
}

function usableIframeDocTitle(docTitle, parentTitle, systemList) {
  let t = String(docTitle || '').trim()
  if (!t) {
    return ''
  }
  siteTitlesOf(systemList, parentTitle).forEach(name => {
    const n = String(name || '').trim()
    if (!n) {
      return
    }
    const esc = n.replace(/[.*+?^${}()|[\]\\]/g, '\\$&')
    t = t.replace(new RegExp('^' + esc + '\\s*[-_|/]+\\s*', 'i'), '')
    t = t.replace(new RegExp('\\s*[-_|/]+\\s*' + esc + '$', 'i'), '')
    if (t === n) {
      t = ''
    }
  })
  t = String(t || '').trim()
  if (!t || t === parentTitle || isGenericPortalTitle(t)) {
    return ''
  }
  return t
}

function inferChildActionTitle(routeLike) {
  if (!routeLike) {
    return ''
  }
  const hashSegs = String(routeLike.hash || '').replace(/^#\/?/, '').split('?')[0].split('/').filter(Boolean)
  const clientId = parsePortalClientId(routeLike.path)
  const rest = extractPortalMenuRest(routeLike.path, clientId)
  const parts = String(rest || '').split('/').filter(Boolean)
  let start = 0
  if (parts.length >= 5
    && parts.slice(0, 4).every(p => /^\d{1,3}$/.test(p))
    && /^\d{2,5}$/.test(parts[4])) {
    start = 5
  }
  const pathSegs = parts.slice(start)
  const segs = hashSegs.concat(pathSegs)
  for (let i = segs.length - 1; i >= 0; i--) {
    const mapped = titleFromActionKey(segs[i])
    if (mapped) {
      return mapped
    }
  }
  const query = routeLike.query || {}
  const blob = Object.keys(query).concat(Object.values(query)).join('|')
  return titleFromActionKey(blob)
}

export function buildPortalChildTabTitle(parentTitle, routeLike, systemList) {
  const parent = String(parentTitle || '').trim()
  const stored = String(
    (routeLike && routeLike.meta && (routeLike.meta.portalChildTitle || routeLike.meta.menuTitle))
    || (routeLike && routeLike.title)
    || ''
  ).trim()
  if (stored && stored !== parent && !isGenericPortalTitle(stored) && stored !== `${parent}详情`) {
    const fromStored = usableIframeDocTitle(stored, parent, systemList)
    if (fromStored) {
      return fromStored
    }
  }
  const pending = peekPendingPortalIframeTitle(routeLike)
  const fromDoc = usableIframeDocTitle(pending, parent, systemList)
  if (fromDoc) {
    return fromDoc
  }
  const fromUrl = inferChildActionTitle(routeLike)
  if (fromUrl) {
    return fromUrl
  }
  if (!parent || isGenericPortalTitle(parent)) {
    return '详情'
  }
  if (/详情$/.test(parent)) {
    return parent
  }
  return `${parent}详情`
}

/** 从 pathLinkMap entry / route.meta 取真实菜单名 */
export function resolvePortalMenuTitle(...candidates) {
  for (let i = 0; i < candidates.length; i++) {
    const t = candidates[i]
    if (t != null && !isGenericPortalTitle(t)) {
      return String(t).trim()
    }
  }
  return ''
}

const PORTAL_INTERNAL_QUERY = {
  _portal_t: true,
  _jump_camstar_warm: true,
  _jump_child: true
}

let pendingPortalIframeTitle = ''
let pendingPortalIframeTabKey = ''
let pendingPortalParentPath = ''
let pendingPortalForceChild = false

export function setPendingPortalIframeTitle(routeLike, title) {
  pendingPortalIframeTitle = String(title || '').trim()
  pendingPortalIframeTabKey = routeLike ? portalTabKey(routeLike) : ''
}

export function peekPendingPortalIframeTitle(routeLike) {
  if (!pendingPortalIframeTitle) {
    return ''
  }
  if (routeLike && pendingPortalIframeTabKey && portalTabKey(routeLike) !== pendingPortalIframeTabKey) {
    return ''
  }
  return pendingPortalIframeTitle
}

export function setPendingPortalParent(routeLike, parentPath, forceChild) {
  pendingPortalParentPath = String(parentPath || '').trim()
  pendingPortalForceChild = !!forceChild
  pendingPortalIframeTabKey = routeLike ? portalTabKey(routeLike) : pendingPortalIframeTabKey
}

export function peekPendingPortalParent(routeLike) {
  if (routeLike && pendingPortalIframeTabKey && portalTabKey(routeLike) !== pendingPortalIframeTabKey) {
    return { parentPath: '', forceChild: false }
  }
  return {
    parentPath: pendingPortalParentPath,
    forceChild: pendingPortalForceChild
  }
}

export const PORTAL_PATH_PREFIX_RE = new RegExp(`^/portal/${PORTAL_CLIENT_ID_RE}(?:/|$)`)

export function parsePortalClientId(path) {
  const match = (path || '').match(new RegExp(`^/portal/(${PORTAL_CLIENT_ID_RE})(?:/|$)`))
  return match ? match[1] : null
}

/**
 * 一套 MES 多叶子时，sub_system_workshop 每一行是一个逻辑系统（如 HKMES_5500）。
 * 快捷导航若仍写成父系统 /portal/HKMES/...，打开菜单会把当前叶子切掉。
 * 当前已在某一叶子上时，把父系统路径改写到该叶子，关菜单后仍停在这一行。
 */
export function alignPortalPathToCurrentLeaf(path, systemList, currentSystem) {
  const pathClientId = parsePortalClientId(path)
  if (!path || !pathClientId || !currentSystem || currentSystem === 'main' || pathClientId === currentSystem) {
    return path
  }
  const current = (systemList || []).find(item => item && item.clientId === currentSystem)
  if (!current) {
    return path
  }
  const mesClientId = current.mesClientId ? String(current.mesClientId) : ''
  const sameMes = pathClientId === mesClientId || String(currentSystem).indexOf(pathClientId + '_') === 0
  if (!sameMes) {
    return path
  }
  const from = `/portal/${pathClientId}`
  if (path !== from && path.indexOf(from + '/') !== 0) {
    return path
  }
  return `/portal/${currentSystem}` + path.slice(from.length)
}

/** 兼容旧链接 /portal/1/... */
export function parseLegacyPortalSubSystemId(path) {
  const match = (path || '').match(/^\/portal\/(\d+)(?:\/|$)/)
  return match ? Number(match[1]) : null
}

export function buildPortalPath(clientId, menuPath) {
  const base = `/portal/${clientId}`
  if (!menuPath) {
    return base
  }
  const segment = String(menuPath).replace(/^\/+/, '')
  return segment ? `${base}/${segment}`.replace(/\/+/g, '/') : base
}

export function isPortalSystemPath(path, clientId) {
  return new RegExp(`^/portal/${clientId}(?:/|$)`).test(path || '')
}

const SUB_SYSTEM_PERSONAL_PREFIXES = ['/user/']

/** 子系统模式下允许访问的路径（门户首页、当前子系统 portal、个人中心等） */
export function isSubSystemAllowedPath(path, clientId) {
  const normalized = path || ''
  if (normalized === '/index' || normalized === '/') {
    return true
  }
  if (clientId && isPortalSystemPath(normalized, clientId)) {
    return true
  }
  return SUB_SYSTEM_PERSONAL_PREFIXES.some(prefix => normalized === prefix || normalized.startsWith(prefix))
}

/** 是否为主系统业务路由（非门户、非个人中心） */
export function isMainBusinessPath(path) {
  const normalized = path || ''
  if (!normalized || normalized === '/index' || normalized === '/') {
    return false
  }
  if (PORTAL_PATH_PREFIX_RE.test(normalized)) {
    return false
  }
  if (SUB_SYSTEM_PERSONAL_PREFIXES.some(prefix => normalized === prefix || normalized.startsWith(prefix))) {
    return false
  }
  const publicPaths = ['/login', '/sso', '/social-login', '/404', '/401', '/redirect']
  if (publicPaths.some(prefix => normalized === prefix || normalized.startsWith(`${prefix}/`))) {
    return false
  }
  return true
}

/** 子系统 iframe 首页路由（应统一复用门户 /index，不在 dock 展示） */
export const PORTAL_SUBSYSTEM_HOME_RE = /^\/portal\/[a-zA-Z][a-zA-Z0-9_-]*\/home(?:\/|$)/

export function isPortalSubSystemHomePath(path) {
  return PORTAL_SUBSYSTEM_HOME_RE.test(path || '')
}

export function findFirstPortalLeafPath(routes, parentPath = '') {
  for (const route of routes) {
    const currentPath = buildRoutePath(route.path, parentPath)
    if (route.meta && route.meta.link) {
      return currentPath
    }
    if (route.children && route.children.length) {
      const childPath = findFirstPortalLeafPath(route.children, currentPath)
      if (childPath) {
        return childPath
      }
    }
  }
  return null
}

export function findPortalRoutePath(routes, matcher, parentPath = '') {
  for (const route of routes) {
    const currentPath = buildRoutePath(route.path, parentPath)
    if (matcher(route, currentPath)) {
      return currentPath
    }
    if (route.children && route.children.length) {
      const childPath = findPortalRoutePath(route.children, matcher, currentPath)
      if (childPath) {
        return childPath
      }
    }
  }
  return null
}

export function resolvePortalEntryPath(routes, { homeMenuId, homePageUrl, systemUrl, subSystemId, clientId }) {
  // 所有子系统首页统一复用门户 /index，仅切换菜单与快捷导航
  return '/index'
}

export function buildPortalHomeMenu(subSystemId, { title, link }) {
  return {
    id: -subSystemId,
    parentId: 0,
    name: title || '首页',
    path: 'home',
    icon: 'dashboard',
    visible: true,
    keepAlive: false,
    alwaysShow: false,
    component: 'system/subSystem/portal/Empty',
    componentName: `SubSystemHome${subSystemId}`,
    link,
    portalHome: true
  }
}

function buildRoutePath(path, parentPath) {
  if (!path) {
    return parentPath
  }
  if (path.startsWith('/')) {
    return path
  }
  return `${parentPath}/${path}`.replace(/\/+/g, '/')
}

/** 可写副本，避免把 vue-router 冻结对象直接丢给 tagsView 再赋值 */
function plainPortalView(route, patch = {}) {
  const baseMeta = route && route.meta && typeof route.meta === 'object' ? { ...route.meta } : {}
  const patchMeta = patch.meta && typeof patch.meta === 'object' ? patch.meta : null
  return {
    name: route.name,
    path: route.path,
    fullPath: route.fullPath || route.path,
    hash: route.hash,
    query: route.query ? { ...route.query } : {},
    params: route.params ? { ...route.params } : {},
    title: patch.title != null ? patch.title : route.title,
    meta: patchMeta ? { ...baseMeta, ...patchMeta } : baseMeta
  }
}

/** 静态 PortalFrame 路由匹配时，用 pathLinkMap 还原菜单标题与 iframe 链接 */
export function resolvePortalFrameRoute(route, pathLinkMap, systemList) {
  if (!route || (route.name !== 'PortalFrame' && route.name !== 'PortalFrameLegacy')) {
    return route
  }
  const clientId = parsePortalClientId(route.path)
  const existingTitle = resolvePortalMenuTitle(
    route.meta && route.meta.menuTitle,
    route.meta && route.meta.title,
    route.title
  )
  const exactEntry = lookupPathLinkExact(route.path, pathLinkMap)
  const pendingParent = peekPendingPortalParent(route)
  const isQueryChild = portalQueryBucket(route) === 'child' || pendingParent.forceChild
  // 叶子菜单本身：精确路径且无 ?/#。子页（带参数或更深路径）不能套用菜单 link，否则 iframe 停在列表页
  if (exactEntry && !isQueryChild) {
    const title = resolvePortalMenuTitle(exactEntry.title, exactEntry.menuTitle, existingTitle) || '业务页'
    return plainPortalView(route, {
      title,
      meta: {
        title,
        menuTitle: title,
        link: normalizeSubsystemIframeLink(exactEntry.link, clientId),
        icon: exactEntry.icon || (route.meta && route.meta.icon),
        portalKind: exactEntry.kind || (route.meta && route.meta.portalKind),
        portalChild: false
      }
    })
  }
  let rest = extractPortalMenuRest(route.path, clientId)
  const systemUrl = resolveSystemUrl(systemList, clientId)
  if (!rest) {
    if (existingTitle) {
      return plainPortalView(route, {
        title: existingTitle,
        meta: { title: existingTitle, menuTitle: existingTitle }
      })
    }
    return plainPortalView(route)
  }
  if (/^m\d+$/i.test(rest) || /(^|\/)m\d+(\/|$)/i.test(rest)) {
    return plainPortalView(route)
  }

  // 错误壳 path：…/129/8088/mes4200 — 是门户自己，不是业务机
  if (systemUrl && isEncodedSystemUrlRest(rest, systemUrl)) {
    return plainPortalView(route)
  }

  // 壳 path → 业务 http（含 __hash__/ → #/）；pathLinkMap 有完整 link 时优先（尤其旧壳无 __hash__）
  const directHttp = slashIpPortRestToHttp(rest)
  const prefixEntry = exactEntry || (directHttp
    ? lookupPathLinkEntry(route.path, pathLinkMap, directHttp)
    : lookupPathLinkEntry(route.path, pathLinkMap))
  let link = ''
  const mapLink = prefixEntry && prefixEntry.link ? String(prefixEntry.link) : ''
  if (directHttp && String(directHttp).indexOf('#') >= 0) {
    // 壳上已带 SPA 路由，以壳为准
    link = mergeRouteQueryHash(directHttp, route)
  } else if (mapLink && mapLink.indexOf('#') >= 0) {
    link = mergeRouteQueryHash(mapLink, route)
  } else if (directHttp
    && !(systemUrl && isEncodedSystemUrlRest(encodePureHttpToShell(directHttp), systemUrl))
    && !(systemUrl && encodePureHttpToShell(directHttp) === encodePureHttpToShell(systemUrl))) {
    link = mergeRouteQueryHash(directHttp, route)
  } else if (mapLink) {
    link = mergeRouteQueryHash(mapLink, route)
  } else if (directHttp) {
    // 菜单未加载时仍直开壳还原地址，避免「未挂载」白屏
    link = mergeRouteQueryHash(directHttp, route)
  }
  if (!link) {
    if (existingTitle) {
      return plainPortalView(route, {
        title: existingTitle,
        meta: { title: existingTitle, menuTitle: existingTitle }
      })
    }
    return plainPortalView(route)
  }
  const parentEntry = (pendingParent.parentPath && pathLinkMap && pathLinkMap[pendingParent.parentPath])
    || prefixEntry
  const parentTitle = resolvePortalMenuTitle(
    parentEntry && parentEntry.title,
    parentEntry && parentEntry.menuTitle,
    prefixEntry && prefixEntry.title,
    prefixEntry && prefixEntry.menuTitle
  )
  const isChild = isQueryChild || pendingParent.forceChild || !!(prefixEntry && !exactEntry)
  const clickTitle = peekPendingPortalIframeTitle(route)
  const title = isChild
    ? (usableIframeDocTitle(clickTitle, parentTitle || existingTitle, systemList)
      || buildPortalChildTabTitle(parentTitle || existingTitle, route, systemList))
    : (resolvePortalMenuTitle(parentTitle, existingTitle) || '业务页')
  const kind = (prefixEntry && prefixEntry.kind) || 'camstar'
  return plainPortalView(route, {
    title,
    meta: {
      title,
      menuTitle: title,
      portalChild: isChild,
      portalChildTitle: isChild ? title : undefined,
      portalParentPath: isChild
        ? (pendingParent.parentPath || (route.meta && route.meta.portalParentPath) || undefined)
        : undefined,
      link: normalizeSubsystemIframeLink(link || (prefixEntry && prefixEntry.link), clientId),
      icon: (prefixEntry && prefixEntry.icon) || (route.meta && route.meta.icon) || (parentEntry && parentEntry.icon),
      portalKind: kind
    }
  })
}

/**
 * 精确菜单路径（不含「子路径算同一菜单」的前缀命中）。
 */
export function lookupPathLinkExact(path, pathLinkMap, linkHint) {
  if (!path || !pathLinkMap) {
    return null
  }
  if (pathLinkMap[path]) {
    return pathLinkMap[path]
  }
  const withIndex = path.endsWith('/index') ? path : `${path.replace(/\/$/, '')}/index`
  const withoutIndex = path.replace(/\/index$/, '')
  if (pathLinkMap[withIndex]) {
    return pathLinkMap[withIndex]
  }
  if (withoutIndex !== path && pathLinkMap[withoutIndex]) {
    return pathLinkMap[withoutIndex]
  }

  const clientId = parsePortalClientId(path)
  const rest = extractPortalMenuRest(path, clientId)
  if (rest) {
    // 仅：去一层数字前缀后再做「整段相等」（15/192/... ↔ 192/...）
    const restAlt = rest.replace(/^\d+\//, '')
    const keys = Object.keys(pathLinkMap)
    for (let i = 0; i < keys.length; i++) {
      const key = keys[i]
      const entry = pathLinkMap[key]
      if (!entry) {
        continue
      }
      const kr = extractPortalMenuRest(key, parsePortalClientId(key) || clientId)
      if (!kr) {
        continue
      }
      const krAlt = kr.replace(/^\d+\//, '')
      if (kr === rest || krAlt === rest || kr === restAlt || krAlt === restAlt) {
        return entry
      }
    }
  }
  return linkHint ? findPathLinkByHttp(pathLinkMap, linkHint) : null
}

/**
 * pathLinkMap 命中：精确路径、/index 别名、去掉一层数字目录后再精确比；
 * 未命中时才用最长 http 前缀（子页归到叶子菜单，仅用于父标题/图标）。
 * 禁止 endsWith 模糊匹配（会把若依页误挂成 Camstar 直链 → 跳过 SSO → 全白屏）。
 */
export function lookupPathLinkEntry(path, pathLinkMap, linkHint) {
  const exact = lookupPathLinkExact(path, pathLinkMap, linkHint)
  if (exact) {
    return exact
  }
  const clientId = parsePortalClientId(path)
  const rest = extractPortalMenuRest(path, clientId)
  if (rest) {
    const prefixHit = findLongestEncodedHttpPrefix(pathLinkMap, clientId, rest)
    if (prefixHit && prefixHit.entry) {
      return prefixHit.entry
    }
  }
  return null
}

function restWithoutQuery(rest) {
  return String(rest || '')
    .split('#')[0]
    .split('?')[0]
    .replace(/\/__hash__\/.*$/i, '')
    .replace(/\/index$/, '')
    .replace(/\/$/, '')
}

function isEncodedHttpRest(rest) {
  return /^\d{1,3}\/\d{1,3}\/\d{1,3}\/\d{1,3}\/\d{2,5}(\/|$)/.test(String(rest || ''))
}

/** 接口申请子页（同机同端口、路径更深或带 ?）仍归到叶子菜单 */
function findLongestEncodedHttpPrefix(pathLinkMap, clientId, rest) {
  const restNorm = restWithoutQuery(rest)
  if (!clientId || !isEncodedHttpRest(restNorm)) {
    return null
  }
  let best = null
  let bestLen = -1
  const keys = Object.keys(pathLinkMap)
  for (let i = 0; i < keys.length; i++) {
    const key = keys[i]
    const entry = pathLinkMap[key]
    if (!entry || parsePortalClientId(key) !== clientId) {
      continue
    }
    const kr = restWithoutQuery(extractPortalMenuRest(key, clientId))
    if (!kr || !isEncodedHttpRest(kr)) {
      continue
    }
    if (restNorm === kr || restNorm.startsWith(kr + '/')) {
      if (kr.length > bestLen) {
        best = { key, entry }
        bestLen = kr.length
      }
    }
  }
  return best
}

/** 当前壳 path 归属的叶子菜单（最长 http 前缀；iframe 内跳转不得换成别的叶子） */
export function resolveCoveringLeaf(path, pathLinkMap) {
  const clientId = parsePortalClientId(path)
  const rest = extractPortalMenuRest(path, clientId)
  if (rest) {
    const prefixHit = findLongestEncodedHttpPrefix(pathLinkMap, clientId, rest)
    if (prefixHit && prefixHit.key) {
      return prefixHit
    }
  }
  const exact = lookupPathLinkExact(path, pathLinkMap)
  if (!exact || !pathLinkMap) {
    return null
  }
  const keys = Object.keys(pathLinkMap)
  for (let i = 0; i < keys.length; i++) {
    if (pathLinkMap[keys[i]] === exact) {
      return { key: keys[i], entry: exact }
    }
  }
  return { key: path, entry: exact }
}

/** 关掉详情子页签时回到打开它的叶子菜单，而不是底栏最后一个陌生页签 */
export function findPortalCloseTarget(visitedViews, tab) {
  const list = visitedViews || []
  const matchRoot = (path) => list.find(v =>
    v
    && portalQueryBucket(v) === 'root'
    && portalPathAliasKey(v.path) === portalPathAliasKey(path)
  )
  const parentPath = tab && tab.meta && tab.meta.portalParentPath
  if (parentPath) {
    const hit = matchRoot(parentPath)
    if (hit && !portalTabsMatch(hit, tab)) {
      return hit
    }
  }
  if (!tab || portalQueryBucket(tab) !== 'child') {
    return null
  }
  const samePathRoot = matchRoot(tab.path)
  if (samePathRoot && !portalTabsMatch(samePathRoot, tab)) {
    return samePathRoot
  }
  let best = null
  let bestLen = -1
  for (let i = 0; i < list.length; i++) {
    const v = list[i]
    if (!v || portalQueryBucket(v) !== 'root' || portalTabsMatch(v, tab)) {
      continue
    }
    if (!isPortalPathDescendant(tab.path, v.path)
      && portalPathAliasKey(v.path) !== portalPathAliasKey(tab.path)) {
      continue
    }
    const len = portalPathAliasKey(v.path).length
    if (len > bestLen) {
      best = v
      bestLen = len
    }
  }
  return best
}

export function portalPathAliasKey(path) {
  return String(path || '').replace(/\/index\/?$/, '').replace(/\/$/, '')
}

/** 列表 vs 带 ?/# 的子页：同一 path 拆成两个底栏页签（对齐通知公告 / 通知详情） */
export function portalQueryBucket(view) {
  if (view && view.meta && view.meta.portalChild) {
    return 'child'
  }
  const query = (view && view.query) || {}
  if (query._jump_child) {
    return 'child'
  }
  const keys = Object.keys(query).filter(k => {
    if (PORTAL_INTERNAL_QUERY[k]) {
      return false
    }
    const val = query[k]
    return val != null && val !== ''
  })
  const hash = String((view && view.hash) || '').replace(/^#/, '')
  return (keys.length || hash) ? 'child' : 'root'
}

export function portalTabKey(view) {
  const p = portalPathAliasKey(view && view.path)
  if (!/^\/portal\//.test(p)) {
    return p
  }
  const hashPath = String((view && view.hash) || '').replace(/^#/, '').split('?')[0]
  if (hashPath) {
    return p + '#' + hashPath
  }
  return p + (portalQueryBucket(view) === 'child' ? '?*' : '')
}

export function portalTabsMatch(a, b) {
  if (!a || !b) {
    return false
  }
  if (!/^\/portal\//.test(a.path || '')) {
    return portalPathAliasKey(a.path) === portalPathAliasKey(b.path)
  }
  return portalTabKey(a) === portalTabKey(b)
}

/** 子路径（含查询参数页）仍算同一菜单：/api/apply/detail 属于 /api/apply */
export function isPortalPathDescendant(childPath, parentPath) {
  const child = portalPathAliasKey(childPath)
  const parent = portalPathAliasKey(parentPath)
  if (!child || !parent) {
    return false
  }
  if (child === parent) {
    return true
  }
  const childClient = parsePortalClientId(child)
  if (!childClient || childClient !== parsePortalClientId(parent)) {
    return false
  }
  return child.startsWith(parent + '/')
}

function findPathLinkByHttp(pathLinkMap, httpUrl) {
  const want = normalizeHttpForMatch(httpUrl)
  if (!want) {
    return null
  }
  const wantPath = pathnameOnly(want)
  // 路径太短不做模糊，避免误伤若依
  if (!wantPath || wantPath.length < 8) {
    return null
  }
  const keys = Object.keys(pathLinkMap || {})
  for (let i = 0; i < keys.length; i++) {
    const entry = pathLinkMap[keys[i]]
    if (!entry || !entry.link) {
      continue
    }
    const got = normalizeHttpForMatch(entry.link)
    if (!got) {
      continue
    }
    if (got === want) {
      return entry
    }
    const gotPath = pathnameOnly(got)
    if (gotPath && gotPath === wantPath) {
      return entry
    }
  }
  return null
}

function normalizeHttpForMatch(url) {
  const raw = unwrapDirectHttpIframeLink(url) || url
  if (!raw || !/^https?:\/\//i.test(raw)) {
    return ''
  }
  return String(raw).replace(/\/+$/, '').toLowerCase()
}

function pathnameOnly(httpUrl) {
  try {
    return new URL(httpUrl).pathname.replace(/\/+$/, '').toLowerCase()
  } catch (e) {
    return ''
  }
}

/**
 * 门户壳 rest → 业务 http：
 * - 新：192.168.240.12794200[/path]（点分 IP + 9 + 端口，避免 Vue Router 把 :4200 当参数）
 * - 旧：15/192/168/240/126/43061/... 或 192/168/.../127/4200/...
 */
export function slashIpPortRestToHttp(rest) {
  const raw0 = String(rest || '').replace(/^\/+/, '')
  // 壳内 SPA：.../__hash__/d3OtherDept/d2AlterRecord → #/d3OtherDept/d2AlterRecord
  const hashMarker = '__hash__/'
  let spaHash = ''
  let work = raw0
  const markerAt = work.indexOf(hashMarker)
  if (markerAt >= 0) {
    const before = work.substring(0, markerAt).replace(/\/$/, '')
    spaHash = '#/' + work.substring(markerAt + hashMarker.length).replace(/^\/+/, '')
    work = before
  }
  const hashIdx = work.indexOf('#')
  const hashPart = hashIdx >= 0 ? work.substring(hashIdx) : ''
  const noHash = hashIdx >= 0 ? work.substring(0, hashIdx) : work
  const qIdx = noHash.indexOf('?')
  const searchPart = qIdx >= 0 ? noHash.substring(qIdx) : ''
  const pathPart = qIdx >= 0 ? noHash.substring(0, qIdx) : noHash
  const built = slashIpPortRestToHttpPath(pathPart)
  if (!built) {
    return ''
  }
  // SPA hash 前补 /，保证还原为规范的 http://host:port[/path]/#/... 形式
  return built.replace(/\/$/, '') + (spaHash ? '/' : '') + searchPart + (spaHash || hashPart)
}

function slashIpPortRestToHttpPath(rest) {
  const raw0 = String(rest || '').replace(/^\/+/, '')
  // 先认点分 IP9port（勿先把点改成 /）
  {
    const re9 = /(\d{1,3}\.\d{1,3}\.\d{1,3}\.\d{1,3})9(\d{2,5})(?=\/|$)/g
    let m
    let best9 = null
    while ((m = re9.exec(raw0)) !== null) {
      const parts = m[1].split('.').map(Number)
      const port = Number(m[2])
      if (parts.some(x => x > 255) || port <= 255) {
        continue
      }
      const after = raw0.substring(m.index + m[0].length).replace(/^\/+/, '')
      best9 = { host: m[1], port, path: after }
    }
    if (best9) {
      return best9.path
        ? `http://${best9.host}:${best9.port}/${best9.path}`
        : `http://${best9.host}:${best9.port}/`
    }
  }
  let raw = raw0.replace(/:/g, '/')
  raw = raw.replace(/(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})/g, '$1/$2/$3/$4')
  const re = /(\d{1,3})\/(\d{1,3})\/(\d{1,3})\/(\d{1,3})\/(\d{2,5})(?=\/|$)/g
  let m
  let best = null
  while ((m = re.exec(raw)) !== null) {
    const a = Number(m[1])
    const b = Number(m[2])
    const c = Number(m[3])
    const d = Number(m[4])
    const port = Number(m[5])
    if (a > 255 || b > 255 || c > 255 || d > 255 || port <= 255) {
      re.lastIndex = m.index + String(m[1]).length + 1
      continue
    }
    const after = raw.substring(m.index + m[0].length).replace(/^\/+/, '')
    best = { host: `${a}.${b}.${c}.${d}`, port, path: after }
  }
  if (!best) {
    return ''
  }
  return best.path
    ? `http://${best.host}:${best.port}/${best.path}`
    : `http://${best.host}:${best.port}/`
}

/**
 * 若 link 被误套成 {mes}/#/192/168/.../4200/...，还原成原始 http 直链。
 * 纯 http（无 /#/）原样返回；若依 hash（非 IP:port）不动。
 */
export function unwrapDirectHttpIframeLink(link) {
  if (!link) {
    return link
  }
  const s = String(link)
  if (/^https?:\/\//i.test(s) && s.indexOf('/#/') < 0 && s.indexOf('#') < 0) {
    return s
  }
  const hashIdx = s.indexOf('/#/')
  const hashIdx2 = hashIdx >= 0 ? hashIdx : s.indexOf('#')
  if (hashIdx2 < 0) {
    return s
  }
  const hashPart = s.substring(hashIdx2).replace(/^\/?#\/?/, '').replace(/:/g, '/')
  const asHttp = slashIpPortRestToHttp(hashPart)
  return asHttp || s
}

function mergeRouteQueryHash(httpUrl, route) {
  if (!httpUrl || !route) {
    return httpUrl
  }
  try {
    const u = new URL(httpUrl)
    const query = route.query || {}
    Object.keys(query).forEach(key => {
      if (PORTAL_INTERNAL_QUERY[key]) {
        return
      }
      const val = query[key]
      if (val == null || val === '') {
        return
      }
      u.searchParams.set(key, Array.isArray(val) ? String(val[0]) : String(val))
    })
    if (route.hash) {
      u.hash = String(route.hash).indexOf('#') === 0 ? String(route.hash).slice(1) : String(route.hash)
    }
    return u.toString()
  } catch (e) {
    return httpUrl
  }
}

function encodePureHttpToShell(httpUrl) {
  let s = String(httpUrl || '').trim()
  // SPA hash（#/xxx）编进壳 path：.../__hash__/xxx，否则地址栏/回退都会丢路由
  let spaHash = ''
  const hashPos = s.indexOf('#')
  if (hashPos >= 0) {
    spaHash = s.substring(hashPos + 1).replace(/^\/+/, '')
    s = s.substring(0, hashPos)
  }
  const qPos = s.indexOf('?')
  if (qPos >= 0) {
    s = s.substring(0, qPos)
  }
  let shell = ''
  // 点分 IP + 显式端口 → 192/168/240/127/4200[/path]（纯斜杠，避免壳 path 里出现 :4200 触发 Vue Router 动态参数）
  try {
    const withProto = /^https?:\/\//i.test(s) ? s : (/^\d{1,3}(\.\d{1,3}){3}(:\d+)?(\/|$)/.test(s) ? `http://${s}` : '')
    if (withProto) {
      const u = new URL(withProto)
      if (/^\d{1,3}(\.\d{1,3}){3}$/.test(u.hostname) && u.port) {
        const hostSlash = u.hostname.replace(/\./g, '/')
        const path = (u.pathname || '/').replace(/^\/+/, '').replace(/\/$/, '')
        shell = `${hostSlash}/${u.port}${path ? `/${path}` : ''}`
      }
    }
  } catch (e) { /* fallback */ }
  if (!shell) {
    shell = s
      .replace(/^https?:\/\//i, '')
      .replace(/^www\./i, '')
      .replace(/\./g, '/')
      .replace(/:/g, '/')
      .replace(/\/+/g, '/')
      .replace(/\/$/, '')
  }
  if (spaHash) {
    shell = `${shell.replace(/\/$/, '')}/__hash__/${spaHash.replace(/^\/+/, '')}`
  }
  return shell
}

/** 门户壳 path：业务直链 http → 192/168/240/127/4200/...（纯斜杠；旧 点+9 编码仍可解码） */
export function encodeHttpToMesPath(httpUrl) {
  const raw = String(httpUrl || '')
  const unwrapped = unwrapDirectHttpIframeLink(raw)
  if (unwrapped && /^https?:\/\//i.test(unwrapped) && unwrapped.indexOf('#') < 0) {
    return encodePureHttpToShell(unwrapped)
  }
  return encodePureHttpToShell(raw)
}

/** 业务页 http（含子路径、?、#）→ JUMP 地址栏 location；SPA # 编进 path 的 __hash__/，不依赖 Vue hash */
export function httpUrlToPortalLocation(clientId, httpUrl) {
  if (!clientId || !httpUrl) {
    return null
  }
  try {
    const shell = encodePureHttpToShell(String(httpUrl))
    if (!shell) {
      return null
    }
    const u = new URL(String(httpUrl))
    const query = {}
    const search = String(u.search || '').replace(/^\?/, '')
    if (search) {
      search.split('&').forEach(pair => {
        if (!pair) {
          return
        }
        const i = pair.indexOf('=')
        const k = decodeURIComponent(i < 0 ? pair : pair.slice(0, i).replace(/\+/g, ' '))
        const v = i < 0 ? '' : decodeURIComponent(pair.slice(i + 1).replace(/\+/g, ' '))
        if (k && !PORTAL_INTERNAL_QUERY[k]) {
          query[k] = v
        }
      })
    }
    return {
      path: (`/portal/${clientId}/${shell}`).replace(/\/{2,}/g, '/'),
      query
    }
  } catch (e) {
    return null
  }
}

/** rest 是否其实是 systemUrl 自己被点改斜杠（错误书签） */
export function isEncodedSystemUrlRest(rest, systemUrl) {
  if (!rest || !systemUrl) {
    return false
  }
  const enc = encodePureHttpToShell(String(systemUrl).replace(/\/#\/.*$/, '').replace(/#.*$/, ''))
  if (!enc) {
    return false
  }
  const r = String(rest).replace(/\/index$/, '').replace(/\/$/, '')
  return r === enc || r.startsWith(enc + '/')
}

export function extractPortalMenuRest(path, clientId) {
  if (!path || !clientId) {
    return ''
  }
  const prefix = `/portal/${clientId}/`
  if (!path.startsWith(prefix)) {
    return ''
  }
  return path.substring(prefix.length).replace(/^\/+/, '').replace(/\/index$/, '')
}

function resolveSystemUrl(systemList, clientId) {
  if (!clientId || !systemList || !systemList.length) {
    return ''
  }
  const hit = systemList.find(item => item && item.clientId === clientId)
  const url = (hit && (hit.systemUrl || hit.homePageUrl)) || ''
  return String(url || '').replace(/\/+$/, '')
}

function joinUrl(base, rest) {
  const b = String(base || '').replace(/\/+$/, '')
  let r = String(rest || '').replace(/^\/+/, '')
  if (!b) {
    return r
  }
  if (!r) {
    return b
  }
  if (/^https?:\/\//i.test(r)) {
    r = r
      .replace(/^https?:\/\//i, '')
      .replace(/^www\./i, '')
      .replace(/\./g, '/')
      .replace(/:/g, '/')
  } else {
    r = r.replace(/:/g, '/')
  }
  return `${b}/#/${r}`
}

/**
 * 非法门户 path / 旧 m{id} 短码 → 改成与 MES #/ 后一致的路径。
 */
export function resolvePortalShortPathAlias(path, pathLinkMap) {
  if (!path || !path.startsWith('/portal/')) {
    return null
  }
  // 旧包：嵌了 http://
  const embedded = resolvePortalEmbeddedHttpAlias(path, pathLinkMap)
  if (embedded) {
    return embedded
  }
  // 旧包：/portal/x/15/m221256 → /portal/x/15/192/168/...
  const legacy = resolvePortalLegacyMenuIdAlias(path, pathLinkMap)
  if (legacy) {
    return legacy
  }
  // 非法冒号：点分 IP:端口 → 纯斜杠（IP 的点也换成 /），与 encodePureHttpToShell 一致
  if (/(\d{1,3}(?:\.\d{1,3}){3}):(\d{2,5})/.test(path)) {
    return path.replace(/(\d{1,3}(?:\.\d{1,3}){3}):(\d{2,5})/g, (m, ip, port) =>
      ip.replace(/\./g, '/') + '/' + port)
  }
  if (/:\d+/.test(path)) {
    return path.replace(/:/g, '/')
  }
  return null
}

/** /portal/client/.../m123 → 正式 MES 对齐 path */
export function resolvePortalLegacyMenuIdAlias(path, pathLinkMap) {
  const m = String(path || '').match(/^\/portal\/([a-zA-Z][a-zA-Z0-9_-]*)\/(?:.*\/)?(m\d+)(?:\/index)?$/i)
  if (!m || !pathLinkMap) {
    return null
  }
  const clientId = m[1]
  const shortKey = `/portal/${clientId}/${m[2]}`
  const entry = pathLinkMap[shortKey] || pathLinkMap[path]
  if (entry && entry.canonicalPath && entry.canonicalPath !== path) {
    return entry.canonicalPath
  }
  return null
}

/** /portal/client/http://host/... → 改成与 MES 一致的 /portal/client/15/192/... 路径 */
export function resolvePortalEmbeddedHttpAlias(path, pathLinkMap) {
  const match = String(path || '').match(/^\/portal\/([a-zA-Z][a-zA-Z0-9_-]*)\/(https?:\/\/.+)$/i)
  if (!match || !pathLinkMap) {
    return null
  }
  const clientId = match[1]
  const camstarHttp = match[2]
  const inner = encodeHttpToMesPath(camstarHttp)
  const prefix = `/portal/${clientId}/`
  const preferred = `${prefix}${inner}`
  if (pathLinkMap[preferred]) {
    return preferred
  }
  const keys = Object.keys(pathLinkMap)
  let fallback = null
  for (let i = 0; i < keys.length; i++) {
    const key = keys[i]
    if (!key.startsWith(prefix) || /https?:\/\//i.test(key) || /\/m\d+(\/|$)/.test(key)) {
      continue
    }
    const item = pathLinkMap[key]
    const link = item && item.link
    if (!link) {
      continue
    }
    if (link === camstarHttp || link.indexOf(inner) >= 0 || key.indexOf(inner) >= 0) {
      if (key.indexOf(inner) >= 0) {
        return key
      }
      fallback = fallback || key
    }
  }
  return fallback
}

function sanitizeMesCamstarHash(hashPart) {
  // 只把端口冒号改成 /；保留 15/ 等目录前缀（4200 原生挂在工艺管理下时需要）
  return String(hashPart || '').replace(/:/g, '/')
}

/**
 * 系统明细里的 IP:端口 → 当前门户主机上的 nginx 映射端口。没填 nginx 端口的行不参与。
 */
let bizProxyOriginMap = Object.create(null)

export function applyBizProxyOrigins(rows) {
  const next = Object.create(null)
  const portalHost = window.location.hostname
  const protocol = window.location.protocol
  ;(rows || []).forEach(row => {
    const ip = String((row && row.ip) || '').trim()
    const port = row && row.port
    const nginxPort = row && row.nginxPort
    if (!ip || port == null || port === '' || nginxPort == null || nginxPort === '') {
      return
    }
    next[ip + ':' + port] = protocol + '//' + portalHost + ':' + nginxPort
  })
  bizProxyOriginMap = next
}

export function remapSubsystemProxyOrigin(url) {
  if (!url || !/^https?:\/\//i.test(String(url))) {
    return url
  }
  try {
    const parsed = new URL(String(url), window.location.origin)
    const proxyOrigin = bizProxyOriginMap[parsed.host]
    if (proxyOrigin && proxyOrigin !== parsed.origin) {
      return proxyOrigin + parsed.pathname + parsed.search + parsed.hash
    }
  } catch (e) {
    // 非法 URL 原样返回，交由原有逻辑处理
  }
  return url
}

/**
 * 纯 http(s) 直链原样返回（Camstar 直开，命中代理映射表时改走 129）；误套 mes/#/IP:port 时解套。
 * 带 /#/ 的若依/MES link 保持清洗端口冒号（base 命中映射表时改走 129）。
 */
export function normalizeSubsystemIframeLink(link, clientId) {
  if (!link) {
    return link
  }
  const unwrapped = unwrapDirectHttpIframeLink(link)
  if (/^https?:\/\//i.test(unwrapped) && unwrapped.indexOf('/#/') < 0 && unwrapped.indexOf('#') < 0) {
    return remapSubsystemProxyOrigin(unwrapped)
  }
  if (!clientId) {
    return remapSubsystemProxyOrigin(link)
  }
  const hashIndex = link.indexOf('/#/')
  if (hashIndex < 0) {
    return remapSubsystemProxyOrigin(link)
  }
  const base = link.substring(0, hashIndex)
  let hashPart = link.substring(hashIndex)
  if (/\/\d+\/\d+\/\d+\/\d+/.test(hashPart) || /:\d+/.test(hashPart)) {
    hashPart = sanitizeMesCamstarHash(hashPart)
  }
  try {
    const parsed = new URL(link, window.location.origin)
    if (parsed.origin !== window.location.origin) {
      return remapSubsystemProxyOrigin(base) + hashPart
    }
  } catch (e) {
    return remapSubsystemProxyOrigin(base) + hashPart
  }
  return remapSubsystemProxyOrigin(base) + hashPart
}

/**
 * pathLinkMap 中菜单 canonical 路径以 /index 结尾，无 /index 的为别名。
 * 访问别名时重定向到 canonical，保证 PortalFrame 与 iframe 链接一致。
 */
export function shouldNormalizePortalPath(path, pathLinkMap) {
  if (!path || !pathLinkMap || !pathLinkMap[path]) {
    return false
  }
  if (path.endsWith('/index')) {
    return false
  }
  const canonical = `${path.replace(/\/$/, '')}/index`
  return !!pathLinkMap[canonical]
}

export function resolveCanonicalPortalPath(path, pathLinkMap) {
  if (!path) {
    return path
  }
  if (path.endsWith('/index') && pathLinkMap && pathLinkMap[path]) {
    return path
  }
  const canonical = `${path.replace(/\/$/, '')}/index`
  if (pathLinkMap && pathLinkMap[canonical]) {
    return canonical
  }
  return path
}
