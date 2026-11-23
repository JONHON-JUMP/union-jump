package cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem;

import cn.idev.excel.annotation.ExcelProperty;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SubSystemTeamExportExcelVO {

    @ExcelProperty("班组编码")
    private String teamCode;

    @ExcelProperty("班组名称")
    private String teamName;

    @ExcelProperty("车间编号")
    private String workshopCode;

    @ExcelProperty("班组描述")
    private String description;

    @ExcelProperty("班组长")
    private String teamLeaderName;

    @ExcelProperty("外部关联")
    private String externalRegistered;

    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
