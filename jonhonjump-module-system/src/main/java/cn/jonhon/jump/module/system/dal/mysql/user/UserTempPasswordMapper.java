package cn.jonhon.jump.module.system.dal.mysql.user;

import cn.jonhon.jump.framework.common.pojo.PageResult;
import cn.jonhon.jump.framework.mybatis.core.mapper.BaseMapperX;
import cn.jonhon.jump.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordPageReqVO;
import cn.jonhon.jump.module.system.dal.dataobject.user.UserTempPasswordDO;
import org.apache.ibatis.annotations.Mapper;

import java.time.LocalDateTime;
import java.util.List;

@Mapper
public interface UserTempPasswordMapper extends BaseMapperX<UserTempPasswordDO> {

    /** 该用户当前全部有效（未作废、未过期）的临时密码；同一用户正常只有一条（新建会作废旧记录） */
    default List<UserTempPasswordDO> selectActiveListByUserId(Long userId, LocalDateTime now) {
        return selectList(new LambdaQueryWrapperX<UserTempPasswordDO>()
                .eq(UserTempPasswordDO::getUserId, userId)
                .eq(UserTempPasswordDO::getStatus, UserTempPasswordDO.STATUS_ACTIVE)
                .gt(UserTempPasswordDO::getExpireTime, now));
    }

    /** 申请记录分页；creator 为 null 时查全部（不受限账号/超管） */
    default PageResult<UserTempPasswordDO> selectPage(String creator, UserTempPasswordPageReqVO reqVO) {
        return selectPage(reqVO, new LambdaQueryWrapperX<UserTempPasswordDO>()
                .eqIfPresent(UserTempPasswordDO::getCreator, creator)
                .orderByDesc(UserTempPasswordDO::getId));
    }

}
