package cn.jonhon.jump.module.system.controller.admin.user;

import cn.jonhon.jump.framework.common.pojo.CommonResult;
import cn.jonhon.jump.framework.common.pojo.PageResult;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordCreateReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordCreateRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordPageReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordTargetListRespVO;
import cn.jonhon.jump.module.system.service.user.UserTempPasswordService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;

import javax.annotation.Resource;
import javax.validation.Valid;

import static cn.jonhon.jump.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 用户临时登录密码")
@RestController
@RequestMapping("/system/user-temp-password")
@Validated
public class UserTempPasswordController {

    @Resource
    private UserTempPasswordService userTempPasswordService;

    @GetMapping("/manageable-users")
    @Operation(summary = "可作为临时密码目标的用户（按数据权限可见部门）")
    @Parameter(name = "keyword", description = "用户名/姓名/工号关键字")
    @PreAuthorize("@ss.hasPermission('system:user-temp-password:query')")
    public CommonResult<UserTempPasswordTargetListRespVO> getManageableUserList(
            @RequestParam(value = "keyword", required = false) String keyword) {
        return success(userTempPasswordService.getManageableUserList(keyword));
    }

    @PostMapping("/create")
    @Operation(summary = "申请临时密码（未过期前可在记录中再次查看）")
    @PreAuthorize("@ss.hasPermission('system:user-temp-password:create')")
    public CommonResult<UserTempPasswordCreateRespVO> createTempPassword(@Valid @RequestBody UserTempPasswordCreateReqVO reqVO) {
        return success(userTempPasswordService.createTempPassword(reqVO));
    }

    @GetMapping("/page")
    @Operation(summary = "我的临时密码申请记录分页")
    @PreAuthorize("@ss.hasPermission('system:user-temp-password:query')")
    public CommonResult<PageResult<UserTempPasswordRespVO>> getTempPasswordPage(@Valid UserTempPasswordPageReqVO pageReqVO) {
        return success(userTempPasswordService.getTempPasswordPage(pageReqVO));
    }

    @PutMapping("/revoke")
    @Operation(summary = "作废仍有效的临时密码")
    @Parameter(name = "id", description = "记录编号", required = true)
    @PreAuthorize("@ss.hasPermission('system:user-temp-password:revoke')")
    public CommonResult<Boolean> revokeTempPassword(@RequestParam("id") Long id) {
        userTempPasswordService.revokeTempPassword(id);
        return success(true);
    }

}
