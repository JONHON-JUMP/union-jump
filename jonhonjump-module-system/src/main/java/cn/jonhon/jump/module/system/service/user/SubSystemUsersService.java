package cn.jonhon.jump.module.system.service.user;



import cn.jonhon.jump.framework.common.pojo.PageResult;

import cn.jonhon.jump.module.system.controller.admin.oauth2.vo.subsystem.SubSystemCardLoginRespVO;
import cn.jonhon.jump.module.system.controller.admin.oauth2.vo.subsystem.SubSystemUserPermissionRespVO;
import cn.jonhon.jump.module.system.controller.admin.oauth2.vo.subsystem.PortalPermContextRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.*;
import cn.jonhon.jump.module.system.controller.admin.user.vo.user.UserSubSystemRosterReqVO;
import cn.jonhon.jump.module.system.dal.dataobject.user.AdminUserDO;



import javax.validation.Valid;

import java.util.Collection;

import java.util.List;

import java.util.Map;

import java.util.Set;



/**

 * 人员子系统关系 Service

 */

public interface SubSystemUsersService {



    /**

     * 获得指定主数据用户的子系统关系列表

     */

    List<SubSystemUsersRespVO> getListByMainUserId(Long mainUserId);



    /**

     * 批量统计主数据用户的子系统关系数量

     */

    Map<Long, Long> getCountMapByMainUserIds(Collection<Long> mainUserIds);



    /**

     * 获得当前登录用户可访问的外部系统列表

     */

    List<UserExternalSystemRespVO> getMyExternalSystemList(Long userId);

    /**
     * 当前登录用户在 Camstar 侧的登录用户名（注册时标记拼接车间则为 车间编号_工号，否则为主登录工号）
     */
    String getMyCamstarUsername(Long userId);

    /**
     * 获得当前登录用户在指定外部系统下的门户菜单（Iframe 嵌入）
     *
     * @param workshopCode 可选；多叶子时按挂接车间取对应花名册角色菜单
     */
    List<SubSystemPortalMenuRespVO> getMyPortalMenus(Long userId, Long subSystemId, String workshopCode);

    /**
     * 获得用户在指定外部子系统下可选的快捷导航菜单编号（叶子菜单）
     */
    Set<Long> getAllowedQuickNavMenuIds(Long userId, Long subSystemId);

    /**
     * 仅校验候选菜单是否可作为快捷导航（冷路径用，避免每次拉该子系统全量菜单）
     */
    Set<Long> retainAllowedQuickNavMenuIds(Long userId, Long subSystemId, Collection<Long> candidateIds,
                                           String workshopCode);

    /**

     * 获得外部系统精简列表
     *
     * @param portalOnly true=仅已绑定 OAuth 的 JUMP 门户业务系统（外部用户/角色/菜单等）；
     *                   false/null=全部（含仅接口目标，供接口管理页使用）
     */
    List<SubSystemClientSimpleRespVO> getClientSimpleList(Boolean portalOnly);



    /**

     * 获得外部系统用户分页

     */

    PageResult<SubSystemUsersRespVO> getSubSystemUserPage(SubSystemUsersPageReqVO pageReqVO);

    /** 按系统叶子导出。workshopId 为空表示系统级叶子，不导出其它车间。 */
    List<SubSystemUsersRespVO> getSubSystemUserExportList(Long subSystemId, String workshopId);



    /**

     * 获得外部系统用户

     */

    SubSystemUsersRespVO getSubSystemUser(Long id);



    /**

     * 创建外部系统用户

     */

    Long createSubSystemUser(@Valid SubSystemUsersSaveReqVO createReqVO);

    /**
     * 按用户名查询外部系统用户
     */
    SubSystemUsersRespVO getBySubSystemIdAndUsername(Long subSystemId, String username, String workshopId);

    /**
     * 新建 JUMP 用户时自动上挂花名册：
     * 用户名全等；或业务用户名为「工号-后缀」（JUMP 取工号，业务侧保留带 '-'，如 11909 ↔ 11909-1）。
     * 该行还没挂到仍存在的 JUMP 用户（空、0、已删除）才写入 mainUserId。
     * 同一业务系统里该主用户已挂过别的行则跳过。打开列表或详情不会调用。
     */
    void bindMatchingRosters(Long mainUserId, String username);

    /**
     * 把花名册行关联到已存在的外部人员。userCode 为空表示解除关联。
     * 外部用户名必须是本地用户名，或 车间编号_本地用户名。
     */
    void bindExternalEmployee(Long id, String userCode, String workshopCode, Long apiSubSystemId);

    /**
     * 从主系统用户登记子系统花名册（纯本地，不调外部接口；upsert 语义）
     *
     * 仅登记已绑定门户的业务系统；多车间系统不会自动登记空车间行（旧调用兼容保留）。
     */
    void registerFromMainUser(AdminUserDO mainUser, List<Long> subSystemIds);

    /**
     * 按「业务系统 + 车间叶子」登记花名册（纯本地，不调外部接口；upsert 语义）。
     *
     * @param explicit true=来自新页面显式选择：系统不存在/未绑门户/多车间未选叶子都直接报错；
     *                 false=旧调用兼容：跳过而不是报错
     */
    void registerFromMainUser(AdminUserDO mainUser, List<UserSubSystemRosterReqVO> targets, boolean explicit);

    /**
     * 主系统改姓名时，只同步仍显示旧姓名的花名册行。人工改过的显示名不动，也不改登录名。
     */
    void syncDisplayNickname(Long mainUserId, String oldNickname, String newNickname);



    /**

     * 更新外部系统用户

     */

    void updateSubSystemUser(@Valid SubSystemUsersSaveReqVO updateReqVO);



    /**

     * 删除外部系统用户

     */

    void deleteSubSystemUser(Long id);



    /**

     * 批量删除外部系统用户

     */

    void deleteSubSystemUserList(List<Long> ids);



    /**

     * 修改外部系统用户状态

     */

    void updateSubSystemUserStatus(Long id, String status);



    /**

     * 修改人员接口注册状态（0未注册 1已注册；页面可改，调「新增人员」接口成功后自动置 1）

     */

    void updateSubSystemUserRegisterStatus(Long id, String employeeRegistered);



    /**

     * 获得外部系统角色精简列表

     */

    List<SubSystemRoleSimpleRespVO> getRoleSimpleList(Long subSystemId);

    List<SubSystemPostSimpleRespVO> getPostSimpleList(Long subSystemId);

    List<SubSystemTeamSimpleRespVO> getTeamSimpleList(Long subSystemId, Long deptId);

    List<SubSystemMenuTreeRespVO> getUserHomeMenuTree(Long subSystemId, List<Long> roleIds);

    /**
     * 分配外部系统用户角色（角色入库唯一入口）。
     * 勾选同步时调对方接口上挂/解除：外部失败不回滚本地分配，结果经 RespVO 明示
     */
    SubSystemUsersAssignRoleRespVO assignSubSystemUserRole(@Valid SubSystemUsersAssignRoleReqVO reqVO);



    /**
     * 获得外部系统用户角色编号列表
     */
    List<Long> getSubSystemUserRoleIds(Long id);

    /**
     * 子系统刷卡校验：按 clientId 定位外部系统，按 username 查花名册
     */
    SubSystemCardLoginRespVO cardLogin(String clientId, String clientSecret, String username);

    /**
     * 按 clientId + username 查询花名册用户的角色、菜单、权限
     */
    SubSystemUserPermissionRespVO getPermissionInfo(String clientId, String clientSecret, String username);

}
