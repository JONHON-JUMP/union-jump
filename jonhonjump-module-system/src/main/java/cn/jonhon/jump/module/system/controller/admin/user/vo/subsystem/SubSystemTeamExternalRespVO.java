package cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.experimental.Accessors;

@Schema(description = "管理后台 - 外部系统已有班组 Response VO")
@Data
@Accessors(chain = true)
public class SubSystemTeamExternalRespVO {

    @Schema(description = "外部班组编码（对方 TEAM 主键，关联后回写本地 team_code）")
    private String teamCode;

    @Schema(description = "外部班组名称")
    private String teamName;

}
