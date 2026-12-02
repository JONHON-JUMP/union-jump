package cn.jonhon.jump.module.system.service.notice;

import cn.jonhon.jump.framework.common.pojo.PageResult;
import cn.jonhon.jump.module.system.controller.admin.notice.vo.NoticePageReqVO;
import cn.jonhon.jump.module.system.controller.admin.notice.vo.NoticeTargetSystemRespVO;
import cn.jonhon.jump.module.system.controller.admin.notice.vo.NoticeSaveReqVO;
import cn.jonhon.jump.module.system.dal.dataobject.notice.NoticeDO;

import java.util.List;

/**
 * 通知公告 Service 接口
 */
public interface NoticeService {

    Long createNotice(NoticeSaveReqVO createReqVO);

    void updateNotice(NoticeSaveReqVO reqVO);

    /**
     * 业务软删除：状态改为已删除（仍可在管理端按状态筛选查看）
     */
    void deleteNotice(Long id);

    void deleteNoticeList(List<Long> ids);

    /**
     * 发布：草稿 → 已发布
     */
    void publishNotice(Long id);

    /**
     * 撤回：已发布 → 草稿
     */
    void revokeNotice(Long id);

    PageResult<NoticeDO> getNoticePage(NoticePageReqVO reqVO);

    /**
     * 工作台 / 我的站内信。只含当前用户能看的已发布通知；includeRead 为 false 时去掉已读。
     */
    PageResult<NoticeDO> getWorkbenchPage(NoticePageReqVO reqVO, boolean includeRead);

    NoticeDO getNotice(Long id);

    /**
     * 获得已发布且当前用户能看的通知
     */
    NoticeDO getPublishedNotice(Long id);

    /**
     * 当前用户可发布到的系统叶子。和业务用户挂接的叶子是同一套。
     */
    List<NoticeTargetSystemRespVO> getTargetSystemOptions();

    /**
     * 当前用户把一条已发布通知标为已读
     */
    void markNoticeRead(Long id);

}
