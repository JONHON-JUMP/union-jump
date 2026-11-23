package cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import javax.validation.constraints.NotNull;

@Schema(description = "管理后台 - 查询外部系统已有班组的 Request VO")
@Data
public class SubSystemTeamExternalQueryReqVO {

    @Schema(description = "业务系统 ID（按其车间叶子的接口绑定解析查询目标）", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "业务系统不能为空")
    private Long subSystemId;

    @Schema(description = "车间编号", requiredMode = Schema.RequiredMode.REQUIRED)
    @NotNull(message = "车间编号不能为空")
    private String workshopCode;

}
