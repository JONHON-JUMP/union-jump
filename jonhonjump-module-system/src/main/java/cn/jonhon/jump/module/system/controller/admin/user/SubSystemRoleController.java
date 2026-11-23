package cn.jonhon.jump.module.system.controller.admin.user;

import cn.hutool.core.util.StrUtil;
import cn.jonhon.jump.framework.apilog.core.annotation.ApiAccessLog;
import cn.jonhon.jump.framework.common.pojo.CommonResult;
import cn.jonhon.jump.framework.common.pojo.PageResult;
import cn.jonhon.jump.framework.excel.core.util.ExcelUtils;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.*;
import cn.jonhon.jump.module.system.service.user.SubSystemMetaImportService;
import cn.jonhon.jump.module.system.service.user.SubSystemRoleService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import javax.annotation.Resource;
import javax.servlet.http.HttpServletResponse;
import javax.validation.Valid;
import java.io.IOException;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.jonhon.jump.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.jonhon.jump.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 外部系统角色")
@RestController
@RequestMapping("/system/sub-system-role")
@Validated
public class SubSystemRoleController {

    @Resource
    private SubSystemRoleService subSystemRoleService;
    @Resource
    private SubSystemMetaImportService subSystemMetaImportService;

    @GetMapping("/page")
    @Operation(summary = "获得外部系统角色分页")
    @PreAuthorize("@ss.hasPermission('sub-system:role:list')")
    public CommonResult<PageResult<SubSystemRoleRespVO>> getSubSystemRolePage(@Valid SubSystemRolePageReqVO pageReqVO) {
        return success(subSystemRoleService.getSubSystemRolePage(pageReqVO));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "按系统叶子导出外部系统角色")
    @PreAuthorize("@ss.hasPermission('sub-system:role:list')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportExcel(@RequestParam("subSystemId") Long subSystemId,
                             @RequestParam(value = "workshopCode", required = false) String workshopCode,
                             HttpServletResponse response) throws IOException {
        List<SubSystemRoleExportExcelVO> rows = subSystemRoleService
                .getSubSystemRoleExportList(subSystemId, workshopCode).stream()
                .map(this::toRoleExcel)
                .collect(Collectors.toList());
        ExcelUtils.write(response, "业务角色.xls", "角色", SubSystemRoleExportExcelVO.class, rows);
    }

    @GetMapping("/get")
    @Operation(summary = "获得外部系统角色")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('sub-system:role:list')")
    public CommonResult<SubSystemRoleRespVO> getSubSystemRole(@RequestParam("id") Long id) {
        return success(subSystemRoleService.getSubSystemRole(id));
    }

    @PostMapping("/create")
    @Operation(summary = "创建外部系统角色")
    @PreAuthorize("@ss.hasPermission('sub-system:role:create')")
    public CommonResult<Long> createSubSystemRole(@Valid @RequestBody SubSystemRoleSaveReqVO createReqVO) {
        SubSystemRoleCreateRespVO created = subSystemRoleService.createSubSystemRole(createReqVO);
        CommonResult<Long> result = success(created.getId());
        if (StrUtil.isNotBlank(created.getWarning())) {
            result.setMsg(created.getWarning());
        }
        return result;
    }

