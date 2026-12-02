package cn.jonhon.jump.module.system.dal.dataobject.notice;

import cn.jonhon.jump.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

/**
 * 通知接收系统叶子。没有记录的历史公告视为全员可见。
 */
@TableName("system_notice_dept")
@KeySequence("system_notice_dept_seq")
@Data
@EqualsAndHashCode(callSuper = true)
public class NoticeDeptDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long noticeId;

    /**
     * 叶子所属业务系统，对应 sub_system.id
     */
    private Long subSystemId;

    /**
     * 系统叶子编号，对应业务用户 workshop_id。空表示该系统没有车间叶子，人员直接挂在系统上。
     */
    private String workshopCode;

}
