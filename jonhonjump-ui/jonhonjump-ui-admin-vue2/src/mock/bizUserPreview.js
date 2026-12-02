/** 本地预览业务用户管理。只在开发环境、且地址是 /preview/biz-user 时生效。 */

const CLIENTS = [
  { id: 1, name: 'MES', clientId: 'mes', userCount: 4, workshopScopeEnabled: true },
  { id: 2, name: 'EAM', clientId: 'eam', userCount: 1, workshopScopeEnabled: true }
]

const WORKSHOPS = [
  { id: 1, subSystemId: 1, workshopCode: '4200', workshopName: '连接器一车间' },
  { id: 2, subSystemId: 1, workshopCode: '4201', workshopName: '连接器二车间' },
  { id: 3, subSystemId: 2, workshopCode: '5100', workshopName: '设备车间' }
]

const TEAMS = [
  { id: 1, subSystemId: 1, teamCode: 'T001', teamName: '甲班', workshopCode: '4200' },
  { id: 2, subSystemId: 1, teamCode: 'T002', teamName: '乙班', workshopCode: '4200' },
  { id: 3, subSystemId: 1, teamCode: 'T003', teamName: '丙班', workshopCode: '4201' },
  { id: 4, subSystemId: 2, teamCode: 'E001', teamName: '维修班', workshopCode: '5100' }
]

const ROLES = [
  { id: 11, subSystemId: 1, name: '操作员', code: 'op', workshopCode: '4200' },
  { id: 12, subSystemId: 1, name: '班组长', code: 'lead', workshopCode: '4200' },
  { id: 13, subSystemId: 1, name: '质检员', code: 'qc', workshopCode: '4201' },
  { id: 21, subSystemId: 2, name: '设备员', code: 'eam', workshopCode: '5100' }
]

const USERS = [
  user(1001, 1, '4200_1001', '张三', '4200', 'T001', '甲班', [11, 12], '操作员、班组长'),
  user(1002, 1, '4200_1002', '李四', '4200', 'T001', '甲班', [11], '操作员'),
  user(1003, 1, '4200_1003', '王五', '4200', 'T002', '乙班', [13], '质检员'),
  user(1004, 1, '4201_1004', '赵六', '4201', 'T003', '丙班', [11, 13], '操作员、质检员'),
  user(2001, 2, '5100_2001', '钱七', '5100', 'E001', '维修班', [21], '设备员')
]

function user(id, subSystemId, username, nickname, workshopId, teamId, teamName, roleIds, roleNames) {
  return {
    id,
    subSystemId,
    username,
    nickname,
    workshopId,
    teamId,
    teamName,
    roleIds,
    roleNames,
    cardNo: 'C' + id,
    erpNo: 'E' + id,
    status: '0',
    mainUserId: id,
    employeeRegistered: id === 1002 ? '0' : '1',
    remark: '',
    createTime: '2026-11-25 09:00:00'
  }
}

export function isBizUserPreview() {
  return process.env.NODE_ENV === 'development'
    && typeof window !== 'undefined'
    && window.location.pathname.indexOf('/preview/biz-') === 0
}

function queryOf(config) {
  const query = {}
  const raw = String((config && config.url) || '')
  const index = raw.indexOf('?')
  if (index < 0) {
    return query
  }
  raw.slice(index + 1).split('&').forEach(pair => {
    if (!pair) {
      return
    }
    const eq = pair.indexOf('=')
    const key = decodeURIComponent(eq < 0 ? pair : pair.slice(0, eq))
    const value = decodeURIComponent(eq < 0 ? '' : pair.slice(eq + 1))
    query[key] = value
  })
  return query
}

function pathOf(config) {
  return String((config && config.url) || '').split('?')[0]
}

function sameId(left, right) {
  return String(left) == String(right)
}

function pageUsers(query) {
  let rows = USERS.slice()
  if (query.subSystemId) {
    rows = rows.filter(item => sameId(item.subSystemId, query.subSystemId))
  }
  if (query.workshopId) {
    rows = rows.filter(item => item.workshopId === query.workshopId)
  }
  if (query.teamId) {
    rows = rows.filter(item => item.teamId === query.teamId)
  }
  if (query.roleId) {
    rows = rows.filter(item => (item.roleIds || []).some(id => sameId(id, query.roleId)))
  }
  if (query.username) {
    rows = rows.filter(item => String(item.username).indexOf(query.username) >= 0)
  }
  if (query.nickname) {
    rows = rows.filter(item => String(item.nickname).indexOf(query.nickname) >= 0)
  }
  const pageNo = Number(query.pageNo || 1)
  const pageSize = Number(query.pageSize || 10)
  const start = (pageNo - 1) * pageSize
  return { list: rows.slice(start, start + pageSize), total: rows.length }
}