    @PutMapping("/update")
    @Operation(summary = "更新外部系统角色")
    @PreAuthorize("@ss.hasPermission('sub-system:role:update')")
    public CommonResult<Boolean> updateSubSystemRole(@Valid @RequestBody SubSystemRoleSaveReqVO updateReqVO) {
        subSystemRoleService.updateSubSystemRole(updateReqVO);
        return success(true);
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除外部系统角色")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('sub-system:role:delete')")
    public CommonResult<Boolean> deleteSubSystemRole(@RequestParam("id") Long id) {
        subSystemRoleService.deleteSubSystemRole(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除外部系统角色")
    @Parameter(name = "ids", description = "编号列表", required = true)
    @PreAuthorize("@ss.hasPermission('sub-system:role:delete')")
    public CommonResult<Boolean> deleteSubSystemRoleList(@RequestParam("ids") List<Long> ids) {
        subSystemRoleService.deleteSubSystemRoleList(ids);
        return success(true);
    }

    @PutMapping("/update-status")
    @Operation(summary = "修改外部系统角色状态")
    @PreAuthorize("@ss.hasPermission('sub-system:role:update')")
    public CommonResult<Boolean> updateSubSystemRoleStatus(@RequestParam("id") Long id,
                                                           @RequestParam("status") Integer status) {
        subSystemRoleService.updateSubSystemRoleStatus(id, status);
        return success(true);
    }

    @PutMapping("/update-register-status")
    @Operation(summary = "修改角色接口注册状态（0未注册 1已注册；人工在对方系统建过可标已注册，改回未注册可重推）")
    @PreAuthorize("@ss.hasPermission('sub-system:role:update')")
    public CommonResult<Boolean> updateSubSystemRoleRegisterStatus(@RequestParam("id") Long id,
                                                                   @RequestParam("roleRegistered") String roleRegistered) {
        subSystemRoleService.updateSubSystemRoleRegisterStatus(id, roleRegistered);
        return success(true);
    }

    @PostMapping("/register")
    @Operation(summary = "未注册角色调对方「角色新增」接口补注册（成功自动置已注册并回存外部 roleId）")
    @PreAuthorize("@ss.hasPermission('sub-system:role:update')")
    public CommonResult<Boolean> registerSubSystemRole(@RequestParam("id") Long id,
                                                       @Valid @RequestBody(required = false) SubSystemRoleRegisterReqVO reqVO) {
        String warning = subSystemRoleService.registerSubSystemRole(id,
                reqVO != null ? reqVO : new SubSystemRoleRegisterReqVO());
        CommonResult<Boolean> result = success(true);
        if (StrUtil.isNotBlank(warning)) {
            result.setMsg(warning);
        }
        return result;
    }

    @PostMapping("/external-role-list")
    @Operation(summary = "列出外部系统已有角色（角色名 + roleId）；传角色名时按名全系统补查，避免车间列表截断")
    @PreAuthorize("@ss.hasPermission('sub-system:role:list')")
    public CommonResult<List<SubSystemExternalRoleRespVO>> getExternalRoleList(
            @Valid @RequestBody SubSystemExternalRoleQueryReqVO reqVO) {
        return success(subSystemRoleService.getExternalRoleList(
                reqVO.getApiSubSystemId(), reqVO.getWorkshopCode(), reqVO.getRoleName()));
    }

    @PutMapping("/bind-external-role")
    @Operation(summary = "关联/解除外部系统角色（绑定外部 roleId，分配角色同步按 ID 上挂；传空解除）")
    @Parameters({
            @Parameter(name = "id", description = "本地角色编号", required = true),
            @Parameter(name = "externalRoleId", description = "外部角色 ID（空=解除关联）")
    })
    @PreAuthorize("@ss.hasPermission('sub-system:role:update')")
    public CommonResult<Boolean> bindExternalRole(@RequestParam("id") Long id,
                                                  @RequestParam(value = "externalRoleId", required = false) String externalRoleId) {
        subSystemRoleService.bindExternalRole(id, externalRoleId);
        return success(true);
    }

    @GetMapping("/menu-simple-list")
    @Operation(summary = "获得外部系统菜单精简列表")
    @PreAuthorize("@ss.hasPermission('sub-system:role:list')")
    public CommonResult<List<SubSystemMenuSimpleRespVO>> getMenuSimpleList(@RequestParam("subSystemId") Long subSystemId) {
        return success(subSystemRoleService.getMenuSimpleList(subSystemId));
    }

    @GetMapping("/list-role-menu-ids")
    @Operation(summary = "获得外部系统角色菜单编号列表")
    @PreAuthorize("@ss.hasPermission('sub-system:role:list')")
    public CommonResult<Set<Long>> getRoleMenuIds(@RequestParam("roleId") Long roleId) {
        return success(subSystemRoleService.getRoleMenuIds(roleId));
    }

    @PutMapping("/assign-role-menu")
    @Operation(summary = "分配外部系统角色菜单")
    @PreAuthorize("@ss.hasPermission('sub-system:role:update')")
    public CommonResult<Boolean> assignRoleMenu(@Valid @RequestBody SubSystemRoleAssignMenuReqVO reqVO) {
        subSystemRoleService.assignRoleMenu(reqVO);
        return success(true);
    }

    @PutMapping("/assign-role-data-scope")
    @Operation(summary = "分配外部系统角色数据权限")
    @PreAuthorize("@ss.hasPermission('sub-system:role:update')")
    public CommonResult<Boolean> assignRoleDataScope(@Valid @RequestBody SubSystemRoleAssignDataScopeReqVO reqVO) {
        subSystemRoleService.assignRoleDataScope(reqVO);
        return success(true);
    }

    @GetMapping("/get-import-template")
    @Operation(summary = "下载外部系统角色导入模板")
    @PreAuthorize("@ss.hasPermission('sub-system:role:create')")
    public void importTemplate(HttpServletResponse response) throws IOException {
        List<SubSystemRoleImportExcelVO> list = Arrays.asList(
                SubSystemRoleImportExcelVO.builder().name("普通角色").code("common")
                        .workshopCode("4200").sort(1).status(0).build()
        );
        ExcelUtils.write(response, "业务系统角色导入模板.xls", "角色", SubSystemRoleImportExcelVO.class, list);
    }

    @PostMapping("/import")
    @Operation(summary = "导入外部系统角色（须先选择已登记外部系统）")
    @Parameters({
            @Parameter(name = "subSystemId", description = "外部系统编号", required = true),
            @Parameter(name = "file", description = "Excel 文件", required = true),
            @Parameter(name = "updateSupport", description = "是否更新已存在", example = "false")
    })
    @PreAuthorize("@ss.hasPermission('sub-system:role:create')")
    public CommonResult<SubSystemUserImportRespVO> importExcel(
            @RequestParam("subSystemId") Long subSystemId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "updateSupport", required = false, defaultValue = "false") Boolean updateSupport
    ) throws Exception {
        List<SubSystemRoleImportExcelVO> list = ExcelUtils.read(file, SubSystemRoleImportExcelVO.class);
        return success(subSystemMetaImportService.importRoleList(subSystemId, list, Boolean.TRUE.equals(updateSupport)));
    }

    private SubSystemRoleExportExcelVO toRoleExcel(SubSystemRoleRespVO role) {
        SubSystemRoleExportExcelVO row = new SubSystemRoleExportExcelVO();
        row.setName(role.getName());
        row.setCode(role.getCode());
        row.setWorkshopCode(role.getWorkshopCode());
        row.setSort(role.getSort());
        row.setStatus(role.getStatus() == null ? "" : (role.getStatus() == 0 ? "正常" : "停用"));
        row.setExternalRegistered(StrUtil.isNotBlank(role.getExternalRoleId()) ? "已关联外部" : "未关联");
        row.setExternalRoleId(role.getExternalRoleId());
        row.setCreateTime(role.getCreateTime());
        return row;
    }

}
