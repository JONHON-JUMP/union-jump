package cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotNull;
import javax.validation.constraints.Size;

@Schema(description = "管理后台 - 用户临时密码申请 Request VO")
@Data
public class UserTempPasswordCreateReqVO {

    @Schema(description = "目标用户编号", requiredMode = Schema.RequiredMode.REQUIRED, example = "1")
    @NotNull(message = "目标用户不能为空")
    private Long userId;

    @Schema(description = "有效时长（分钟）：30/60/90/180", requiredMode = Schema.RequiredMode.REQUIRED, example = "90")
    @NotNull(message = "有效时长不能为空")
    private Integer durationMinutes;

    @Schema(description = "用途备注（选填，审计用）", example = "用户出差无法登录，代为处理报工单")
    @Size(max = 200, message = "备注长度不能超过 200 个字符")
    private String remark;

}
