package cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 用户临时密码记录 VO")
@Data
public class UserTempPasswordRespVO {

    @Schema(description = "编号")
    private Long id;

    @Schema(description = "目标用户编号")
    private Long userId;

    @Schema(description = "目标用户名")
    private String username;

    @Schema(description = "目标用户姓名")
    private String nickname;

    @Schema(description = "临时密码明文。仅未过期且未作废时返回")
    private String plainPassword;

    @Schema(description = "有效时长（分钟）")
    private Integer durationMinutes;

    @Schema(description = "过期时间")
    private LocalDateTime expireTime;

    @Schema(description = "首次使用时间；空=还没人用过")
    private LocalDateTime usedTime;

    @Schema(description = "累计使用次数")
    private Integer usedCount;

    @Schema(description = "状态：1 有效 / 2 已作废；过期前端按 expireTime 判断")
    private Integer status;

    @Schema(description = "用途备注")
    private String remark;

    @Schema(description = "申请人编号（creator）")
    private Long creatorUserId;

    @Schema(description = "申请人姓名")
    private String creatorNickname;

    @Schema(description = "申请时间")
    private LocalDateTime createTime;

}
