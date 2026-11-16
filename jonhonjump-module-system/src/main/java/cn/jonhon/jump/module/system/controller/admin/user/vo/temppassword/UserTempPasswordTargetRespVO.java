package cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 可申请临时密码的目标用户 VO（数据权限可见部门内的用户）")
@Data
public class UserTempPasswordTargetRespVO {

    @Schema(description = "用户编号")
    private Long userId;

    @Schema(description = "用户名（登录用）")
    private String username;

    @Schema(description = "姓名")
    private String nickname;

    @Schema(description = "工号")
    private String employeeNo;

    @Schema(description = "所属业务系统名（花名册归属）")
    private String systemName;

}
