package cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 创建班组结果")
@Data
public class SubSystemTeamCreateRespVO {

    @Schema(description = "班组编号")
    private Long id;

    @Schema(description = "已保存但未对上外部编码时的提示，空表示正常")
    private String warnMessage;

}
