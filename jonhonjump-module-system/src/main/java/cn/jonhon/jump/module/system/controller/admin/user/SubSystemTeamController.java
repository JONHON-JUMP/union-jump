package cn.jonhon.jump.module.system.controller.admin.user;

import cn.hutool.core.util.StrUtil;
import cn.jonhon.jump.framework.apilog.core.annotation.ApiAccessLog;
import cn.jonhon.jump.framework.common.pojo.CommonResult;
import cn.jonhon.jump.framework.common.pojo.PageResult;
import cn.jonhon.jump.framework.excel.core.util.ExcelUtils;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.*;
import cn.jonhon.jump.module.system.service.user.SubSystemMetaImportService;
import cn.jonhon.jump.module.system.service.user.SubSystemTeamService;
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
import java.util.stream.Collectors;

import static cn.jonhon.jump.framework.apilog.core.enums.OperateTypeEnum.EXPORT;
import static cn.jonhon.jump.framework.common.pojo.CommonResult.success;

@Tag(name = "管理后台 - 外部系统班组")
@RestController
@RequestMapping("/system/sub-system-team")
@Validated
public class SubSystemTeamController {

    @Resource
    private SubSystemTeamService subSystemTeamService;
    @Resource
    private SubSystemMetaImportService subSystemMetaImportService;

    @GetMapping("/page")
    @Operation(summary = "获得外部系统班组分页")
    @PreAuthorize("@ss.hasPermission('sub-system:team:list')")
    public CommonResult<PageResult<SubSystemTeamRespVO>> getSubSystemTeamPage(@Valid SubSystemTeamPageReqVO pageReqVO) {
        return success(subSystemTeamService.getSubSystemTeamPage(pageReqVO));
    }

    @GetMapping("/export-excel")
    @Operation(summary = "按系统叶子导出外部系统班组")
    @PreAuthorize("@ss.hasPermission('sub-system:team:list')")
    @ApiAccessLog(operateType = EXPORT)
    public void exportExcel(@RequestParam("subSystemId") Long subSystemId,
                             @RequestParam(value = "workshopCode", required = false) String workshopCode,
                             HttpServletResponse response) throws IOException {
        List<SubSystemTeamExportExcelVO> rows = subSystemTeamService
                .getSubSystemTeamExportList(subSystemId, workshopCode).stream()
                .map(this::toTeamExcel)
                .collect(Collectors.toList());
        ExcelUtils.write(response, "业务班组.xls", "班组", SubSystemTeamExportExcelVO.class, rows);
    }

    @GetMapping("/get")
    @Operation(summary = "获得外部系统班组")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('sub-system:team:list')")
    public CommonResult<SubSystemTeamRespVO> getSubSystemTeam(@RequestParam("id") Long id) {
        return success(subSystemTeamService.getSubSystemTeam(id));
    }

    @PostMapping("/create")
    @Operation(summary = "创建外部系统班组")
    @PreAuthorize("@ss.hasPermission('sub-system:team:create')")
    public CommonResult<Long> createSubSystemTeam(@Valid @RequestBody SubSystemTeamSaveReqVO createReqVO) {
        SubSystemTeamCreateRespVO created = subSystemTeamService.createSubSystemTeam(createReqVO);
        CommonResult<Long> result = success(created.getId());
        if (StrUtil.isNotBlank(created.getWarnMessage())) {
            result.setMsg(created.getWarnMessage());
        }
        return result;
    }

    @PutMapping("/update")
    @Operation(summary = "更新外部系统班组")
    @PreAuthorize("@ss.hasPermission('sub-system:team:update')")
    public CommonResult<Boolean> updateSubSystemTeam(@Valid @RequestBody SubSystemTeamSaveReqVO updateReqVO) {
        String message = subSystemTeamService.updateSubSystemTeam(updateReqVO);
        CommonResult<Boolean> result = success(true);
        if (StrUtil.isNotBlank(message)) {
            result.setMsg(message);
        }
        return result;
    }

    @DeleteMapping("/delete")
    @Operation(summary = "删除外部系统班组")
    @Parameter(name = "id", description = "编号", required = true)
    @PreAuthorize("@ss.hasPermission('sub-system:team:delete')")
    public CommonResult<Boolean> deleteSubSystemTeam(@RequestParam("id") Long id) {
        subSystemTeamService.deleteSubSystemTeam(id);
        return success(true);
    }

