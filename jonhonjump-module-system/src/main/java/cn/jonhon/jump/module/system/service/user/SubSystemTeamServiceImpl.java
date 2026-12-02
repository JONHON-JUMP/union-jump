package cn.jonhon.jump.module.system.service.user;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.ObjectUtil;
import cn.hutool.core.util.StrUtil;
import cn.jonhon.jump.framework.common.exception.ServiceException;
import cn.jonhon.jump.framework.common.pojo.PageResult;
import cn.jonhon.jump.framework.common.util.object.BeanUtils;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemTeamCreateRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemTeamExternalRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemTeamPageReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemTeamRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemTeamSaveReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemUsersSimpleRespVO;
import cn.jonhon.jump.module.system.dal.dataobject.dept.DeptDO;
import cn.jonhon.jump.module.system.dal.dataobject.user.AdminUserDO;
import cn.jonhon.jump.module.system.dal.dataobject.user.SubSystemDO;
import cn.jonhon.jump.module.system.dal.dataobject.user.SubSystemTeamDO;
import cn.jonhon.jump.module.system.dal.dataobject.user.SubSystemUsersDO;
import cn.jonhon.jump.module.system.dal.mysql.dept.DeptMapper;
import cn.jonhon.jump.module.system.dal.mysql.user.AdminUserMapper;
import cn.jonhon.jump.module.system.dal.mysql.user.SubSystemMapper;
import cn.jonhon.jump.module.system.dal.mysql.user.SubSystemTeamMapper;
import cn.jonhon.jump.module.system.dal.mysql.user.SubSystemUsersMapper;
import cn.jonhon.jump.module.system.enums.user.LeafApiSceneEnum;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static cn.jonhon.jump.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.jonhon.jump.framework.common.util.collection.CollectionUtils.convertMap;
import static cn.jonhon.jump.framework.common.util.collection.CollectionUtils.convertSet;
import static cn.jonhon.jump.module.system.enums.ErrorCodeConstants.*;

@Service
@Validated
public class SubSystemTeamServiceImpl implements SubSystemTeamService {

    @Resource
    private SubSystemTeamMapper subSystemTeamMapper;
    @Resource
    private SubSystemMapper subSystemMapper;
    @Resource
    private SubSystemUsersMapper subSystemUsersMapper;
    @Resource
    private AdminUserMapper adminUserMapper;
    @Resource
    private DeptMapper deptMapper;
    @Resource
    private SubSystemAccessService subSystemAccessService;
    @Resource
    private LeafApiBindingService leafApiBindingService;
    @Resource
    private SubSystemApiConfigService subSystemApiConfigService;

    @Override
    public PageResult<SubSystemTeamRespVO> getSubSystemTeamPage(SubSystemTeamPageReqVO pageReqVO) {
        // 可管系统范围：受限时强制只查授权系统（null=不受限）
        java.util.Set<Long> allowedSubSystemIds = subSystemAccessService.getAllowedSubSystemIds(
                cn.jonhon.jump.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId());
        if (pageReqVO.getSubSystemId() != null) {
            validateSubSystemExists(pageReqVO.getSubSystemId());
        } else if (allowedSubSystemIds != null && allowedSubSystemIds.isEmpty()) {
            return new PageResult<>(java.util.Collections.emptyList(), 0L);
        }
        PageResult<SubSystemTeamDO> pageResult = subSystemTeamMapper.selectPage(pageReqVO, allowedSubSystemIds);
        return new PageResult<>(buildRespList(pageResult.getList()), pageResult.getTotal());
    }

    @Override
    public List<SubSystemTeamRespVO> getSubSystemTeamExportList(Long subSystemId, String workshopCode) {
        validateSubSystemExists(subSystemId);
        subSystemAccessService.checkAccessible(subSystemId);
        return buildRespList(subSystemTeamMapper.selectListByLeaf(subSystemId, workshopCode));
    }

    @Override
    public SubSystemTeamRespVO getSubSystemTeam(Long id) {
        SubSystemTeamDO team = validateSubSystemTeamExists(id);
        return buildResp(team);
    }

