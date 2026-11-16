import request from '@/utils/request'

/** 可作为临时密码目标的用户（管辖范围内业务人员对应的 JUMP 账号） */
export function getManageableUserList(keyword) {
  return request({
    url: '/system/user-temp-password/manageable-users',
    method: 'get',
    params: { keyword }
  })
}

/** 申请临时密码（明文仅本次返回） */
export function createTempPassword(data) {
  return request({
    url: '/system/user-temp-password/create',
    method: 'post',
    data: data
  })
}

/** 我的申请记录分页 */
export function getTempPasswordPage(params) {
  return request({
    url: '/system/user-temp-password/page',
    method: 'get',
    params: params
  })
}

/** 作废仍有效的临时密码 */
export function revokeTempPassword(id) {
  return request({
    url: '/system/user-temp-password/revoke',
    method: 'put',
    params: { id }
  })
}
