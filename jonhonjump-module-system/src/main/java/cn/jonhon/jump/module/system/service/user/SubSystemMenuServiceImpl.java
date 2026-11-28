package cn.jonhon.jump.module.system.service.user;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemCommonMenuRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemCommonMenuSaveReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemMenuListReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemMenuRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemMenuSaveReqVO;
import cn.jonhon.jump.module.system.dal.dataobject.user.SubSystemDO;
import cn.jonhon.jump.module.system.dal.dataobject.user.SubSystemMenuDO;
import cn.jonhon.jump.module.system.dal.mysql.user.SubSystemMapper;
import cn.jonhon.jump.module.system.dal.mysql.user.SubSystemMenuMapper;
import cn.jonhon.jump.module.system.dal.mysql.user.SubSystemRoleMenuMapper;
import cn.jonhon.jump.module.system.enums.permission.MenuTypeEnum;
import cn.jonhon.jump.module.system.util.MenuStyleHelper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;
import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.jonhon.jump.framework.common.exception.enums.GlobalErrorCodeConstants.BAD_REQUEST;
import static cn.jonhon.jump.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.jonhon.jump.framework.common.exception.util.ServiceExceptionUtil.exception0;
import static cn.jonhon.jump.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.jonhon.jump.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.jonhon.jump.module.system.enums.ErrorCodeConstants.*;

@Service
@Validated
@Slf4j
public class SubSystemMenuServiceImpl implements SubSystemMenuService {

    private static final Long ID_ROOT = 0L;

    /** 通用菜单模板的保留 subSystemId */
    private static final Long COMMON_TEMPLATE_SUB_SYSTEM_ID = 0L;

    @Resource
    private SubSystemMenuMapper subSystemMenuMapper;
    @Resource
    private SubSystemMapper subSystemMapper;
    @Resource
    private SubSystemRoleMenuMapper subSystemRoleMenuMapper;
    @Resource
    private SubSystemUserQuickNavService subSystemUserQuickNavService;
    @Resource
    private SubSystemRoleQuickNavService subSystemRoleQuickNavService;
    @Resource
    private cn.jonhon.jump.module.system.service.permission.MenuColorService menuColorService;
    @Resource
    private SubSystemPermissionContextService subSystemPermissionContextService;
    @Resource
    private SubSystemAccessService subSystemAccessService;

