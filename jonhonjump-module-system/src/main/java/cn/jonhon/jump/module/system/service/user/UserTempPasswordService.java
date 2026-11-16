package cn.jonhon.jump.module.system.service.user;

import cn.jonhon.jump.framework.common.pojo.PageResult;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordCreateReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordCreateRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordPageReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordTargetListRespVO;

/**
 * 用户临时登录密码 Service（限时代理授权）
 *
 * <p>管理员按数据权限勾选的部门申请限时登录密码。明文在未过期且未作废时可再次查看，
 * 过期或作废后清空。用户本人密码不受影响。登录时在原密码校验失败后兜底尝试临时密码。
 */
public interface UserTempPasswordService {

    /**
     * 申请临时密码：校验目标在管辖范围内，作废该用户旧的临时密码，生成新密码
     *
     * @return 明文密码 + 过期时间。未过期前可在申请记录中再次查看
     */
    UserTempPasswordCreateRespVO createTempPassword(UserTempPasswordCreateReqVO reqVO);

    /** 作废自己申请的、仍有效的临时密码 */
    void revokeTempPassword(Long id);

    /** 申请人自己的申请记录分页 */
    PageResult<UserTempPasswordRespVO> getTempPasswordPage(UserTempPasswordPageReqVO reqVO);

    /** 数据权限勾选部门内、可作为临时密码目标的启用用户，含人数 */
    UserTempPasswordTargetListRespVO getManageableUserList(String keyword);

    /**
     * 登录兜底校验：目标用户存在未过期、未作废的临时密码且与 rawPassword 匹配。
     * 命中即记录使用并返回 true；未命中/已过期返回 false（走原密码逻辑）。
     */
    boolean matchesActivePassword(Long userId, String rawPassword);

}
