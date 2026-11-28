package cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem;

import cn.idev.excel.annotation.ExcelProperty;
import lombok.Data;

import java.time.LocalDateTime;

@Data
public class SubSystemUserExportExcelVO {

    @ExcelProperty("用户账号")
    private String username;

    @ExcelProperty("用户姓名")
    private String nickname;

    @ExcelProperty("车间编号")
    private String workshopId;

    @ExcelProperty("刷卡卡号")
    private String cardNo;

    @ExcelProperty("ERP号")
    private String erpNo;

    @ExcelProperty("班组编码")
    private String teamId;

    @ExcelProperty("班组名称")
    private String teamName;

    @ExcelProperty("角色")
    private String roleNames;

    @ExcelProperty("JUMP用户")
    private String jumpUser;

    @ExcelProperty("外部关联")
    private String externalRegistered;

    @ExcelProperty("备注")
    private String remark;

    @ExcelProperty("创建时间")
    private LocalDateTime createTime;

}
