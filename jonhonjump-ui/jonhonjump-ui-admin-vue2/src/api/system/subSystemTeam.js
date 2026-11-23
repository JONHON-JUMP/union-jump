import request from '@/utils/request'
import { getSubSystemClientSimpleList } from '@/api/system/subSystemUsers'

export { getSubSystemClientSimpleList }

export function getSubSystemTeamPage(query) {
  return request({
    url: '/system/sub-system-team/page',
    method: 'get',
    params: query
  })
}

export function getSubSystemTeam(id) {
  return request({
    url: '/system/sub-system-team/get?id=' + id,
    method: 'get'
  })
}

export function createSubSystemTeam(data) {
  return request({
    url: '/system/sub-system-team/create',
    method: 'post',
    data: data
  })
}

export function updateSubSystemTeam(data) {
  return request({
    url: '/system/sub-system-team/update',
    method: 'put',
    data: data
  })
}

export function deleteSubSystemTeam(id) {
  return request({
    url: '/system/sub-system-team/delete?id=' + id,
    method: 'delete'
  })
}

export function deleteSubSystemTeamList(ids) {
  return request({
    url: '/system/sub-system-team/delete-list?ids=' + ids.join(','),
    method: 'delete'
  })
}

export function getSubSystemTeamUserSimpleList(subSystemId) {
  return request({
    url: '/system/sub-system-team/user-simple-list',
    method: 'get',
    params: { subSystemId }
  })
}

/** 查询外部系统已有班组（编码 + 名称），用于【关联外部】选择 */
export function getExternalTeamList(data) {
  return request({
    url: '/system/sub-system-team/external-team-list',
    method: 'post',
    data: data
  })
}

/** 关联/解除外部班组：externalTeamCode 空 = 解除（编码保留） */
export function bindExternalTeam(id, externalTeamCode) {
  return request({
    url: '/system/sub-system-team/bind-external-team',
    method: 'put',
    params: { id, externalTeamCode }
  })
}

/** 按系统叶子导出班组。workshopCode 空表示系统级叶子 */
export function exportSubSystemTeam(params) {
  return request({
    url: '/system/sub-system-team/export-excel',
    method: 'get',
    params: params,
    responseType: 'blob'
  })
}

/** 下载外部系统班组导入模板 */
export function importSubSystemTeamTemplate() {
  return request({
    url: '/system/sub-system-team/get-import-template',
    method: 'get',
    responseType: 'blob'
  })
}
