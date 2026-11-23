package cn.jonhon.jump.module.system.dal.mysql.user;

import cn.jonhon.jump.framework.common.pojo.PageResult;
import cn.jonhon.jump.framework.mybatis.core.mapper.BaseMapperX;
import cn.jonhon.jump.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemRolePageReqVO;
import cn.jonhon.jump.module.system.dal.dataobject.user.SubSystemRoleDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface SubSystemRoleMapper extends BaseMapperX<SubSystemRoleDO> {

    default PageResult<SubSystemRoleDO> selectPage(SubSystemRolePageReqVO reqVO, Collection<Long> allowedSubSystemIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<SubSystemRoleDO>()
                .eqIfPresent(SubSystemRoleDO::getSubSystemId, reqVO.getSubSystemId())
                .inIfPresent(SubSystemRoleDO::getSubSystemId, allowedSubSystemIds)
                .eqIfPresent(SubSystemRoleDO::getWorkshopCode, reqVO.getWorkshopCode())
                .likeIfPresent(SubSystemRoleDO::getName, reqVO.getName())
                .likeIfPresent(SubSystemRoleDO::getCode, reqVO.getCode())
                .eqIfPresent(SubSystemRoleDO::getStatus, reqVO.getStatus())
                .eqIfPresent(SubSystemRoleDO::getRoleRegistered, reqVO.getRoleRegistered())
                .betweenIfPresent(SubSystemRoleDO::getCreateTime, reqVO.getCreateTime())
                .orderByAsc(SubSystemRoleDO::getSort)
                .orderByDesc(SubSystemRoleDO::getId));
    }

    default SubSystemRoleDO selectBySubSystemIdAndName(Long subSystemId, String name) {
        return selectOne(new LambdaQueryWrapperX<SubSystemRoleDO>()
                .eq(SubSystemRoleDO::getSubSystemId, subSystemId)
                .eq(SubSystemRoleDO::getName, name));
    }

    default SubSystemRoleDO selectBySubSystemIdAndCode(Long subSystemId, String code) {
        return selectOne(new LambdaQueryWrapperX<SubSystemRoleDO>()
                .eq(SubSystemRoleDO::getSubSystemId, subSystemId)
                .eq(SubSystemRoleDO::getCode, code));
    }

    default Long selectCountBySubSystemId(Long subSystemId) {
        return selectCount(SubSystemRoleDO::getSubSystemId, subSystemId);
    }

    default Long selectCountBySubSystemIdAndWorkshopCode(Long subSystemId, String workshopCode) {
        return selectCount(new LambdaQueryWrapperX<SubSystemRoleDO>()
                .eq(SubSystemRoleDO::getSubSystemId, subSystemId)
                .eq(SubSystemRoleDO::getWorkshopCode, workshopCode));
    }

    default List<SubSystemRoleDO> selectListBySubSystemId(Long subSystemId) {
        return selectList(new LambdaQueryWrapperX<SubSystemRoleDO>()
                .eq(SubSystemRoleDO::getSubSystemId, subSystemId)
                .orderByAsc(SubSystemRoleDO::getSort)
                .orderByDesc(SubSystemRoleDO::getId));
    }

    /** 按系统叶子导出：车间编号为空时只取系统级角色，不把其它车间一并带出 */
    default List<SubSystemRoleDO> selectListByLeaf(Long subSystemId, String workshopCode) {
        // orderByAsc 未在 LambdaQueryWrapperX 覆写：接进链式会把类型降级为父类，编译不过；
        // 与 SubSystemUsersMapper.selectListByLeaf 一致，改为对 wrapper 独立调用
        LambdaQueryWrapperX<SubSystemRoleDO> wrapper = new LambdaQueryWrapperX<SubSystemRoleDO>()
                .eq(SubSystemRoleDO::getSubSystemId, subSystemId);
        String code = workshopCode == null ? "" : workshopCode.trim();
        if (code.isEmpty()) {
            wrapper.and(w -> w.isNull(SubSystemRoleDO::getWorkshopCode).or().eq(SubSystemRoleDO::getWorkshopCode, ""));
        } else {
            wrapper.eq(SubSystemRoleDO::getWorkshopCode, code);
        }
        wrapper.orderByAsc(SubSystemRoleDO::getSort);
        wrapper.orderByDesc(SubSystemRoleDO::getId);
        return selectList(wrapper);
    }

    default List<SubSystemRoleDO> selectListByIds(Collection<Long> ids) {
        return selectList(SubSystemRoleDO::getId, ids);
    }

}