    @Override
    public SubSystemTeamCreateRespVO createSubSystemTeam(SubSystemTeamSaveReqVO createReqVO) {
        validateSubSystemExists(createReqVO.getSubSystemId());
        validateDeptIfPresent(createReqVO.getDeptId());
        createReqVO.setWorkshopCode(requireWorkshopCode(createReqVO.getWorkshopCode()));
        createReqVO.setTeamName(StrUtil.trim(createReqVO.getTeamName()));
        // 编码来源：外部系统班组导入会带对方真实编码（沿用并标记已关联）；
        // 页面新建不传编码（前端已删），走本地默认。这里只规范空白，分支里再落
        boolean importedWithCode = StrUtil.isNotBlank(createReqVO.getTeamCode());
        createReqVO.setTeamCode(StrUtil.trimToNull(createReqVO.getTeamCode()));
        fillTeamLeaderName(createReqVO);
        if (StrUtil.isBlank(createReqVO.getTeamName())) {
            throw exception(SUB_SYSTEM_EMPLOYEE_API_ERROR, "班组名称不能为空");
        }
        // 勾选同步：按车间拉班组列表，用班组名称对上唯一编码。对不上也落本地，并带回提示。
        boolean syncedWithCode = false;
        String warnMessage = null;
        if (Boolean.TRUE.equals(createReqVO.getSyncToExternal())) {
            String workshopCode = createReqVO.getWorkshopCode();
            String teamName = createReqVO.getTeamName();
            Long queryApiId = leafApiBindingService.requireApiSubSystemId(
                    createReqVO.getSubSystemId(), workshopCode, LeafApiSceneEnum.TEAM_QUERY);
            validateTeamDuplicate(createReqVO.getSubSystemId(), teamName, null, null);
            List<String> matched = listExternalTeamCodesByName(queryApiId, workshopCode, teamName);
            if (matched.size() == 1) {
                // 车间里已经有唯一同名，不再调新增，直接用对方编码
                createReqVO.setTeamCode(matched.get(0));
                syncedWithCode = true;
            } else if (matched.size() > 1) {
                createReqVO.setTeamCode("");
                warnMessage = "业务系统该车间已有 " + matched.size()
                        + " 条名称同为「" + teamName + "」的班组，没有再次新建，也无法确定用哪一个编码。"
                        + "JUMP 已保存这条班组，班组编码为空。请用【关联外部】手工选择，不要再次新建。";
            } else {
                Long createApiId = leafApiBindingService.requireApiSubSystemId(
                        createReqVO.getSubSystemId(), workshopCode, LeafApiSceneEnum.TEAM_CREATE);
                subSystemApiConfigService.pushExternalTeamCreate(
                        createApiId, workshopCode, teamName, teamName);
                try {
                    matched = listExternalTeamCodesByName(queryApiId, workshopCode, teamName);
                } catch (ServiceException ex) {
                    matched = Collections.emptyList();
                    warnMessage = "业务系统已新增班组，但按车间编号回查班组失败：" + ex.getMessage()
                            + "。JUMP 已保存这条班组，班组编码为空。请用【关联外部】补上编码，不要再次新建。";
                }
                if (warnMessage == null && matched.size() == 1) {
                    createReqVO.setTeamCode(matched.get(0));
                    syncedWithCode = true;
                } else if (warnMessage == null) {
                    createReqVO.setTeamCode("");
                    warnMessage = matched.isEmpty()
                            ? "业务系统已新增班组，但按车间编号查回的班组里，没有名称正好是「" + teamName
                            + "」的一条，没能取到班组编码。JUMP 已保存这条班组，班组编码为空。请用【关联外部】补上编码，不要再次新建。"
                            : "业务系统已新增班组，但该车间有 " + matched.size()
                            + " 条名称同为「" + teamName + "」的班组，无法确定编码。"
                            + "JUMP 已保存这条班组，班组编码为空。请用【关联外部】手工选择，不要再次新建。";
                } else {
                    createReqVO.setTeamCode("");
                }
            }
        } else if (createReqVO.getTeamCode() == null) {
            createReqVO.setTeamCode(createReqVO.getTeamName());
        }
        validateTeamDuplicate(createReqVO.getSubSystemId(), createReqVO.getTeamName(),
                createReqVO.getTeamCode(), null);

        SubSystemTeamDO team = BeanUtils.toBean(createReqVO, SubSystemTeamDO.class);
        // 查到对方编码，或导入自带编码，才算已关联。只建成功、编码没对上时先记未关联。
        if (syncedWithCode || importedWithCode) {
            team.setExternalRegistered("1");
        } else if (Boolean.TRUE.equals(createReqVO.getSyncToExternal())) {
            team.setExternalRegistered("0");
        }
        subSystemTeamMapper.insert(team);
        // 新增同步链路没带班组长：对方刚建好的班组 monitorCode 是空的。
        // 本地落库成功后再补推一次（与修改链路同一套「查原值→填 monitorCode→回写」模式），
        // 失败不回滚本地，只把原因带回页面
        if (syncedWithCode && createReqVO.getTeamLeaderId() != null) {
            try {
                pushLeaderToExternal(createReqVO.getSubSystemId(), createReqVO.getWorkshopCode(),
                        createReqVO.getTeamCode(), createReqVO.getTeamLeaderId());
            } catch (ServiceException ex) {
                String reason = "班组长未能同步到业务系统：" + StrUtil.blankToDefault(ex.getMessage(), "同步失败")
                        + "。可稍后在【修改】里再次勾选同步。";
                warnMessage = warnMessage == null ? reason : warnMessage + "；" + reason;
            }
        }
        SubSystemTeamCreateRespVO resp = new SubSystemTeamCreateRespVO();
        resp.setId(team.getId());
        resp.setWarnMessage(warnMessage);
        return resp;
    }

