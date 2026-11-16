package cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.util.List;

@Schema(description = "管理后台 - 可申请临时密码的目标用户列表")
@Data
public class UserTempPasswordTargetListRespVO {

    @Schema(description = "数据权限范围内的人数（不含自己）")
    private Long total;

    @Schema(description = "当前下拉可选项")
    private List<UserTempPasswordTargetRespVO> list;

}
