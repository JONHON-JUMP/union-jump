package cn.jonhon.jump.module.system.dal.dataobject.notice;

import cn.jonhon.jump.framework.tenant.core.db.TenantBaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 用户对某条通知的已读记录。已读后工作台不再展示，我的站内信仍保留。
 */
@TableName("system_notice_read")
@KeySequence("system_notice_read_seq")
@Data
@EqualsAndHashCode(callSuper = true)
public class NoticeReadDO extends TenantBaseDO {

    @TableId
    private Long id;

    private Long noticeId;

    private Long userId;

    private LocalDateTime readTime;

}
