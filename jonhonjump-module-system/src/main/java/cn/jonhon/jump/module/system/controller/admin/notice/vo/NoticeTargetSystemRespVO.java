package cn.jonhon.jump.module.system.controller.admin.notice.vo;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Schema(description = "管理后台 - 通知可发布的系统叶子")
@Data
public class NoticeTargetSystemRespVO {

    @Schema(description = "所属业务系统编号", example = "1")
    private Long subSystemId;

    @Schema(description = "系统叶子编号，对应业务用户的车间。没有车间叶子时为空")
    private String workshopCode;

    @Schema(description = "叶子名称", example = "宇航滤波(3507)")
    private String name;

}
