package cn.jonhon.jump.module.system.service.user;

import cn.jonhon.jump.framework.common.pojo.PageResult;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemTeamCreateRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemTeamExternalRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemTeamPageReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemTeamRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemTeamSaveReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemUsersSimpleRespVO;

import java.util.List;

public interface SubSystemTeamService {

    PageResult<SubSystemTeamRespVO> getSubSystemTeamPage(SubSystemTeamPageReqVO pageReqVO);

    /** 按系统叶子导出。workshopCode 为空表示系统级叶子，不导出其它车间。 */
    List<SubSystemTeamRespVO> getSubSystemTeamExportList(Long subSystemId, String workshopCode);

    SubSystemTeamRespVO getSubSystemTeam(Long id);

    SubSystemTeamCreateRespVO createSubSystemTeam(SubSystemTeamSaveReqVO createReqVO);

    /**
     * @return 给页面的提示。空表示普通「修改成功」
     */
    String updateSubSystemTeam(SubSystemTeamSaveReqVO updateReqVO);

    void deleteSubSystemTeam(Long id);

    void deleteSubSystemTeamList(List<Long> ids);

    List<SubSystemUsersSimpleRespVO> getUserSimpleList(Long subSystemId);

    /** 按车间叶子的接口绑定解析查询目标，列出对方系统已有班组（编码 + 名称） */
    List<SubSystemTeamExternalRespVO> getExternalTeamList(Long subSystemId, String workshopCode);

    /** 关联外部班组（回写对方编码并标记已关联）；传空编码 = 解除关联（仅清标记，编码保留） */
    void bindExternalTeam(Long id, String externalTeamCode);

}
