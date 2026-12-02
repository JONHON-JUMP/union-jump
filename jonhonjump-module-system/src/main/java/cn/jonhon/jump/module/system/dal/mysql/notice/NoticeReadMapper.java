package cn.jonhon.jump.module.system.dal.mysql.notice;

import cn.jonhon.jump.framework.mybatis.core.mapper.BaseMapperX;
import cn.jonhon.jump.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.jonhon.jump.module.system.dal.dataobject.notice.NoticeReadDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

@Mapper
public interface NoticeReadMapper extends BaseMapperX<NoticeReadDO> {

    default NoticeReadDO selectByNoticeIdAndUserId(Long noticeId, Long userId) {
        return selectOne(new LambdaQueryWrapperX<NoticeReadDO>()
                .eq(NoticeReadDO::getNoticeId, noticeId)
                .eq(NoticeReadDO::getUserId, userId));
    }

    default List<NoticeReadDO> selectListByNoticeIdsAndUserId(Collection<Long> noticeIds, Long userId) {
        if (noticeIds == null || noticeIds.isEmpty() || userId == null) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<NoticeReadDO>()
                .in(NoticeReadDO::getNoticeId, noticeIds)
                .eq(NoticeReadDO::getUserId, userId));
    }

    default void deleteByNoticeId(Long noticeId) {
        delete(new LambdaQueryWrapperX<NoticeReadDO>()
                .eq(NoticeReadDO::getNoticeId, noticeId));
    }

}
