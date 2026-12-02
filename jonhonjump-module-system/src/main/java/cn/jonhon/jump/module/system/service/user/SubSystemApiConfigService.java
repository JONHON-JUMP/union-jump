package cn.jonhon.jump.module.system.service.user;

import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemApiConfigRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemApiConfigSaveReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemApiTestReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemApiTestRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemExternalRoleCreateReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemRegisterableApiRespVO;
import cn.jonhon.jump.module.system.dal.dataobject.user.SubSystemApiConfigDO;

import java.util.List;
import java.util.Map;

/**
 * 子系统人员接口配置 Service
 */
public interface SubSystemApiConfigService {

    List<SubSystemApiConfigRespVO> getApiConfigList();

    SubSystemApiConfigRespVO getApiConfig(Long id);

    Long createApiConfig(SubSystemApiConfigSaveReqVO createReqVO);

    /**
     * 重命名接口接入树根节点对应的业务系统显示名
     */
    void renameAccessSystem(Long subSystemId, String systemName);

    void updateApiConfig(SubSystemApiConfigSaveReqVO updateReqVO);

    void deleteApiConfig(Long id);

    /**
     * 按外部系统取启用配置（人员接口调用方使用）；未配置/已停用返回 null
     */
    SubSystemApiConfigDO getEnabledConfigBySubSystemId(Long subSystemId);

    /**
     * 「新增人员」接口是否已配置且启用（接口目标下拉 / 花名册注册入口用）
     */
    boolean isCreateEndpointEnabled(Long subSystemId);

    /**
     * 测试连接：按配置调一次查询接口（page=1,rows=1），返回耗时与结果摘要
     */
    String testConnection(Long id);

    /**
     * 本页调试：按已保存配置用 HTTP 调用指定接口，返回完整地址与响应
     */
    SubSystemApiTestRespVO testInvoke(SubSystemApiTestReqVO reqVO);

    /**
     * 新增外部系统角色：调对方系统「角色新增」接口（role_create），
     * 角色名自动拼接为 车间编号_角色名称；返回最终角色名
     */
    String createExternalRole(SubSystemExternalRoleCreateReqVO reqVO);

    /**
     * 调对方「角色新增」接口推送裸角色（roleName 为最终全名，如 4200_操作员）
     */
    void pushExternalRoleCreate(Long subSystemId, String workshopCode, String externalRoleName);

    /**
     * 已启用「角色新增」接口的接入系统列表（与门户角色所属系统解耦，如 Camstar人员管理）
     */
    List<SubSystemRegisterableApiRespVO> listRoleCreateApis();

    /**
     * 查对方角色：roleName → Camstar roleId（role_query / getRoleInfo）。
     * workshopCode、roleName 都可空；空字符串不传，避免对方按空条件滤成 0 条。
     * 带 roleName 时按角色名查，避免只按车间拉列表时新建角色被截断漏掉。
     */
    Map<String, String> queryExternalRoleIds(Long subSystemId, String workshopCode, String roleName);

    /**
     * 查对方班组：teamCode → teamName（team_query / getTeamInfo）。
     * workshopCode、teamCode 都可空。
     */
    Map<String, String> queryExternalTeams(Long subSystemId, String workshopCode, String teamCode);

    /**
     * 按车间编号 + 班组编码查一条班组，带回写需要的原值。
     * 键：teamCode、teamName、workshopCode、dispatcherCode、checkerCode、monitorCode、teamAbility、deliveryCenter。
     * 没有这条班组时返回 null。
     */
    Map<String, String> queryExternalTeamDetail(Long subSystemId, String workshopCode, String teamCode);

    /**
     * 调对方「班组新增」接口（team_create / addOrUpdateTeam）。
     * 现有新增把 teamName 写成对方主键，调用方应把班组名称同时放在 teamCode 里，避免命中别的班组后被改掉。
     */
    void pushExternalTeamCreate(Long subSystemId, String workshopCode, String teamCode, String teamName);

    /**
     * 调对方「班组修改」接口（team_update / addOrUpdateTeam）。
     * 只走叶子上单独绑定的修改班组接口，不借用新增接口。
     * 调度、检验、班组能力、交付中心必须带上查回来的原值，空着也会被对方写成空。
     */
    void pushExternalTeamUpdate(Long subSystemId, Map<String, String> team);

}
