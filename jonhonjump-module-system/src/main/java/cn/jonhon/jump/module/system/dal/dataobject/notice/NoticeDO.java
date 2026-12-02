package cn.jonhon.jump.module.system.dal.dataobject.notice;

import cn.jonhon.jump.framework.tenant.core.db.TenantBaseDO;
import cn.jonhon.jump.module.system.controller.admin.notice.vo.NoticeTargetSystemRespVO;
import cn.jonhon.jump.module.system.controller.admin.notify.vo.message.NotifyMessageAttachmentVO;
import cn.jonhon.jump.module.system.enums.notify.NotifyTemplateTypeEnum;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableField;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.extension.handlers.JacksonTypeHandler;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;
import java.util.List;

/**
 * 通知公告表
 *
 * @author ruoyi
 */
@TableName(value = "system_notice", autoResultMap = true)
@KeySequence("system_notice_seq") // 用于 Oracle、PostgreSQL、Kingbase、DB2、H2 数据库的主键自增。如果是 MySQL 等数据库，可不写。
@Data
@EqualsAndHashCode(callSuper = true)
public class NoticeDO extends TenantBaseDO {

    /**
     * 公告ID
     */
    private Long id;
    /**
     * 公告标题
     */
    private String title;
    /**
     * 通知类型，对应 system_notify_template_type 字典
     *
     * 枚举 {@link NotifyTemplateTypeEnum}
     */
    private Integer type;
    /**
     * 公告内容
     */
    private String content;
    /**
     * 公告状态
     *
     * 枚举 {@link cn.jonhon.jump.module.system.enums.notice.NoticeStatusEnum}
     */
    private Integer status;

    /**
     * 发布人
     */
    private String publisherName;
    /**
     * 发布部门
     */
    private String deptName;
    /**
     * 发布时间。工作台未读只统计用户挂上业务系统之后发布的公告。
     */
    private LocalDateTime publishTime;
    /**
     * 附件列表
     */
    @TableField(typeHandler = JacksonTypeHandler.class)
    private List<NotifyMessageAttachmentVO> attachments;

    /**
     * 接收系统叶子。空表示历史公告，全员可见。
     */
    @TableField(exist = false)
    private List<NoticeTargetSystemRespVO> targetLeaves;

    /**
     * 接收系统叶子名称，管理列表展示用
     */
    @TableField(exist = false)
    private String targetSystemLabel;

    /**
     * 当前用户是否已读
     */
    @TableField(exist = false)
    private Boolean read;

    /**
     * 当前用户是否在接收范围内，可以点已读
     */
    @TableField(exist = false)
    private Boolean canRead;

}