    /**
     * 只把班组长推到对方班组（monitorCode）。先查回对方现状，
     * 调度、检验、班组能力、交付中心原样写回，避免全量覆盖语义把已有值清空。
     * 与修改链路一致：查询走 TEAM_QUERY 叶子绑定，推送走 TEAM_UPDATE 叶子绑定（未配置时由
     * pushExternalTeamUpdate 内部回退新增接口）。
     */
    private void pushLeaderToExternal(Long subSystemId, String workshopCode, String teamCode, Long teamLeaderId) {
        Long queryApiId = leafApiBindingService.requireApiSubSystemId(
                subSystemId, workshopCode, LeafApiSceneEnum.TEAM_QUERY);
        Long updateApiId = leafApiBindingService.requireApiSubSystemId(
                subSystemId, workshopCode, LeafApiSceneEnum.TEAM_UPDATE);
        Map<String, String> current = subSystemApiConfigService.queryExternalTeamDetail(
                queryApiId, workshopCode, teamCode);
        if (current == null) {
            throw exception(SUB_SYSTEM_EMPLOYEE_API_ERROR,
                    "业务系统未找到班组编码【" + teamCode + "】");
        }
        SubSystemUsersDO leader = subSystemUsersMapper.selectById(teamLeaderId);
        if (leader == null || StrUtil.isBlank(leader.getUsername())) {
            throw exception(SUB_SYSTEM_EMPLOYEE_API_ERROR, "班组长没有用户账号，无法同步到业务系统");
        }
        Map<String, String> payload = new java.util.LinkedHashMap<>();
        payload.put("teamCode", teamCode);
        payload.put("workshopCode", StrUtil.blankToDefault(current.get("workshopCode"), workshopCode));
        payload.put("dispatcherCode", StrUtil.nullToEmpty(current.get("dispatcherCode")));
        payload.put("checkerCode", StrUtil.nullToEmpty(current.get("checkerCode")));
        payload.put("teamAbility", StrUtil.nullToEmpty(current.get("teamAbility")));
        payload.put("deliveryCenter", StrUtil.nullToEmpty(current.get("deliveryCenter")));
        payload.put("teamName", StrUtil.blankToDefault(current.get("teamName"), teamCode));
        payload.put("monitorCode", leader.getUsername().trim());
        subSystemApiConfigService.pushExternalTeamUpdate(updateApiId, payload);
    }

