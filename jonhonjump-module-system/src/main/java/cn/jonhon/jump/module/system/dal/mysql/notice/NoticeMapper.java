package cn.jonhon.jump.module.system.dal.mysql.notice;

import cn.jonhon.jump.framework.common.pojo.PageResult;
import cn.jonhon.jump.framework.mybatis.core.mapper.BaseMapperX;
import cn.jonhon.jump.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.jonhon.jump.module.system.controller.admin.notice.vo.NoticePageReqVO;
import cn.jonhon.jump.module.system.dal.dataobject.notice.NoticeDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.function.Consumer;

@Mapper
public interface NoticeMapper extends BaseMapperX<NoticeDO> {

    default PageResult<NoticeDO> selectPage(NoticePageReqVO reqVO) {
        return selectScopedPage(reqVO, null);
    }

    default PageResult<NoticeDO> selectScopedPage(NoticePageReqVO reqVO, Consumer<LambdaQueryWrapperX<NoticeDO>> extra) {
        LambdaQueryWrapperX<NoticeDO> query = new LambdaQueryWrapperX<NoticeDO>()
                .likeIfPresent(NoticeDO::getTitle, reqVO.getTitle())
                .eqIfPresent(NoticeDO::getStatus, reqVO.getStatus())
                .eqIfPresent(NoticeDO::getType, reqVO.getType())
                .likeIfPresent(NoticeDO::getPublisherName, reqVO.getPublisherName())
                .likeIfPresent(NoticeDO::getDeptName, reqVO.getDeptName())
                .likeIfPresent(NoticeDO::getCreator, reqVO.getCreator())
                .betweenIfPresent(NoticeDO::getCreateTime, reqVO.getCreateTime());
        if (extra != null) {
            extra.accept(query);
        }
        query.orderByDesc(NoticeDO::getId);
        return selectPage(reqVO, query);
    }

}
