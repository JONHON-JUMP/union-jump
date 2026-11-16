package cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

import java.time.LocalDateTime;

@Schema(description = "管理后台 - 用户临时密码申请结果 VO（明文仅本次返回）")
@Data
public class UserTempPasswordCreateRespVO {

    @Schema(description = "临时密码明文（仅本次返回，库中只存哈希）", example = "Tk3mN9qR2wLp")
    private String password;

    @Schema(description = "目标用户名（登录时用它）", example = "00682")
    private String username;

    @Schema(description = "目标用户姓名", example = "张三")
    private String nickname;

    @Schema(description = "过期时间")
    private LocalDateTime expireTime;

}
