package cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem;

import cn.idev.excel.annotation.ExcelProperty;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SubSystemRoleExportExcelVO {

    @ExcelProperty("角色名称")
    private String name;

    @ExcelProperty("角色标识")
    private String code;

    @ExcelProperty("车间编号")
    private String workshopCode;

    @ExcelProperty("显示顺序")
    private Integer sort;

    @ExcelProperty("状态")
    private String status;

    @ExcelProperty("外部关联")
    private String externalRegistered;

    @ExcelProperty("外部角色ID")
    private String externalRoleId;

    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
