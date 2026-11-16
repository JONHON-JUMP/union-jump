package cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword;

import cn.jonhon.jump.framework.common.pojo.PageParam;
import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Schema(description = "管理后台 - 用户临时密码分页 Request VO")
@Data
@EqualsAndHashCode(callSuper = true)
public class UserTempPasswordPageReqVO extends PageParam {
}