    @DeleteMapping("/delete-list")
    @Operation(summary = "批量删除外部系统班组")
    @Parameter(name = "ids", description = "编号列表", required = true)
    @PreAuthorize("@ss.hasRole('super_admin')")
    public CommonResult<Boolean> deleteSubSystemTeamList(@RequestParam("ids") List<Long> ids) {
        subSystemTeamService.deleteSubSystemTeamList(ids);
        return success(true);
    }

    @GetMapping("/user-simple-list")
    @Operation(summary = "获得外部系统用户精简列表（用于选择班组长）")
    @PreAuthorize("@ss.hasPermission('sub-system:team:list')")
    public CommonResult<List<SubSystemUsersSimpleRespVO>> getUserSimpleList(@RequestParam("subSystemId") Long subSystemId) {
        return success(subSystemTeamService.getUserSimpleList(subSystemId));
    }

    @PostMapping("/external-team-list")
    @Operation(summary = "列出外部系统已有班组（编码 + 名称），用于【关联外部】选择")
    @PreAuthorize("@ss.hasPermission('sub-system:team:list')")
    public CommonResult<List<SubSystemTeamExternalRespVO>> getExternalTeamList(
            @Valid @RequestBody SubSystemTeamExternalQueryReqVO reqVO) {
        return success(subSystemTeamService.getExternalTeamList(reqVO.getSubSystemId(), reqVO.getWorkshopCode()));
    }

    @PutMapping("/bind-external-team")
    @Operation(summary = "关联/解除外部系统班组（对方编码回写本地；传空解除，编码保留）")
    @Parameters({
            @Parameter(name = "id", description = "本地班组编号", required = true),
            @Parameter(name = "externalTeamCode", description = "外部班组编码（空=解除关联）")
    })
    @PreAuthorize("@ss.hasPermission('sub-system:team:update')")
    public CommonResult<Boolean> bindExternalTeam(@RequestParam("id") Long id,
                                                  @RequestParam(value = "externalTeamCode", required = false) String externalTeamCode) {
        subSystemTeamService.bindExternalTeam(id, externalTeamCode);
        return success(true);
    }

    @GetMapping("/get-import-template")
    @Operation(summary = "下载外部系统班组导入模板")
    @PreAuthorize("@ss.hasPermission('sub-system:team:create')")
    public void importTemplate(HttpServletResponse response) throws IOException {
        List<SubSystemTeamImportExcelVO> list = Arrays.asList(
                SubSystemTeamImportExcelVO.builder()
                        .teamCode("T001")
                        .teamName("一班")
                        .workshopCode("4200")
                        .description("示例班组")
                        .leaderUserUid("")
                        .leaderUsername("")
                        .build()
        );
        ExcelUtils.write(response, "业务系统班组导入模板.xls", "班组", SubSystemTeamImportExcelVO.class, list);
    }

    @PostMapping("/import")
    @Operation(summary = "导入班组（部门可选；车间编号可在 Excel 中填写）")
    @Parameters({
            @Parameter(name = "subSystemId", description = "业务系统编号（静默）", required = true),
            @Parameter(name = "deptId", description = "JUMP 部门编号（可选）"),
            @Parameter(name = "file", description = "Excel 文件", required = true),
            @Parameter(name = "updateSupport", description = "是否更新已存在", example = "false")
    })
    @PreAuthorize("@ss.hasPermission('sub-system:team:create')")
    public CommonResult<SubSystemUserImportRespVO> importExcel(
            @RequestParam("subSystemId") Long subSystemId,
            @RequestParam(value = "deptId", required = false) Long deptId,
            @RequestParam("file") MultipartFile file,
            @RequestParam(value = "updateSupport", required = false, defaultValue = "false") Boolean updateSupport
    ) throws Exception {
        List<SubSystemTeamImportExcelVO> list = ExcelUtils.read(file, SubSystemTeamImportExcelVO.class);
        return success(subSystemMetaImportService.importTeamList(subSystemId, deptId, list,
                Boolean.TRUE.equals(updateSupport)));
    }

    private SubSystemTeamExportExcelVO toTeamExcel(SubSystemTeamRespVO team) {
        SubSystemTeamExportExcelVO row = new SubSystemTeamExportExcelVO();
        row.setTeamCode(team.getTeamCode());
        row.setTeamName(team.getTeamName());
        row.setWorkshopCode(team.getWorkshopCode());
        row.setDescription(team.getDescription());
        row.setTeamLeaderName(team.getTeamLeaderName());
        row.setExternalRegistered("1".equals(team.getExternalRegistered()) ? "已关联外部" : "未关联");
        row.setCreateTime(team.getCreateTime());
        return row;
    }

}