    @Override
    public String updateSubSystemTeam(SubSystemTeamSaveReqVO updateReqVO) {
        SubSystemTeamDO team = validateSubSystemTeamExists(updateReqVO.getId());
        validateSubSystemExists(updateReqVO.getSubSystemId());
        validateDeptIfPresent(updateReqVO.getDeptId());
        updateReqVO.setWorkshopCode(requireWorkshopCode(updateReqVO.getWorkshopCode()));
        updateReqVO.setTeamName(StrUtil.trim(updateReqVO.getTeamName()));
        if (StrUtil.isBlank(updateReqVO.getTeamCode())) {
            throw exception(SUB_SYSTEM_EMPLOYEE_API_ERROR, "班组编码不能为空");
        }
        validateTeamDuplicate(updateReqVO.getSubSystemId(), updateReqVO.getTeamName(),
                updateReqVO.getTeamCode(), updateReqVO.getId());
        String oldName = StrUtil.trim(team.getTeamName());
        Long oldLeaderId = team.getTeamLeaderId();
        String oldWorkshop = StrUtil.trimToEmpty(team.getWorkshopCode());
        String oldTeamCode = StrUtil.trimToEmpty(team.getTeamCode());
        String oldDescription = StrUtil.trimToEmpty(team.getDescription());
        boolean wasLinked = "1".equals(team.getExternalRegistered());
        fillTeamLeaderName(updateReqVO);

        SubSystemTeamDO updateObj = BeanUtils.toBean(updateReqVO, SubSystemTeamDO.class);
        // 系统归属不变；部门、车间编号写在班组自身
        updateObj.setSubSystemId(team.getSubSystemId());
        // 外部班组按车间归属：换了车间后原编码不再对位，视为解除关联
        // （清标记；无人员引用时编码一并还原为新班组名称，让出对方编码）
        if ("1".equals(team.getExternalRegistered())
                && !ObjectUtil.equal(StrUtil.trimToNull(team.getWorkshopCode()),
                        StrUtil.trimToNull(updateReqVO.getWorkshopCode()))) {
            updateObj.setExternalRegistered("0");
            resetTeamCodeIfNoReferences(team, updateObj, updateReqVO.getTeamName());
        }
        subSystemTeamMapper.updateById(updateObj);
        if (updateReqVO.getTeamLeaderId() == null) {
            subSystemTeamMapper.update(null, new LambdaUpdateWrapper<SubSystemTeamDO>()
                    .eq(SubSystemTeamDO::getId, updateReqVO.getId())
                    .set(SubSystemTeamDO::getTeamLeaderId, null)
                    .set(SubSystemTeamDO::getTeamLeaderName, null));
        }
        if (!Boolean.TRUE.equals(updateReqVO.getSyncToExternal())) {
            return null;
        }
        return syncTeamChangeToExternal(updateReqVO, team.getSubSystemId(), oldName, oldLeaderId,
                oldWorkshop, oldTeamCode, oldDescription, wasLinked);
    }

