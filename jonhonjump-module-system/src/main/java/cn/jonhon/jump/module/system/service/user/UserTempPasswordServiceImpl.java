package cn.jonhon.jump.module.system.service.user;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.StrUtil;
import cn.jonhon.jump.framework.common.enums.CommonStatusEnum;
import cn.jonhon.jump.framework.common.pojo.PageResult;
import cn.jonhon.jump.framework.datapermission.core.util.DataPermissionUtils;
import cn.jonhon.jump.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.jonhon.jump.framework.security.core.util.SecurityFrameworkUtils;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordCreateReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordCreateRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordPageReqVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordTargetListRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.temppassword.UserTempPasswordTargetRespVO;
import cn.jonhon.jump.module.system.dal.dataobject.dept.DeptDO;
import cn.jonhon.jump.module.system.dal.dataobject.permission.RoleDO;
import cn.jonhon.jump.module.system.dal.dataobject.user.AdminUserDO;
import cn.jonhon.jump.module.system.dal.dataobject.user.UserTempPasswordDO;
import cn.jonhon.jump.module.system.dal.mysql.user.AdminUserMapper;
import cn.jonhon.jump.module.system.dal.mysql.user.UserTempPasswordMapper;
import cn.jonhon.jump.module.system.enums.permission.DataScopeEnum;
import cn.jonhon.jump.module.system.service.dept.DeptService;
import cn.jonhon.jump.module.system.service.permission.PermissionService;
import cn.jonhon.jump.module.system.service.permission.RoleService;
import lombok.extern.slf4j.Slf4j;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.jonhon.jump.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.jonhon.jump.module.system.enums.ErrorCodeConstants.*;

/**
 * 用户临时登录密码 Service 实现
 */
@Service
@Validated
@Slf4j
public class UserTempPasswordServiceImpl implements UserTempPasswordService {

    /** 临时密码明文长度 */
    private static final int PASSWORD_LENGTH = 12;
    /** 去掉易混字符（0O1lI）与符号，方便手工输入 */
    private static final String PASSWORD_CHARS = "23456789abcdefghjkmnpqrstuvwxyzABCDEFGHJKLMNPQRSTUVWXYZ";
    private static final Set<Integer> ALLOWED_DURATIONS = Collections.unmodifiableSet(
            new LinkedHashSet<>(Arrays.asList(30, 60, 90, 180)));

    @Resource
    private UserTempPasswordMapper userTempPasswordMapper;
    @Resource
    private AdminUserMapper adminUserMapper;
    @Resource
    private PermissionService permissionService;
    @Resource
    private RoleService roleService;
    @Resource
    private DeptService deptService;
    @Resource
    private PasswordEncoder passwordEncoder;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public UserTempPasswordCreateRespVO createTempPassword(UserTempPasswordCreateReqVO reqVO) {
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        if (Objects.equals(loginUserId, reqVO.getUserId())) {
            throw exception(USER_TEMP_PWD_TARGET_SELF);
        }
        if (!ALLOWED_DURATIONS.contains(reqVO.getDurationMinutes())) {
            throw exception(USER_TEMP_PWD_DURATION_INVALID);
        }
        // 先忽略数据权限把人查出来，再按部门范围拒绝；否则部门外的人会被挡成「用户不存在」
        AdminUserDO target = DataPermissionUtils.executeIgnore(() -> adminUserMapper.selectById(reqVO.getUserId()));
        if (target == null) {
            throw exception(USER_NOT_EXISTS);
        }
        if (CommonStatusEnum.isDisable(target.getStatus())) {
            throw exception(USER_TEMP_PWD_TARGET_DISABLED);
        }
        assertTargetManageable(loginUserId, target);

        LocalDateTime now = LocalDateTime.now();
        // 同一用户同时只保留一个有效临时密码：旧的直接作废
        List<UserTempPasswordDO> activeList = userTempPasswordMapper.selectActiveListByUserId(target.getId(), now);
        for (UserTempPasswordDO old : activeList) {
            revokeRecord(old.getId());
        }

        String rawPassword = generatePassword();
        UserTempPasswordDO record = new UserTempPasswordDO();
        record.setUserId(target.getId());
        record.setPassword(passwordEncoder.encode(rawPassword));
        record.setPlainPassword(rawPassword);
        record.setDurationMinutes(reqVO.getDurationMinutes());
        record.setExpireTime(now.plusMinutes(reqVO.getDurationMinutes()));
        record.setUsedCount(0);
        record.setStatus(UserTempPasswordDO.STATUS_ACTIVE);
        record.setRemark(StrUtil.trimToNull(reqVO.getRemark()));
        userTempPasswordMapper.insert(record);
        log.info("[createTempPassword] applicant={} targetUser={} duration={}min recordId={} expireTime={}",
                loginUserId, target.getId(), reqVO.getDurationMinutes(), record.getId(), record.getExpireTime());

        UserTempPasswordCreateRespVO respVO = new UserTempPasswordCreateRespVO();
        respVO.setPassword(rawPassword);
        respVO.setUsername(target.getUsername());
        respVO.setNickname(target.getNickname());
        respVO.setExpireTime(record.getExpireTime());
        return respVO;
    }

