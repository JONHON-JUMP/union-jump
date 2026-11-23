package cn.jonhon.jump.module.system.enums;

/**
 * System 字典类型的枚举类
 *
 * @author 中航光电
 */
public interface DictTypeConstants {

    String USER_TYPE = "user_type"; // 用户类型
    String COMMON_STATUS = "common_status"; // 系统状态

    // ========== SYSTEM 模块 ==========

    String USER_SEX = "system_user_sex"; // 用户性别
    String DATA_SCOPE = "system_data_scope"; // 数据范围

    String LOGIN_TYPE = "system_login_type"; // 登录日志的类型
    String LOGIN_RESULT = "system_login_result"; // 登录结果

    String SMS_CHANNEL_CODE = "system_sms_channel_code"; // 短信渠道编码
    String SMS_TEMPLATE_TYPE = "system_sms_template_type"; // 短信模板类型
    String SMS_SEND_STATUS = "system_sms_send_status"; // 短信发送状态
    String SMS_RECEIVE_STATUS = "system_sms_receive_status"; // 短信接收状态

    String SUB_SYSTEM_BIZ_USERNAME_PATTERN = "sub_system_biz_username_pattern"; // 挂接业务用户名生成方式

    /**
     * 门户已打开菜单上限。字典标签填业务系统编号（统一门户 main，未单配系统用 default），字典键值为正整数。
     * 某个系统没有对应数据时，前端按 8 个限制。
     */
    String PORTAL_OPEN_MENU_LIMIT = "portal_open_menu_limit";

}