    /**
     * 勾选同步时，只把班组名称、班组长推到 Camstar。先按原车间和班组编码查出现状，
     * 调度、检验、班组能力、交付中心原样写回。名称和班组长都没变时不调用对方接口。
     */
    private String syncTeamChangeToExternal(SubSystemTeamSaveReqVO updateReqVO, Long subSystemId,
                                            String oldName, Long oldLeaderId, String oldWorkshop,
                                            String oldTeamCode, String oldDescription, boolean wasLinked) {
        String newName = StrUtil.trim(updateReqVO.getTeamName());
        boolean nameChanged = !StrUtil.equals(oldName, newName);
        boolean leaderChanged = !ObjectUtil.equal(oldLeaderId, updateReqVO.getTeamLeaderId());
        boolean workshopChanged = !StrUtil.equals(oldWorkshop, StrUtil.trimToEmpty(updateReqVO.getWorkshopCode()));
        boolean descriptionChanged = !StrUtil.equals(oldDescription, StrUtil.trimToEmpty(updateReqVO.getDescription()));
        if (!nameChanged && !leaderChanged) {
            if (!workshopChanged && !descriptionChanged) {
                return "保存成功，无修改项";
            }
            if (wasLinked && workshopChanged) {
                return "修改成功，业务系统无修改项。修改车间编号后已解除外部关联";
            }
            return "修改成功，业务系统无修改项";
        }
        if (!wasLinked || StrUtil.isBlank(oldTeamCode)) {
            return "未关联外部班组，班组名称和班组长只保存在 JUMP";
        }
        try {
            Long queryApiId = leafApiBindingService.requireApiSubSystemId(
                    subSystemId, oldWorkshop, LeafApiSceneEnum.TEAM_QUERY);
            Long updateApiId = leafApiBindingService.requireApiSubSystemId(
                    subSystemId, oldWorkshop, LeafApiSceneEnum.TEAM_UPDATE);
            Map<String, String> current = subSystemApiConfigService.queryExternalTeamDetail(
                    queryApiId, oldWorkshop, oldTeamCode);
            if (current == null) {
                return "JUMP 已保存，但业务系统未找到班组编码【" + oldTeamCode + "】，没有同步";
            }
            Map<String, String> payload = new java.util.LinkedHashMap<>();
            payload.put("teamCode", oldTeamCode);
            payload.put("workshopCode", StrUtil.blankToDefault(current.get("workshopCode"), oldWorkshop));
            payload.put("dispatcherCode", StrUtil.nullToEmpty(current.get("dispatcherCode")));
            payload.put("checkerCode", StrUtil.nullToEmpty(current.get("checkerCode")));
            payload.put("teamAbility", StrUtil.nullToEmpty(current.get("teamAbility")));
            payload.put("deliveryCenter", StrUtil.nullToEmpty(current.get("deliveryCenter")));
            payload.put("teamName", newName);
            payload.put("monitorCode", resolveLeaderUserCode(updateReqVO));
            subSystemApiConfigService.pushExternalTeamUpdate(updateApiId, payload);
            if (workshopChanged) {
                return "修改成功，已同步到业务系统。修改车间编号后 JUMP 已解除外部关联";
            }
            return "修改成功，已同步到业务系统";
        } catch (ServiceException ex) {
            return "JUMP 已保存，但同步到业务系统失败：" + StrUtil.blankToDefault(ex.getMessage(), "同步失败");
        }
    }