function previewData(config) {
  const path = pathOf(config)
  const query = queryOf(config)
  if (path.indexOf('/system/sub-system-users/client-simple-list') >= 0) {
    return CLIENTS
  }
  if (path.indexOf('/system/sub-system-workshop/list') >= 0) {
    return WORKSHOPS
  }
  if (path.indexOf('/system/sub-system-users/team-simple-list') >= 0) {
    return TEAMS
      .filter(item => !query.subSystemId || sameId(item.subSystemId, query.subSystemId))
      .map(item => ({
        id: item.id,
        teamCode: item.teamCode,
        teamName: item.teamName,
        workshopCode: item.workshopCode
      }))
  }
  if (path.indexOf('/system/sub-system-users/role-simple-list') >= 0) {
    return ROLES
      .filter(item => !query.subSystemId || sameId(item.subSystemId, query.subSystemId))
      .map(item => ({
        id: item.id,
        name: item.name,
        code: item.code,
        workshopCode: item.workshopCode
      }))
  }
  if (path.indexOf('/system/sub-system-users/post-simple-list') >= 0) {
    return []
  }
  if (path.indexOf('/system/sub-system-users/page') >= 0) {
    return pageUsers(query)
  }
  if (path.indexOf('/system/sub-system-employee/registerable-apis') >= 0) {
    return []
  }
  if (path.indexOf('/system/sub-system-users/get') >= 0) {
    return USERS.find(item => sameId(item.id, query.id)) || null
  }
  if (path.indexOf('/system/sub-system-users/list-role-ids') >= 0) {
    const found = USERS.find(item => sameId(item.id, query.id))
    return found ? found.roleIds : []
  }
  if (path.indexOf('/system/sub-system-team/page') >= 0 || path.indexOf('/system/sub-system-role/page') >= 0) {
    return { list: [], total: 0 }
  }
  if (path.indexOf('/system/sub-system-team/user-simple-list') >= 0) {
    return [{ id: 1, nickname: '张三', username: 'zhangsan' }]
  }
  if (path.indexOf('/system/dict-data/type') >= 0 || path.indexOf('/system/dict-data/list') >= 0) {
    return [
      { label: '开启', value: '0' },
      { label: '关闭', value: '1' }
    ]
  }
  return []
}

function bodyOf(config) {
  const raw = config && config.data
  if (!raw) {
    return {}
  }
  if (typeof raw === 'string') {
    try {
      return JSON.parse(raw)
    } catch (e) {
      return {}
    }
  }
  return raw
}

function previewResult(config) {
  const path = pathOf(config)
  const body = bodyOf(config)
  const name = String(body.teamName || body.name || '')
  if ((path.indexOf('/sub-system-team/create') >= 0 || path.indexOf('/sub-system-role/create') >= 0) && name.indexOf('失败') >= 0) {
    return { code: 500, data: null, msg: '业务系统接口拒绝：模拟失败' }
  }
  if (path.indexOf('/sub-system-team/create') >= 0 && name.indexOf('未取到编码') >= 0) {
    return { code: 200, data: 9001, msg: '业务系统已新增班组，但没能取到班组编码。JUMP 已保存这条班组，班组编码为空。' }
  }
  if (path.indexOf('/sub-system-role/create') >= 0 && name.indexOf('推送失败') >= 0) {
    return { code: 200, data: 9002, msg: '本地角色已保存，但推送到业务系统失败：模拟失败。请到列表中重新注册，不要再次新建。' }
  }
  if (path.indexOf('/sub-system-users/update') >= 0 || path.indexOf('/sub-system-users/sync-user-account') >= 0) {
    return { code: 200, data: body.id || true, msg: '' }
  }
  if (path.indexOf('/sub-system-team/create') >= 0 || path.indexOf('/sub-system-role/create') >= 0) {
    return { code: 200, data: 9000, msg: '' }
  }
  return { code: 200, data: previewData(config), msg: '' }
}

export function bizUserPreviewAdapter(config) {
  const data = previewResult(config)
  return Promise.resolve({
    data,
    status: 200,
    statusText: 'OK',
    headers: {},
    config,
    request: { responseType: config.responseType || '' }
  })
}
