package cn.jonhon.jump.module.system.dal.dataobject.user;

import cn.jonhon.jump.framework.mybatis.core.dataobject.BaseDO;
import com.baomidou.mybatisplus.annotation.KeySequence;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;
import lombok.EqualsAndHashCode;

import java.time.LocalDateTime;

/**
 * 用户临时登录密码 DO（限时代理授权）
 *
 * <p>管理员按数据权限勾选的部门申请临时登录密码。登录校验用 BCrypt；
 * 明文仅在未过期且未作废时回看，过期或作废后清空。用户本人密码不受影响。
 */
@TableName("system_user_temp_password")
@KeySequence("system_user_temp_password_seq")
@Data
@EqualsAndHashCode(callSuper = true)
public class UserTempPasswordDO extends BaseDO {

    /** 状态：有效 */
    public static final Integer STATUS_ACTIVE = 1;
    /** 状态：已作废 */
    public static final Integer STATUS_REVOKED = 2;

    @TableId
    private Long id;
    /**
     * 目标用户编号（临时密码用于登录该账号）
     *
     * 关联 {@link AdminUserDO#getId()}
     */
    private Long userId;
    /** BCrypt 哈希，登录校验用 */
    private String password;
    /** 明文。未过期且未作废时可查看；过期或作废后清空 */
    private String plainPassword;
    /** 有效时长（分钟）：30/60/90/180 */
    private Integer durationMinutes;
    /** 过期时间；超过即失效（不依赖状态字段） */
    private LocalDateTime expireTime;
    /** 首次使用时间（用临时密码成功登录） */
    private LocalDateTime usedTime;
    /** 累计使用次数（有效期内允许多次登录） */
    private Integer usedCount;
    /** 状态：1 有效 / 2 已作废（过期按 expire_time 判断，不改状态） */
    private Integer status;
    /** 用途备注（选填，审计用） */
    private String remark;

}