    /** Camstar 班组长字段 monitorCode 要人员账号，不用姓名。清空班组长时传空。 */
    private String resolveLeaderUserCode(SubSystemTeamSaveReqVO reqVO) {
        if (reqVO.getTeamLeaderId() == null) {
            return "";
        }
        SubSystemUsersDO user = subSystemUsersMapper.selectById(reqVO.getTeamLeaderId());
        if (user == null || StrUtil.isBlank(user.getUsername())) {
            throw exception(SUB_SYSTEM_EMPLOYEE_API_ERROR, "班组长没有用户账号，无法同步到业务系统");
        }
        return user.getUsername().trim();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSubSystemTeam(Long id) {
        SubSystemTeamDO team = validateSubSystemTeamExists(id);
        validateTeamNotAssigned(team);
        subSystemTeamMapper.deleteById(id);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteSubSystemTeamList(List<Long> ids) {
        ids.forEach(id -> {
            SubSystemTeamDO team = validateSubSystemTeamExists(id);
            validateTeamNotAssigned(team);
        });
        subSystemTeamMapper.deleteByIds(ids);
    }

    @Override
    public List<SubSystemUsersSimpleRespVO> getUserSimpleList(Long subSystemId) {
        validateSubSystemExists(subSystemId);
        List<SubSystemUsersDO> users = subSystemUsersMapper.selectListBySubSystemId(subSystemId);
        if (CollUtil.isEmpty(users)) {
            return Collections.emptyList();
        }
        Map<Long, AdminUserDO> mainUserMap = convertMap(
                adminUserMapper.selectList(AdminUserDO::getId, convertSet(users, SubSystemUsersDO::getMainUserId)),
                AdminUserDO::getId);
        return users.stream().map(user -> {
            SubSystemUsersSimpleRespVO vo = new SubSystemUsersSimpleRespVO();
            vo.setId(user.getId());
            vo.setUsername(StrUtil.trimToNull(user.getUsername()));
            String nickname = StrUtil.trimToNull(user.getNickname());
            if (nickname == null) {
                AdminUserDO mainUser = mainUserMap.get(user.getMainUserId());
                nickname = mainUser == null ? null : StrUtil.trimToNull(mainUser.getNickname());
            }
            vo.setNickname(nickname);
            return vo;
        }).collect(Collectors.toList());
    }

    @Override
    public List<SubSystemTeamExternalRespVO> getExternalTeamList(Long subSystemId, String workshopCode) {
        validateSubSystemExists(subSystemId);
        String workshop = requireWorkshopCode(workshopCode);
        // 查询走该车间叶子上绑定的班组查询接口，不写死接口系统
        Long queryApiId = leafApiBindingService.requireApiSubSystemId(
                subSystemId, workshop, LeafApiSceneEnum.TEAM_QUERY);
        Map<String, String> codeToName = subSystemApiConfigService.queryExternalTeams(queryApiId, workshop, null);
        return codeToName.entrySet().stream()
                .map(entry -> new SubSystemTeamExternalRespVO()
                        .setTeamCode(entry.getKey()).setTeamName(entry.getValue()))
                .sorted(java.util.Comparator.comparing(SubSystemTeamExternalRespVO::getTeamCode,
                        java.util.Comparator.nullsLast(String::compareTo)))
                .collect(Collectors.toList());
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void bindExternalTeam(Long id, String externalTeamCode) {
        SubSystemTeamDO team = validateSubSystemTeamExists(id);
        String code = StrUtil.trimToNull(externalTeamCode);
        SubSystemTeamDO updateObj = new SubSystemTeamDO();
        updateObj.setId(id);
        if (code == null) {
            // 解除关联：清标记。没有人员引用时编码一并还原为班组名称（本地默认），
            // 让出对方编码给其他班组【关联外部】；有引用时保留编码避免悬空
            updateObj.setExternalRegistered("0");
            resetTeamCodeIfNoReferences(team, updateObj, team.getTeamName());
        } else {
            // 保存关联：对方编码回写 team_code，人员推送按编码调组直接可用
            validateExternalCodeAvailable(team, code);
            assertExternalTeamExists(team, code);
            updateObj.setTeamCode(code);
            updateObj.setExternalRegistered("1");
            // 编码变化时，把挂旧编码的人员一并迁到新编码，避免引用悬空
            if (!ObjectUtil.equal(StrUtil.trimToNull(team.getTeamCode()), code)) {
                subSystemUsersMapper.updateTeamReferences(team.getSubSystemId(),
                        StrUtil.trim(team.getTeamCode()), code);
            }
        }
        subSystemTeamMapper.updateById(updateObj);
    }

    /** 无人员引用时把班组编码还原为给定的班组名称（本地默认）；有引用时不动，避免悬空 */
    private void resetTeamCodeIfNoReferences(SubSystemTeamDO team, SubSystemTeamDO updateObj, String fallbackName) {
        Long refCount = subSystemUsersMapper.selectCountBySubSystemIdAndTeamId(
                team.getSubSystemId(), StrUtil.trim(team.getTeamCode()));
        String fallback = StrUtil.trimToNull(fallbackName);
        if ((refCount != null && refCount > 0) || fallback == null) {
            return;
        }
        // 还原值也可能恰好撞上其他班组占用的编码（如改名后等于对方的外部编码）：
        // 宁可不还原（保留旧编码、只清关联标记），也不制造两行同码
        SubSystemTeamDO clash = subSystemTeamMapper.selectBySubSystemIdAndTeamCode(team.getSubSystemId(), fallback);
        if (clash == null || ObjectUtil.equal(clash.getId(), team.getId())) {
            updateObj.setTeamCode(fallback);
        }
    }

    /**
     * 关联外部前校验编码未被同系统其他班组占用。占用方分两种提示：
     * 已关联外部 = 真实冲突；未关联（解除后保留或本地默认撞上）= 指名让用户先给占用方改绑，
     * 否则用户只看到"编码已存在"无从下手。
     */
    private void validateExternalCodeAvailable(SubSystemTeamDO team, String code) {
        SubSystemTeamDO occupier = subSystemTeamMapper.selectBySubSystemIdAndTeamCode(team.getSubSystemId(), code);
        if (occupier == null || ObjectUtil.equal(occupier.getId(), team.getId())) {
            return;
        }
        if ("1".equals(occupier.getExternalRegistered())) {
            throw exception(SUB_SYSTEM_TEAM_CODE_DUPLICATE,
                    code + "，已被班组【" + occupier.getTeamName() + "】关联占用");
        }
        throw exception(SUB_SYSTEM_TEAM_CODE_DUPLICATE,
                code + "，仍被未关联外部的班组【" + occupier.getTeamName() + "】占用，请先为该班组改绑其他编码");
    }

    /** 保存关联前到对方系统核实编码真实存在（可能已在外部被删），避免人员推送调组时才暴露 */
    private void assertExternalTeamExists(SubSystemTeamDO team, String code) {
        String workshop = StrUtil.trimToNull(team.getWorkshopCode());
        if (workshop == null) {
            throw exception(SUB_SYSTEM_EMPLOYEE_API_ERROR, "班组未配置车间编号，无法校验外部班组，请先修改班组补全车间");
        }
        Long queryApiId = leafApiBindingService.requireApiSubSystemId(
                team.getSubSystemId(), workshop, LeafApiSceneEnum.TEAM_QUERY);
        Map<String, String> existing = subSystemApiConfigService.queryExternalTeams(queryApiId, workshop, code);
        if (!existing.containsKey(code)) {
            throw exception(SUB_SYSTEM_EMPLOYEE_API_ERROR,
                    "外部系统车间【" + workshop + "】不存在班组编码【" + code + "】，请重新查询选择");
        }
    }

    private List<SubSystemTeamRespVO> buildRespList(List<SubSystemTeamDO> list) {
        if (CollUtil.isEmpty(list)) {
            return Collections.emptyList();
        }
        Map<Long, SubSystemDO> subSystemMap = convertMap(
                subSystemMapper.selectListByIds(convertSet(list, SubSystemTeamDO::getSubSystemId)),
                SubSystemDO::getId);
        java.util.Set<Long> deptIds = list.stream()
                .map(SubSystemTeamDO::getDeptId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, DeptDO> deptMap = CollUtil.isEmpty(deptIds)
                ? Collections.emptyMap()
                : convertMap(deptMapper.selectBatchIds(deptIds), DeptDO::getId);
        return list.stream().map(team -> {
            SubSystemTeamRespVO vo = BeanUtils.toBean(team, SubSystemTeamRespVO.class);
            SubSystemDO subSystem = subSystemMap.get(team.getSubSystemId());
            if (subSystem != null) {
                vo.setClientName(subSystem.getSystemName());
            }
            DeptDO dept = deptMap.get(team.getDeptId());
            if (dept != null) {
                vo.setDeptName(dept.getName());
            }
            // 车间编号取班组自身字段，不再从车间对照兜底
            vo.setWorkshopCode(team.getWorkshopCode());
            return vo;
        }).collect(Collectors.toList());
    }

    private SubSystemTeamRespVO buildResp(SubSystemTeamDO team) {
        List<SubSystemTeamRespVO> list = buildRespList(Collections.singletonList(team));
        return list.isEmpty() ? BeanUtils.toBean(team, SubSystemTeamRespVO.class) : list.get(0);
    }

    private void fillTeamLeaderName(SubSystemTeamSaveReqVO reqVO) {
        if (reqVO.getTeamLeaderId() == null) {
            reqVO.setTeamLeaderName(null);
            return;
        }
        SubSystemUsersDO user = subSystemUsersMapper.selectById(reqVO.getTeamLeaderId());
        if (user == null || !ObjectUtil.equal(user.getSubSystemId(), reqVO.getSubSystemId())) {
            throw exception(SUB_SYSTEM_TEAM_LEADER_INVALID);
        }
        AdminUserDO mainUser = adminUserMapper.selectById(user.getMainUserId());
        reqVO.setTeamLeaderName(mainUser != null ? mainUser.getNickname() : null);
    }

    /** 部门可选；有值时只校验部门存在，不再要求已做车间对照 */
    private void validateDeptIfPresent(Long deptId) {
        if (deptId == null) {
            return;
        }
        if (deptMapper.selectById(deptId) == null) {
            throw exception(SUB_SYSTEM_WORKSHOP_DEPT_INVALID);
        }
    }

    private SubSystemDO validateSubSystemExists(Long subSystemId) {
        SubSystemDO subSystem = subSystemMapper.selectById(subSystemId);
        if (subSystem == null) {
            throw exception(SUB_SYSTEM_NOT_EXISTS);
        }
        // 可管系统范围校验：受限角色只能操作授权系统
        subSystemAccessService.checkAccessible(subSystemId);
        return subSystem;
    }

    private SubSystemTeamDO validateSubSystemTeamExists(Long id) {
        SubSystemTeamDO team = subSystemTeamMapper.selectById(id);
        if (team == null) {
            throw exception(SUB_SYSTEM_TEAM_NOT_EXISTS);
        }
        // 可管系统范围校验：受限角色只能操作授权系统的班组
        subSystemAccessService.checkAccessible(team.getSubSystemId());
        return team;
    }

    private void validateTeamNotAssigned(SubSystemTeamDO team) {
        Long count = subSystemUsersMapper.selectCountBySubSystemIdAndTeamId(
                team.getSubSystemId(), team.getTeamCode());
        if (count != null && count > 0) {
            throw exception(SUB_SYSTEM_TEAM_HAS_USERS);
        }
    }

    /** 车间编号必填 */
    private String requireWorkshopCode(String workshopCode) {
        String code = StrUtil.trimToNull(workshopCode);
        if (code == null) {
            throw exception(SUB_SYSTEM_EMPLOYEE_API_ERROR, "车间编号不能为空");
        }
        return code;
    }

    /**
     * 按车间拉回班组列表，再用班组名称精确过滤。返回对上的班组编码，可能是 0 条、1 条或多条。
     */
    private List<String> listExternalTeamCodesByName(Long queryApiSubSystemId, String workshopCode, String teamName) {
        String name = StrUtil.trim(teamName);
        Map<String, String> teams = subSystemApiConfigService
                .queryExternalTeams(queryApiSubSystemId, workshopCode, null);
        List<String> codes = new ArrayList<>();
        for (Map.Entry<String, String> entry : teams.entrySet()) {
            if (name.equals(StrUtil.trim(entry.getValue())) && StrUtil.isNotBlank(entry.getKey())) {
                codes.add(entry.getKey().trim());
            }
        }
        return codes;
    }

    private void validateTeamDuplicate(Long subSystemId, String teamName, String teamCode, Long id) {
        SubSystemTeamDO team = subSystemTeamMapper.selectBySubSystemIdAndTeamName(subSystemId, teamName);
        if (team != null && !ObjectUtil.equal(team.getId(), id)) {
            throw exception(SUB_SYSTEM_TEAM_NAME_DUPLICATE, teamName);
        }
        if (StrUtil.isBlank(teamCode)) {
            return;
        }
        team = subSystemTeamMapper.selectBySubSystemIdAndTeamCode(subSystemId, teamCode);
        if (team != null && !ObjectUtil.equal(team.getId(), id)) {
            throw exception(SUB_SYSTEM_TEAM_CODE_DUPLICATE, teamCode);
        }
    }

}
