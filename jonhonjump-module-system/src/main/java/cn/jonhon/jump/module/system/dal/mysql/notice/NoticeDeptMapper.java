package cn.jonhon.jump.module.system.dal.mysql.notice;

import cn.jonhon.jump.framework.mybatis.core.mapper.BaseMapperX;
import cn.jonhon.jump.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.jonhon.jump.module.system.dal.dataobject.notice.NoticeDeptDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.Collections;
import java.util.List;

@Mapper
public interface NoticeDeptMapper extends BaseMapperX<NoticeDeptDO> {

    default List<NoticeDeptDO> selectListByNoticeId(Long noticeId) {
        return selectList(NoticeDeptDO::getNoticeId, noticeId);
    }

    default List<NoticeDeptDO> selectListByNoticeIds(Collection<Long> noticeIds) {
        if (noticeIds == null || noticeIds.isEmpty()) {
            return Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<NoticeDeptDO>()
                .in(NoticeDeptDO::getNoticeId, noticeIds));
    }

    default void deleteByNoticeId(Long noticeId) {
        delete(new LambdaQueryWrapperX<NoticeDeptDO>()
                .eq(NoticeDeptDO::getNoticeId, noticeId));
    }

}