    @Override
    public void revokeTempPassword(Long id) {
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        UserTempPasswordDO record = userTempPasswordMapper.selectById(id);
        if (record == null) {
            throw exception(USER_TEMP_PWD_REVOKE_FAIL);
        }
        // 创建人本人可作废；数据权限为全部的账号可作废任何记录
        boolean byCreator = String.valueOf(loginUserId).equals(String.valueOf(record.getCreator()));
        if (!byCreator && resolveManagedDeptIds(loginUserId) != null) {
            throw exception(USER_TEMP_PWD_REVOKE_FAIL);
        }
        if (!UserTempPasswordDO.STATUS_ACTIVE.equals(record.getStatus())) {
            throw exception(USER_TEMP_PWD_REVOKE_FAIL);
        }
        revokeRecord(record.getId());
    }

    /** 作废并清掉明文，过期后也不能再查看 */
    private void revokeRecord(Long id) {
        userTempPasswordMapper.update(null, new LambdaUpdateWrapper<UserTempPasswordDO>()
                .eq(UserTempPasswordDO::getId, id)
                .set(UserTempPasswordDO::getStatus, UserTempPasswordDO.STATUS_REVOKED)
                .set(UserTempPasswordDO::getPlainPassword, null));
    }

    /** 过期后清掉明文 */
    private void clearPlainPassword(Long id) {
        userTempPasswordMapper.update(null, new LambdaUpdateWrapper<UserTempPasswordDO>()
                .eq(UserTempPasswordDO::getId, id)
                .set(UserTempPasswordDO::getPlainPassword, null));
    }

