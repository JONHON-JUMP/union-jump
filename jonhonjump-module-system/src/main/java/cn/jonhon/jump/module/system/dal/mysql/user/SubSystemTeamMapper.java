package cn.jonhon.jump.module.system.dal.mysql.user;



import cn.jonhon.jump.framework.common.pojo.PageResult;
import cn.jonhon.jump.framework.mybatis.core.mapper.BaseMapperX;
import cn.jonhon.jump.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemTeamPageReqVO;
import cn.jonhon.jump.module.system.dal.dataobject.user.SubSystemTeamDO;
import org.apache.ibatis.annotations.Mapper;

import java.util.Collection;
import java.util.List;

@Mapper
public interface SubSystemTeamMapper extends BaseMapperX<SubSystemTeamDO> {

    default PageResult<SubSystemTeamDO> selectPage(SubSystemTeamPageReqVO reqVO, Collection<Long> allowedSubSystemIds) {
        return selectPage(reqVO, new LambdaQueryWrapperX<SubSystemTeamDO>()
                .eqIfPresent(SubSystemTeamDO::getSubSystemId, reqVO.getSubSystemId())
                .inIfPresent(SubSystemTeamDO::getSubSystemId, allowedSubSystemIds)
                .eqIfPresent(SubSystemTeamDO::getDeptId, reqVO.getDeptId())
                .likeIfPresent(SubSystemTeamDO::getTeamCode, reqVO.getTeamCode())
                .likeIfPresent(SubSystemTeamDO::getTeamName, reqVO.getTeamName())
                .betweenIfPresent(SubSystemTeamDO::getCreateTime, reqVO.getCreateTime())
                .orderByAsc(SubSystemTeamDO::getTeamCode)
                .orderByDesc(SubSystemTeamDO::getId));
    }

    default Long selectCountByDeptId(Long deptId) {
        return selectCount(SubSystemTeamDO::getDeptId, deptId);
    }

    default List<SubSystemTeamDO> selectListBySubSystemId(Long subSystemId) {
        return selectList(new LambdaQueryWrapperX<SubSystemTeamDO>()
                .eq(SubSystemTeamDO::getSubSystemId, subSystemId)
                .orderByAsc(SubSystemTeamDO::getTeamCode));
    }

    /** 按系统叶子导出：车间编号为空时只取系统级班组 */
    default List<SubSystemTeamDO> selectListByLeaf(Long subSystemId, String workshopCode) {
        // orderByAsc 未在 LambdaQueryWrapperX 覆写：接进链式会把类型降级为父类，编译不过；
        // 与 SubSystemUsersMapper.selectListByLeaf 一致，改为对 wrapper 独立调用
        LambdaQueryWrapperX<SubSystemTeamDO> wrapper = new LambdaQueryWrapperX<SubSystemTeamDO>()
                .eq(SubSystemTeamDO::getSubSystemId, subSystemId);
        String code = workshopCode == null ? "" : workshopCode.trim();
        if (code.isEmpty()) {
            wrapper.and(w -> w.isNull(SubSystemTeamDO::getWorkshopCode).or().eq(SubSystemTeamDO::getWorkshopCode, ""));
        } else {
            wrapper.eq(SubSystemTeamDO::getWorkshopCode, code);
        }
        wrapper.orderByAsc(SubSystemTeamDO::getTeamCode);
        wrapper.orderByDesc(SubSystemTeamDO::getId);
        return selectList(wrapper);
    }

    default List<SubSystemTeamDO> selectListBySubSystemIdAndDeptId(Long subSystemId, Long deptId) {
        return selectList(new LambdaQueryWrapperX<SubSystemTeamDO>()
                .eq(SubSystemTeamDO::getSubSystemId, subSystemId)
                .eq(SubSystemTeamDO::getDeptId, deptId)
                .orderByAsc(SubSystemTeamDO::getTeamCode));
    }

    default Long selectCountBySubSystemId(Long subSystemId) {
        return selectCount(SubSystemTeamDO::getSubSystemId, subSystemId);
    }

    default SubSystemTeamDO selectBySubSystemIdAndTeamName(Long subSystemId, String teamName) {
        return selectOne(new LambdaQueryWrapperX<SubSystemTeamDO>()
                .eq(SubSystemTeamDO::getSubSystemId, subSystemId)
                .eq(SubSystemTeamDO::getTeamName, teamName));
    }



    default List<SubSystemTeamDO> selectListBySubSystemIdAndTeamNameLike(Long subSystemId, String teamName) {
        return selectList(new LambdaQueryWrapperX<SubSystemTeamDO>()
                .eq(SubSystemTeamDO::getSubSystemId, subSystemId)
                .like(SubSystemTeamDO::getTeamName, teamName)
                .orderByAsc(SubSystemTeamDO::getTeamCode));
    }

    default List<SubSystemTeamDO> selectListByTeamNameLike(String teamName) {
        return selectList(new LambdaQueryWrapperX<SubSystemTeamDO>()
                .like(SubSystemTeamDO::getTeamName, teamName)
                .orderByAsc(SubSystemTeamDO::getTeamCode));
    }

    default List<SubSystemTeamDO> selectListBySubSystemIdsAndTeamCodes(Collection<Long> subSystemIds,
                                                                        Collection<String> teamCodes) {
        if (subSystemIds == null || subSystemIds.isEmpty() || teamCodes == null || teamCodes.isEmpty()) {
            return java.util.Collections.emptyList();
        }
        return selectList(new LambdaQueryWrapperX<SubSystemTeamDO>()
                .in(SubSystemTeamDO::getSubSystemId, subSystemIds)
                .in(SubSystemTeamDO::getTeamCode, teamCodes));
    }

    default SubSystemTeamDO selectBySubSystemIdAndTeamCode(Long subSystemId, String teamCode) {

        return selectOne(new LambdaQueryWrapperX<SubSystemTeamDO>()

                .eq(SubSystemTeamDO::getSubSystemId, subSystemId)

                .eq(SubSystemTeamDO::getTeamCode, teamCode));

    }



}