    @Override
    public List<SubSystemMenuRespVO> getSubSystemMenuList(SubSystemMenuListReqVO reqVO) {
        // 可管系统范围：受限时强制只查授权系统（null=不受限）
        java.util.Set<Long> allowedSubSystemIds = subSystemAccessService.getAllowedSubSystemIds(
                cn.jonhon.jump.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
        if (reqVO.getSubSystemId() != null) {
            validateSubSystemExists(reqVO.getSubSystemId());
        } else if (allowedSubSystemIds != null && allowedSubSystemIds.isEmpty()) {
            return Collections.emptyList();
        }
        List<SubSystemMenuDO> list = subSystemMenuMapper.selectList(reqVO, allowedSubSystemIds);
        return buildRespList(list);
    }

    @Override
    public SubSystemMenuRespVO getSubSystemMenu(Long id) {
        SubSystemMenuDO menu = validateSubSystemMenuExists(id);
        List<SubSystemMenuRespVO> list = buildRespList(Collections.singletonList(menu));
        return list.isEmpty() ? convertToRespVO(menu, null) : list.get(0);
    }

    @Override
    public Long createSubSystemMenu(SubSystemMenuSaveReqVO createReqVO) {
        validateSubSystemExists(createReqVO.getSubSystemId());
        validateParentMenu(createReqVO.getSubSystemId(), createReqVO.getParentId(), null);
        validateMenuName(createReqVO.getSubSystemId(), createReqVO.getParentId(), createReqVO.getName(), null);
        validateMenuPath(createReqVO);
        normalizeMenuStyle(createReqVO);

        SubSystemMenuDO menu = convertToDO(createReqVO);
        try {
            subSystemMenuMapper.insert(menu);
        } catch (BadSqlGrammarException ex) {
            // 通用菜单副本等新列未升级时报「表结构未升级」，比兜底的「系统异常」可排查
            throw exception(SUB_SYSTEM_SCHEMA_OUTDATED);
        }
        // 与角色菜单变更一致：清该系统门户 my-menus / 权限包并 bump 版本，在线用户切系统或打开全部应用时重拉
        subSystemPermissionContextService.evictBySubSystemId(menu.getSubSystemId());
        return menu.getId();
    }

    @Override
    public void updateSubSystemMenu(SubSystemMenuSaveReqVO updateReqVO) {
        SubSystemMenuDO existMenu = validateSubSystemMenuExists(updateReqVO.getId());
        // 有子菜单时不能改成按钮，否则子菜单会挂在按钮下、门户树整段消失
        if (MenuTypeEnum.BUTTON.getType().equals(updateReqVO.getType())
                && subSystemMenuMapper.selectCountByParentId(updateReqVO.getId()) > 0) {
            throw exception(SUB_SYSTEM_MENU_TYPE_BUTTON_HAS_CHILDREN);
        }
        updateReqVO.setSubSystemId(existMenu.getSubSystemId());
        validateSubSystemExists(updateReqVO.getSubSystemId());
        validateParentMenu(updateReqVO.getSubSystemId(), updateReqVO.getParentId(), updateReqVO.getId());
        validateMenuName(updateReqVO.getSubSystemId(), updateReqVO.getParentId(), updateReqVO.getName(), updateReqVO.getId());
        validateMenuPath(updateReqVO);
        normalizeMenuStyle(updateReqVO);

        SubSystemMenuDO updateObj = convertToDO(updateReqVO);
        try {
            subSystemMenuMapper.updateById(updateObj);
            // 从一级移到子级时 styleId 需显式清空：updateById 会跳过 null，
            // 否则旧颜色会留在库里（子菜单本应继承父级）
            if (updateReqVO.getParentId() != null
                    && !MenuStyleHelper.isFirstLevelMenu(updateReqVO.getParentId())) {
                subSystemMenuMapper.update(null, new LambdaUpdateWrapper<SubSystemMenuDO>()
                        .eq(SubSystemMenuDO::getId, updateReqVO.getId())
                        .set(SubSystemMenuDO::getStyleId, null));
            }
            // 删掉说明书时请求里是空串，updateById 不会把已有地址写成空
            if (StrUtil.isBlank(updateReqVO.getManualUrl())) {
                subSystemMenuMapper.update(null, new LambdaUpdateWrapper<SubSystemMenuDO>()
                        .eq(SubSystemMenuDO::getId, updateReqVO.getId())
                        .set(SubSystemMenuDO::getManualUrl, null));
            }
        } catch (BadSqlGrammarException ex) {
            throw exception(SUB_SYSTEM_SCHEMA_OUTDATED);
        }
        subSystemPermissionContextService.evictByMenuId(updateReqVO.getId());
        subSystemUserQuickNavService.evictCacheByMenuIds(collectQuickNavAffectedMenuIds(updateReqVO.getId()));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSubSystemMenu(Long id) {
        validateSubSystemMenuExists(id);
        if (subSystemMenuMapper.selectCountByParentId(id) > 0) {
            throw exception(SUB_SYSTEM_MENU_EXISTS_CHILDREN);
        }
        // 先按角色-菜单反查受影响用户并清权限包，再删关联。顺序反了 evict 会查到空集。
        subSystemPermissionContextService.evictByMenuId(id);
        subSystemUserQuickNavService.evictCacheByMenuIds(Collections.singletonList(id));
        subSystemUserQuickNavService.deleteByMenuId(id);
        subSystemRoleQuickNavService.deleteByMenuId(id);
        subSystemRoleMenuMapper.deleteListByMenuId(id);
        subSystemMenuMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSubSystemMenuList(List<Long> ids) {
        ids.forEach(id -> {
            validateSubSystemMenuExists(id);
            if (subSystemMenuMapper.selectCountByParentId(id) > 0) {
                throw exception(SUB_SYSTEM_MENU_EXISTS_CHILDREN);
            }
        });
        ids.forEach(subSystemPermissionContextService::evictByMenuId);
        subSystemUserQuickNavService.evictCacheByMenuIds(ids);
        subSystemUserQuickNavService.deleteByMenuIds(ids);
        subSystemRoleQuickNavService.deleteByMenuIds(ids);
        subSystemRoleMenuMapper.deleteListByMenuIds(ids);
        subSystemMenuMapper.deleteByIds(ids);
    }

    private List<SubSystemMenuRespVO> buildRespList(List<SubSystemMenuDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, SubSystemDO> subSystemMap = convertMap(
                subSystemMapper.selectListByIds(convertSet(list, SubSystemMenuDO::getSubSystemId)),
                SubSystemDO::getId);
        return list.stream()
                .map(menu -> convertToRespVO(menu, subSystemMap.get(menu.getSubSystemId())))
                .collect(Collectors.toList());
    }

    private SubSystemMenuRespVO convertToRespVO(SubSystemMenuDO menu, SubSystemDO subSystem) {
        SubSystemMenuRespVO vo = new SubSystemMenuRespVO();
        vo.setId(menu.getId());
        vo.setSubSystemId(menu.getSubSystemId());
        if (subSystem != null) {
            vo.setClientName(subSystem.getSystemName());
        }
        vo.setName(menu.getMenuName());
        vo.setPermission(menu.getPerms());
        vo.setType(convertTypeFromDb(menu.getType()));
        vo.setSort(menu.getOrderNum());
        vo.setParentId(menu.getParentId());
        vo.setPath(menu.getPath());
        vo.setIcon(menu.getIcon());
        vo.setStyleId(menu.getStyleId());
        vo.setComponent(menu.getComponent());
        vo.setComponentName(menu.getComponentName());
        vo.setStatus(menu.getStatus());
        vo.setVisible(menu.getVisible() != null && menu.getVisible() == 0);
        vo.setKeepAlive(menu.getIsCache() != null && menu.getIsCache() == 0);
        vo.setAlwaysShow(menu.getAlwaysShow() != null && menu.getAlwaysShow() == 1);
        vo.setManualUrl(menu.getManualUrl());
        vo.setCreateTime(menu.getCreateTime());
        return vo;
    }

    private SubSystemMenuDO convertToDO(SubSystemMenuSaveReqVO reqVO) {
        SubSystemMenuDO menu = new SubSystemMenuDO();
        menu.setId(reqVO.getId());
        menu.setSubSystemId(reqVO.getSubSystemId());
        menu.setMenuName(reqVO.getName());
        menu.setPerms(reqVO.getPermission());
        menu.setType(convertTypeToDb(reqVO.getType()));
        menu.setOrderNum(reqVO.getSort());
        menu.setParentId(reqVO.getParentId());
        menu.setPath(reqVO.getPath());
        menu.setIcon(reqVO.getIcon());
        menu.setStyleId(reqVO.getStyleId());
        menu.setComponent(reqVO.getComponent());
        menu.setComponentName(reqVO.getComponentName());
        menu.setStatus(reqVO.getStatus());
        menu.setVisible(Boolean.FALSE.equals(reqVO.getVisible()) ? 1 : 0);
        menu.setIsCache(Boolean.FALSE.equals(reqVO.getKeepAlive()) ? 1 : 0);
        menu.setAlwaysShow(Boolean.TRUE.equals(reqVO.getAlwaysShow()) ? 1 : 0);
        menu.setManualUrl(reqVO.getManualUrl());
        menu.setIsFrame(isExternalLink(reqVO.getPath()) ? 0 : 1);
        return menu;
    }

    /** 仅一级菜单可配置颜色，子菜单继承一级菜单颜色 */
    private void normalizeMenuStyle(SubSystemMenuSaveReqVO reqVO) {
        if (!ID_ROOT.equals(reqVO.getParentId())) {
            reqVO.setStyleId(null);
            return;
        }
        menuColorService.validateMenuColorExists(reqVO.getStyleId());
    }

    private boolean isExternalLink(String path) {
        return StrUtil.isNotBlank(path) && (path.startsWith("http://") || path.startsWith("https://"));
    }

    private String convertTypeToDb(Integer type) {
        if (MenuTypeEnum.DIR.getType().equals(type)) {
            return "M";
        }
        if (MenuTypeEnum.MENU.getType().equals(type)) {
            return "C";
        }
        if (MenuTypeEnum.BUTTON.getType().equals(type)) {
            return "F";
        }
        return "M";
    }

    private Integer convertTypeFromDb(String type) {
        if ("M".equals(type)) {
            return MenuTypeEnum.DIR.getType();
        }
        if ("C".equals(type)) {
            return MenuTypeEnum.MENU.getType();
        }
        if ("F".equals(type)) {
            return MenuTypeEnum.BUTTON.getType();
        }
        return MenuTypeEnum.DIR.getType();
    }

    private SubSystemDO validateSubSystemExists(Long subSystemId) {
        SubSystemDO subSystem = subSystemMapper.selectById(subSystemId);
        if (subSystem == null) {
            throw exception(SUB_SYSTEM_NOT_EXISTS);
        }
        // 可管系统范围校验：受限角色只能操作授权系统（通用菜单模板保留区 0 不走此校验）
        if (!COMMON_TEMPLATE_SUB_SYSTEM_ID.equals(subSystemId)) {
            subSystemAccessService.checkAccessible(subSystemId);
        }
        return subSystem;
    }

    private SubSystemMenuDO validateSubSystemMenuExists(Long id) {
        SubSystemMenuDO menu = subSystemMenuMapper.selectById(id);
        if (menu == null) {
            throw exception(SUB_SYSTEM_MENU_NOT_EXISTS);
        }
        // 可管系统范围校验：受限角色只能操作授权系统的菜单（通用菜单模板保留区 0 除外）
        if (!COMMON_TEMPLATE_SUB_SYSTEM_ID.equals(menu.getSubSystemId())) {
            subSystemAccessService.checkAccessible(menu.getSubSystemId());
        }
        return menu;
    }

    private void validateParentMenu(Long subSystemId, Long parentId, Long selfId) {
        if (ObjectUtil.equal(ID_ROOT, parentId)) {
            return;
        }
        if (selfId != null && ObjectUtil.equal(parentId, selfId)) {
            throw exception(SUB_SYSTEM_MENU_PARENT_ERROR);
        }
        Set<Long> seen = new HashSet<>();
        Long current = parentId;
        while (current != null && !ObjectUtil.equal(ID_ROOT, current)) {
            if (!seen.add(current) || (selfId != null && ObjectUtil.equal(current, selfId))) {
                throw exception(SUB_SYSTEM_MENU_PARENT_ERROR);
            }
            SubSystemMenuDO node = subSystemMenuMapper.selectById(current);
            if (node == null || !ObjectUtil.equal(node.getSubSystemId(), subSystemId)) {
                throw exception(SUB_SYSTEM_MENU_PARENT_NOT_EXISTS);
            }
            // 按钮不能有下级：否则门户树会把挂在其下的菜单整段过滤掉
            if (!"M".equals(node.getType()) && !"C".equals(node.getType())) {
                throw exception(SUB_SYSTEM_MENU_PARENT_TYPE_INVALID);
            }
            current = node.getParentId();
        }
    }

    /** 只有菜单必须填路由地址；目录和按钮可空 */
    private void validateMenuPath(SubSystemMenuSaveReqVO reqVO) {
        if (!MenuTypeEnum.MENU.getType().equals(reqVO.getType())) {
            return;
        }
        if (StrUtil.isBlank(reqVO.getPath())) {
            throw exception0(BAD_REQUEST.getCode(), "路由地址不能为空");
        }
    }

    private void validateMenuName(Long subSystemId, Long parentId, String name, Long selfId) {
        if (StrUtil.isBlank(name)) {
            return;
        }
        SubSystemMenuDO menu = subSystemMenuMapper.selectBySubSystemIdAndParentIdAndName(subSystemId, parentId, name);
        if (menu != null && !ObjectUtil.equal(menu.getId(), selfId)) {
            log.warn("[validateMenuName][子系统({}) 菜单名称({}) 在同一父菜单下已存在重名，仅提醒不拦截]",
                    subSystemId, name);
        }
    }

    // ==================== 通用菜单（模板 + 多子系统副本同步） ====================

    @Override
    public List<SubSystemCommonMenuRespVO> getCommonMenuList() {
        List<SubSystemMenuDO> templates = subSystemMenuMapper.selectCommonTemplateList();
        if (CollUtil.isEmpty(templates)) {
            return Collections.emptyList();
        }
        List<SubSystemMenuDO> copies = subSystemMenuMapper.selectAllSharedCopies();
        Map<Long, List<SubSystemMenuDO>> copiesBySource = copies.stream()
                .collect(Collectors.groupingBy(SubSystemMenuDO::getSharedSourceId));
        Map<Long, SubSystemDO> subSystemMap = convertMap(
                subSystemMapper.selectListByIds(convertSet(copies, SubSystemMenuDO::getSubSystemId)),
                SubSystemDO::getId);
        // 可管系统范围：受限时列表只展示授权系统上的挂载；仅挂在不可见系统上的模板对当前人隐藏
        Set<Long> allowedSubSystemIds = currentAllowedSubSystemIds();
        List<SubSystemCommonMenuRespVO> result = new ArrayList<>();
        for (SubSystemMenuDO template : templates) {
            List<SubSystemMenuDO> mounts = copiesBySource.getOrDefault(template.getId(), Collections.emptyList());
            if (allowedSubSystemIds != null) {
                List<SubSystemMenuDO> visibleMounts = mounts.stream()
                        .filter(copy -> allowedSubSystemIds.contains(copy.getSubSystemId()))
                        .collect(Collectors.toList());
                if (visibleMounts.isEmpty() && !mounts.isEmpty()) {
                    continue;
                }
                mounts = visibleMounts;
            }
            SubSystemCommonMenuRespVO vo = new SubSystemCommonMenuRespVO();
            vo.setId(template.getId());
            vo.setName(template.getMenuName());
            vo.setType(convertTypeFromDb(template.getType()));
            vo.setPath(template.getPath());
            vo.setPermission(template.getPerms());
            vo.setIcon(template.getIcon());
            vo.setSort(template.getOrderNum());
            vo.setStatus(template.getStatus());
            vo.setManualUrl(template.getManualUrl());
            vo.setCreateTime(template.getCreateTime());
            vo.setSubSystemIds(mounts.stream().map(SubSystemMenuDO::getSubSystemId).collect(Collectors.toList()));
            vo.setSubSystemNames(mounts.stream()
                    .map(copy -> {
                        SubSystemDO sys = subSystemMap.get(copy.getSubSystemId());
                        return sys != null ? sys.getSystemName() : String.valueOf(copy.getSubSystemId());
                    })
                    .collect(Collectors.toList()));
            result.add(vo);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createCommonMenu(SubSystemCommonMenuSaveReqVO createReqVO) {
        SubSystemMenuDO template = buildCommonTemplateFromReqVO(createReqVO, null);
        try {
            subSystemMenuMapper.insert(template);
        } catch (BadSqlGrammarException ex) {
            // 副本标记列 shared_source_id 未升级时缺列，提示执行升级脚本
            throw exception(SUB_SYSTEM_SCHEMA_OUTDATED);
        }
        // 向选中的子系统复制副本
        Set<Long> subSystemIds = normalizeMountIds(createReqVO.getSubSystemIds());
        for (Long subSystemId : subSystemIds) {
            validateSubSystemExists(subSystemId);
            try {
                subSystemMenuMapper.insert(buildCommonCopy(template, subSystemId));
            } catch (BadSqlGrammarException ex) {
                throw exception(SUB_SYSTEM_SCHEMA_OUTDATED);
            }
            subSystemPermissionContextService.evictBySubSystemId(subSystemId);
        }
        return template.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateCommonMenu(SubSystemCommonMenuSaveReqVO updateReqVO) {
        SubSystemMenuDO template = validateCommonTemplateExists(updateReqVO.getId());
        // 本次提交的挂载目标须都在可管范围内（不受限时直接通过）
        Set<Long> requestedIds = normalizeMountIds(updateReqVO.getSubSystemIds());
        for (Long subSystemId : requestedIds) {
            validateSubSystemExists(subSystemId);
        }
        List<SubSystemMenuDO> copies = subSystemMenuMapper.selectListBySharedSourceId(template.getId());
        Set<Long> mountedIds = copies.stream().map(SubSystemMenuDO::getSubSystemId).collect(Collectors.toSet());
        // 受限角色看不到其他系统的挂载，保存时保留这些副本，避免误卸
        Set<Long> allowedSubSystemIds = currentAllowedSubSystemIds();
        Set<Long> targetIds = new HashSet<>(requestedIds);
        if (allowedSubSystemIds != null) {
            for (Long mountedId : mountedIds) {
                if (!allowedSubSystemIds.contains(mountedId)) {
                    targetIds.add(mountedId);
                }
            }
        }
        // 1. 更新模板
        SubSystemMenuDO updateObj = buildCommonTemplateFromReqVO(updateReqVO, template.getId());
        try {
            subSystemMenuMapper.updateById(updateObj);
        } catch (BadSqlGrammarException ex) {
            throw exception(SUB_SYSTEM_SCHEMA_OUTDATED);
        }
        // 2. 同步仍保留的、且在可管范围内的副本（不可见系统的副本内容不动）
        for (SubSystemMenuDO copy : copies) {
            if (!targetIds.contains(copy.getSubSystemId()) || !canAccessSubSystem(allowedSubSystemIds, copy.getSubSystemId())) {
                continue;
            }
            SubSystemMenuDO copyUpdate = buildCommonCopy(updateObj, copy.getSubSystemId());
            copyUpdate.setId(copy.getId());
            copyUpdate.setParentId(copy.getParentId());
            copyUpdate.setOrderNum(copy.getOrderNum());
            // 显示/停用归各子系统自主管理：模板同步不得覆盖子系统单独设置的开关
            copyUpdate.setStatus(copy.getStatus());
            try {
                subSystemMenuMapper.updateById(copyUpdate);
            } catch (BadSqlGrammarException ex) {
                throw exception(SUB_SYSTEM_SCHEMA_OUTDATED);
            }
            subSystemPermissionContextService.evictBySubSystemId(copy.getSubSystemId());
        }
        // 3. 对齐挂载：新增的子系统补副本；取消的删副本（不可见系统的挂载已并入 targetIds，不会被删）
        for (Long subSystemId : targetIds) {
            if (mountedIds.contains(subSystemId)) {
                continue;
            }
            validateSubSystemExists(subSystemId);
            try {
                subSystemMenuMapper.insert(buildCommonCopy(updateObj, subSystemId));
            } catch (BadSqlGrammarException ex) {
                throw exception(SUB_SYSTEM_SCHEMA_OUTDATED);
            }
            subSystemPermissionContextService.evictBySubSystemId(subSystemId);
        }
        for (SubSystemMenuDO copy : copies) {
            if (!targetIds.contains(copy.getSubSystemId())) {
                validateCommonCopyDeletable(copy);
                deleteCommonCopyQuietly(copy);
                subSystemPermissionContextService.evictBySubSystemId(copy.getSubSystemId());
            }
        }
    }

    /** 取子系统名称用于错误提示定位 */
    private String subSystemMapName(Long subSystemId) {
        SubSystemDO sys = subSystemMapper.selectById(subSystemId);
        return sys != null ? sys.getSystemName() : String.valueOf(subSystemId);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteCommonMenu(Long id) {
        SubSystemMenuDO template = validateCommonTemplateExists(id);
        List<SubSystemMenuDO> copies = subSystemMenuMapper.selectListBySharedSourceId(id);
        Set<Long> allowedSubSystemIds = currentAllowedSubSystemIds();
        // 受限角色只卸自己可管系统上的副本；其他系统仍挂着时保留模板
        List<SubSystemMenuDO> toDelete = new ArrayList<>();
        boolean keepTemplate = false;
        for (SubSystemMenuDO copy : copies) {
            if (canAccessSubSystem(allowedSubSystemIds, copy.getSubSystemId())) {
                toDelete.add(copy);
            } else {
                keepTemplate = true;
            }
        }
        for (SubSystemMenuDO copy : toDelete) {
            validateCommonCopyDeletable(copy);
        }
        for (SubSystemMenuDO copy : toDelete) {
            deleteCommonCopyQuietly(copy);
            subSystemPermissionContextService.evictBySubSystemId(copy.getSubSystemId());
        }
        if (!keepTemplate) {
            subSystemMenuMapper.deleteById(template.getId());
        }
    }

    /** 当前登录人可管的业务系统；null = 不受限（内部调用或任一启用角色未配置） */
    private Set<Long> currentAllowedSubSystemIds() {
        return subSystemAccessService.getAllowedSubSystemIds(
                cn.jonhon.jump.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
    }

    /** allowed 为 null 表示不受限，任意系统都可操作 */
    private boolean canAccessSubSystem(Set<Long> allowedSubSystemIds, Long subSystemId) {
        return allowedSubSystemIds == null || allowedSubSystemIds.contains(subSystemId);
    }

    /** 副本删除：有子菜单仍阻断；角色/快捷导航级联清理不拦截 */
    private void validateCommonCopyDeletable(SubSystemMenuDO copy) {
        if (subSystemMenuMapper.selectCountByParentId(copy.getId()) > 0) {
            throw exception(SUB_SYSTEM_COMMON_MENU_COPY_HAS_CHILDREN,
                    subSystemMapName(copy.getSubSystemId()));
        }
    }

    private void deleteCommonCopyQuietly(SubSystemMenuDO copy) {
        Long menuId = copy.getId();
        subSystemUserQuickNavService.evictCacheByMenuIds(Collections.singletonList(menuId));
        subSystemUserQuickNavService.deleteByMenuId(menuId);
        subSystemRoleQuickNavService.deleteByMenuId(menuId);
        subSystemRoleMenuMapper.deleteListByMenuId(menuId);
        subSystemMenuMapper.deleteById(menuId);
    }

    private SubSystemMenuDO validateCommonTemplateExists(Long id) {
        SubSystemMenuDO template = subSystemMenuMapper.selectById(id);
        if (template == null || !COMMON_TEMPLATE_SUB_SYSTEM_ID.equals(template.getSubSystemId())) {
            throw exception(SUB_SYSTEM_MENU_NOT_EXISTS);
        }
        return template;
    }

    /** 通用菜单模板/副本内容统一从 SaveReqVO 构建 */
    private SubSystemMenuDO buildCommonTemplateFromReqVO(SubSystemCommonMenuSaveReqVO reqVO, Long id) {
        SubSystemMenuDO menu = new SubSystemMenuDO();
        menu.setId(id);
        menu.setSubSystemId(COMMON_TEMPLATE_SUB_SYSTEM_ID);
        menu.setSharedSourceId(null);
        menu.setParentId(ID_ROOT);
        applyCommonMenuContent(menu, reqVO);
        return menu;
    }

    private SubSystemMenuDO buildCommonCopy(SubSystemMenuDO template, Long subSystemId) {
        SubSystemMenuDO copy = new SubSystemMenuDO();
        copy.setSubSystemId(subSystemId);
        copy.setSharedSourceId(template.getId());
        copy.setParentId(ID_ROOT);
        copy.setOrderNum(template.getOrderNum());
        copy.setMenuName(template.getMenuName());
        copy.setType(template.getType());
        copy.setPath(template.getPath());
        copy.setPerms(template.getPerms());
        copy.setIcon(template.getIcon());
        copy.setStyleId(template.getStyleId());
        copy.setComponent(template.getComponent());
        copy.setComponentName(template.getComponentName());
        copy.setStatus(template.getStatus());
        copy.setVisible(template.getVisible());
        copy.setIsCache(template.getIsCache());
        copy.setAlwaysShow(template.getAlwaysShow());
        copy.setManualUrl(template.getManualUrl());
        copy.setIsFrame(template.getIsFrame());
        copy.setQuery(template.getQuery());
        copy.setRemark(template.getRemark());
        return copy;
    }

    private void applyCommonMenuContent(SubSystemMenuDO menu, SubSystemCommonMenuSaveReqVO reqVO) {
        menu.setMenuName(reqVO.getName());
        menu.setPerms(reqVO.getPermission());
        menu.setType(convertTypeToDb(reqVO.getType()));
        menu.setOrderNum(reqVO.getSort() != null ? reqVO.getSort() : 0);
        menu.setPath(reqVO.getPath());
        menu.setIcon(reqVO.getIcon());
        // 状态缺省为开启，避免 null 状态在各子系统菜单管理/门户树展示异常
        menu.setStatus(reqVO.getStatus() != null ? reqVO.getStatus() : 0);
        menu.setManualUrl(reqVO.getManualUrl());
        menu.setVisible(0);
        menu.setIsCache(0);
        menu.setAlwaysShow(0);
        menu.setIsFrame(isExternalLink(reqVO.getPath()) ? 0 : 1);
    }

    private Set<Long> normalizeMountIds(List<Long> subSystemIds) {
        if (CollUtil.isEmpty(subSystemIds)) {
            return new HashSet<>();
        }
        return new HashSet<>(subSystemIds);
    }

    private Collection<Long> collectQuickNavAffectedMenuIds(Long menuId) {
        if (menuId == null) {
            return Collections.emptyList();
        }
        Set<Long> menuIds = new LinkedHashSet<>();
        menuIds.add(menuId);
        SubSystemMenuDO menu = subSystemMenuMapper.selectById(menuId);
        if (menu != null && "M".equals(menu.getType())) {
            collectDescendantMenuIds(menuId, menuIds);
        }
        return menuIds;
    }

    private void collectDescendantMenuIds(Long parentId, Set<Long> collector) {
        List<SubSystemMenuDO> children = subSystemMenuMapper.selectList(SubSystemMenuDO::getParentId, parentId);
        if (CollUtil.isEmpty(children)) {
            return;
        }
        for (SubSystemMenuDO child : children) {
            if (child == null || child.getId() == null) {
                continue;
            }
            if (!collector.add(child.getId())) {
                continue;
            }
            if ("M".equals(child.getType())) {
                collectDescendantMenuIds(child.getId(), collector);
            }
        }
    }

}