    @Override
    public PageResult<UserTempPasswordRespVO> getTempPasswordPage(UserTempPasswordPageReqVO reqVO) {
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        // 数据权限为全部时看全部记录；否则只看自己申请的
        boolean unrestricted = resolveManagedDeptIds(loginUserId) == null;
        PageResult<UserTempPasswordDO> pageResult = userTempPasswordMapper
                .selectPage(unrestricted ? null : String.valueOf(loginUserId), reqVO);
        if (CollUtil.isEmpty(pageResult.getList())) {
            return new PageResult<>(Collections.emptyList(), pageResult.getTotal());
        }
        Set<Long> userIds = pageResult.getList().stream()
                .map(UserTempPasswordDO::getUserId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        userIds.add(loginUserId);
        // 申请人姓名（超管看他人记录时也需要展示）
        pageResult.getList().stream()
                .map(UserTempPasswordDO::getCreator)
                .filter(StrUtil::isNotBlank)
                .forEach(c -> {
                    try {
                        userIds.add(Long.valueOf(c));
                    } catch (NumberFormatException ignored) {
                        // creator 非数字（异常数据）时跳过
                    }
                });
        Map<Long, AdminUserDO> userMap = DataPermissionUtils.executeIgnore(() ->
                adminUserMapper.selectList(AdminUserDO::getId, userIds)).stream()
                .collect(Collectors.toMap(AdminUserDO::getId, u -> u, (a, b) -> a));
        List<UserTempPasswordRespVO> list = pageResult.getList().stream().map(record -> {
            UserTempPasswordRespVO vo = new UserTempPasswordRespVO();
            vo.setId(record.getId());
            vo.setUserId(record.getUserId());
            AdminUserDO target = userMap.get(record.getUserId());
            if (target != null) {
                vo.setUsername(target.getUsername());
                vo.setNickname(target.getNickname());
            }
            vo.setDurationMinutes(record.getDurationMinutes());
            vo.setExpireTime(record.getExpireTime());
            vo.setUsedTime(record.getUsedTime());
            vo.setUsedCount(record.getUsedCount());
            vo.setStatus(record.getStatus());
            vo.setRemark(record.getRemark());
            boolean stillActive = UserTempPasswordDO.STATUS_ACTIVE.equals(record.getStatus())
                    && record.getExpireTime() != null
                    && record.getExpireTime().isAfter(LocalDateTime.now());
            if (stillActive) {
                vo.setPlainPassword(record.getPlainPassword());
            } else if (StrUtil.isNotBlank(record.getPlainPassword())) {
                clearPlainPassword(record.getId());
            }
            try {
                vo.setCreatorUserId(Long.valueOf(String.valueOf(record.getCreator())));
            } catch (NumberFormatException ignored) {
                vo.setCreatorUserId(null);
            }
            AdminUserDO creator = vo.getCreatorUserId() != null ? userMap.get(vo.getCreatorUserId()) : null;
            if (creator != null) {
                vo.setCreatorNickname(creator.getNickname());
            }
            vo.setCreateTime(record.getCreateTime());
            return vo;
        }).collect(Collectors.toList());
        return new PageResult<>(list, pageResult.getTotal());
    }

    @Override
    public UserTempPasswordTargetListRespVO getManageableUserList(String keyword) {
        Long loginUserId = SecurityFrameworkUtils.getLoginUserId();
        // null = 数据权限为全部；空集合 = 数据权限里没有部门
        Set<Long> deptIds = resolveManagedDeptIds(loginUserId);
        if (deptIds != null && deptIds.isEmpty()) {
            UserTempPasswordTargetListRespVO empty = new UserTempPasswordTargetListRespVO();
            empty.setTotal(0L);
            empty.setList(Collections.emptyList());
            return empty;
        }

        // 关键字下推到 SQL（用户名/姓名/工号模糊），避免 LIMIT 截断后内存过滤漏人；
        // 无关键字时取最近 200 个，配合前端远程搜索
        String kw = StrUtil.trimToEmpty(keyword);
        LambdaQueryWrapperX<AdminUserDO> wrapper = new LambdaQueryWrapperX<>();
        wrapper.eq(AdminUserDO::getStatus, CommonStatusEnum.ENABLE.getStatus())
                .orderByDesc(AdminUserDO::getId);
        if (deptIds != null) {
            // 用 in(column, collection)，不要用带 boolean 的重载，避免部门条件没拼进 SQL
            wrapper.in(AdminUserDO::getDeptId, deptIds);
        }
        if (StrUtil.isNotBlank(kw)) {
            String like = "%" + kw.toLowerCase() + "%";
            wrapper.and(w -> w.apply("lower(username) like {0}", like)
                    .or().apply("lower(nickname) like {0}", like)
                    .or().apply("lower(employee_no) like {0}", like));
        } else {
            wrapper.last("LIMIT 200");
        }
        // 只按角色勾选的部门过滤，不再叠加系统默认的部门拦截（那一层会漏掉下级部门）
        List<AdminUserDO> users = DataPermissionUtils.executeIgnore(() -> adminUserMapper.selectList(wrapper));
        List<UserTempPasswordTargetRespVO> result = new ArrayList<>();
        for (AdminUserDO user : users) {
            if (Objects.equals(user.getId(), loginUserId)) {
                continue;
            }
            if (deptIds != null && (user.getDeptId() == null || !deptIds.contains(user.getDeptId()))) {
                continue;
            }
            UserTempPasswordTargetRespVO vo = new UserTempPasswordTargetRespVO();
            vo.setUserId(user.getId());
            vo.setUsername(user.getUsername());
            vo.setNickname(user.getNickname());
            vo.setEmployeeNo(user.getEmployeeNo());
            result.add(vo);
        }
        LambdaQueryWrapperX<AdminUserDO> countWrapper = new LambdaQueryWrapperX<>();
        countWrapper.eq(AdminUserDO::getStatus, CommonStatusEnum.ENABLE.getStatus())
                .ne(loginUserId != null, AdminUserDO::getId, loginUserId);
        if (deptIds != null) {
            countWrapper.in(AdminUserDO::getDeptId, deptIds);
        }
        Long total = DataPermissionUtils.executeIgnore(() -> adminUserMapper.selectCount(countWrapper));
        UserTempPasswordTargetListRespVO resp = new UserTempPasswordTargetListRespVO();
        resp.setTotal(total == null ? 0L : total);
        resp.setList(result);
        return resp;
    }

    @Override
    public boolean matchesActivePassword(Long userId, String rawPassword) {
        if (userId == null || StrUtil.isBlank(rawPassword)) {
            return false;
        }
        List<UserTempPasswordDO> activeList = userTempPasswordMapper.selectActiveListByUserId(userId, LocalDateTime.now());
        if (CollUtil.isEmpty(activeList)) {
            return false;
        }
        for (UserTempPasswordDO record : activeList) {
            if (passwordEncoder.matches(rawPassword, record.getPassword())) {
                UserTempPasswordDO patch = new UserTempPasswordDO();
                patch.setId(record.getId());
                patch.setUsedCount((record.getUsedCount() == null ? 0 : record.getUsedCount()) + 1);
                if (record.getUsedTime() == null) {
                    patch.setUsedTime(LocalDateTime.now());
                }
                userTempPasswordMapper.updateById(patch);
                log.info("[matchesActivePassword] tempPassword={} used by user={}", record.getId(), userId);
                return true;
            }
        }
        return false;
    }

    /**
     * 只取角色「指定部门」里勾选的部门，并带上这些部门的全部下级。
     * 返回 null 表示权限范围是全部；返回空集合表示没有勾选部门。
     */
    private Set<Long> resolveManagedDeptIds(Long loginUserId) {
        if (loginUserId == null) {
            return Collections.emptySet();
        }
        Set<Long> roleIds = permissionService.getUserRoleIdListByUserId(loginUserId);
        if (CollUtil.isEmpty(roleIds)) {
            return Collections.emptySet();
        }
        List<RoleDO> roles = roleService.getRoleList(roleIds);
        Set<Long> selected = new HashSet<>();
        boolean customScope = false;
        boolean allScope = false;
        for (RoleDO role : roles) {
            if (role == null || !CommonStatusEnum.ENABLE.getStatus().equals(role.getStatus())) {
                continue;
            }
            if (DataScopeEnum.DEPT_CUSTOM.getScope().equals(role.getDataScope())) {
                customScope = true;
                selected.addAll(toLongSet(role.getDataScopeDeptIds()));
                continue;
            }
            if (DataScopeEnum.ALL.getScope().equals(role.getDataScope())) {
                allScope = true;
            }
        }
        // 勾了指定部门就只认这些部门，不再放行全部人员
        if (customScope) {
            if (selected.isEmpty()) {
                return Collections.emptySet();
            }
            Set<Long> allowed = new HashSet<>(selected);
            List<DeptDO> children = DataPermissionUtils.executeIgnore(() -> deptService.getChildDeptList(selected));
            if (CollUtil.isNotEmpty(children)) {
                children.forEach(dept -> allowed.add(dept.getId()));
            }
            return allowed;
        }
        return allScope ? null : Collections.emptySet();
    }

    private Set<Long> toLongSet(Collection<?> raw) {
        if (CollUtil.isEmpty(raw)) {
            return Collections.emptySet();
        }
        Set<Long> result = new HashSet<>();
        for (Object item : raw) {
            if (item instanceof Number) {
                result.add(((Number) item).longValue());
            }
        }
        return result;
    }

    /** 目标用户的部门必须在角色数据权限勾选的部门内（权限范围为全部时不校验） */
    private void assertTargetManageable(Long loginUserId, AdminUserDO target) {
        Set<Long> deptIds = resolveManagedDeptIds(loginUserId);
        if (deptIds == null) {
            return;
        }
        if (target.getDeptId() == null || !deptIds.contains(target.getDeptId())) {
            throw exception(USER_TEMP_PWD_TARGET_OUT_OF_SCOPE);
        }
    }

    /** 随机生成 12 位密码：去易混字符，保证含数字/小写/大写 */
    private String generatePassword() {
        SecureRandom random = new SecureRandom();
        char[] chars = new char[PASSWORD_LENGTH];
        // 首位分别从 数字/小写/大写 区段各保证一个
        chars[0] = PASSWORD_CHARS.charAt(random.nextInt(8));                       // 2-9
        chars[1] = PASSWORD_CHARS.charAt(8 + random.nextInt(23));                  // a-z（去易混）
        chars[2] = PASSWORD_CHARS.charAt(31 + random.nextInt(23));                 // A-Z（去易混）
        for (int i = 3; i < PASSWORD_LENGTH; i++) {
            chars[i] = PASSWORD_CHARS.charAt(random.nextInt(PASSWORD_CHARS.length()));
        }
        // 打乱固定位置的三类字符
        for (int i = chars.length - 1; i > 0; i--) {
            int j = random.nextInt(i + 1);
            char tmp = chars[i];
            chars[i] = chars[j];
            chars[j] = tmp;
        }
        return new String(chars);
    }

}
