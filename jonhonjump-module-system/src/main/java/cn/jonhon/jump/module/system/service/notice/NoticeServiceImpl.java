package cn.jonhon.jump.module.system.service.notice;

import cn.hutool.core.collection.CollUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import cn.jonhon.jump.framework.common.pojo.PageResult;
import cn.jonhon.jump.framework.common.util.object.BeanUtils;
import cn.jonhon.jump.framework.mybatis.core.query.LambdaQueryWrapperX;
import cn.jonhon.jump.framework.tenant.core.context.TenantContextHolder;
import cn.jonhon.jump.module.system.controller.admin.notice.vo.NoticePageReqVO;
import cn.jonhon.jump.module.system.controller.admin.notice.vo.NoticeSaveReqVO;
import cn.jonhon.jump.module.system.controller.admin.notice.vo.NoticeTargetSystemRespVO;
import cn.jonhon.jump.module.system.controller.admin.user.vo.subsystem.SubSystemHangableNodeRespVO;
import cn.jonhon.jump.module.system.dal.dataobject.dept.DeptDO;
import cn.jonhon.jump.module.system.dal.dataobject.notice.NoticeDO;
import cn.jonhon.jump.module.system.dal.dataobject.notice.NoticeDeptDO;
import cn.jonhon.jump.module.system.dal.dataobject.notice.NoticeReadDO;
import cn.jonhon.jump.module.system.dal.dataobject.user.AdminUserDO;
import cn.jonhon.jump.module.system.dal.dataobject.user.SubSystemDO;
import cn.jonhon.jump.module.system.dal.dataobject.user.SubSystemUsersDO;
import cn.jonhon.jump.module.system.dal.dataobject.user.SubSystemWorkshopDO;
import cn.jonhon.jump.module.system.dal.mysql.notice.NoticeDeptMapper;
import cn.jonhon.jump.module.system.dal.mysql.notice.NoticeMapper;
import cn.jonhon.jump.module.system.dal.mysql.notice.NoticeReadMapper;
import cn.jonhon.jump.module.system.dal.mysql.user.SubSystemMapper;
import cn.jonhon.jump.module.system.dal.mysql.user.SubSystemUsersMapper;
import cn.jonhon.jump.module.system.dal.mysql.user.SubSystemWorkshopMapper;
import cn.jonhon.jump.module.system.enums.notice.NoticeStatusEnum;
import cn.jonhon.jump.module.system.service.dept.DeptService;
import cn.jonhon.jump.module.system.service.user.AdminUserService;
import cn.jonhon.jump.module.system.service.user.SubSystemAccessService;
import cn.jonhon.jump.module.system.service.user.SubSystemWorkshopService;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.google.common.annotations.VisibleForTesting;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.validation.annotation.Validated;

import javax.annotation.Resource;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

import static cn.jonhon.jump.framework.common.exception.util.ServiceExceptionUtil.exception;
import static cn.jonhon.jump.framework.security.core.util.SecurityFrameworkUtils.getLoginUserId;
import static cn.jonhon.jump.module.system.enums.ErrorCodeConstants.NOTICE_CANNOT_EDIT_DELETED;
import static cn.jonhon.jump.module.system.enums.ErrorCodeConstants.NOTICE_DELETE_FAIL;
import static cn.jonhon.jump.module.system.enums.ErrorCodeConstants.NOTICE_DEPT_FORBIDDEN;
import static cn.jonhon.jump.module.system.enums.ErrorCodeConstants.NOTICE_DEPT_REQUIRED;
import static cn.jonhon.jump.module.system.enums.ErrorCodeConstants.NOTICE_NOT_FOUND;
import static cn.jonhon.jump.module.system.enums.ErrorCodeConstants.NOTICE_PUBLISH_FAIL;
import static cn.jonhon.jump.module.system.enums.ErrorCodeConstants.NOTICE_REVOKE_FAIL;
import static cn.jonhon.jump.module.system.enums.ErrorCodeConstants.NOTICE_STATUS_INVALID;

/**
 * 通知公告 Service 实现类
 */
@Service
@Validated
public class NoticeServiceImpl implements NoticeService {

    @Resource
    private NoticeMapper noticeMapper;
    @Resource
    private NoticeDeptMapper noticeDeptMapper;
    @Resource
    private NoticeReadMapper noticeReadMapper;
    @Resource
    private AdminUserService adminUserService;
    @Resource
    private DeptService deptService;
    @Resource
    private SubSystemAccessService subSystemAccessService;
    @Resource
    private SubSystemMapper subSystemMapper;
    @Resource
    private SubSystemUsersMapper subSystemUsersMapper;
    @Resource
    private SubSystemWorkshopMapper subSystemWorkshopMapper;
    @Resource
    private SubSystemWorkshopService subSystemWorkshopService;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createNotice(NoticeSaveReqVO createReqVO) {
        NoticeDO notice = BeanUtils.toBean(createReqVO, NoticeDO.class);
        Integer status = normalizeEditableStatus(createReqVO.getStatus());
        notice.setStatus(status);
        if (NoticeStatusEnum.isPublished(status)) {
            fillPublisherInfo(notice);
            notice.setPublishTime(LocalDateTime.now());
        }
        validateTargetSystems(createReqVO.getTargetLeaves(), NoticeStatusEnum.isPublished(status));
        noticeMapper.insert(notice);
        replaceTargetSystems(notice.getId(), createReqVO.getTargetLeaves());
        return notice.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateNotice(NoticeSaveReqVO updateReqVO) {
        NoticeDO existing = validateNoticeExists(updateReqVO.getId());
        if (NoticeStatusEnum.isDeleted(existing.getStatus())) {
            throw exception(NOTICE_CANNOT_EDIT_DELETED);
        }
        assertCanManage(existing);
        Integer status = normalizeEditableStatus(updateReqVO.getStatus());
        NoticeDO updateObj = BeanUtils.toBean(updateReqVO, NoticeDO.class);
        updateObj.setStatus(status);
        if (NoticeStatusEnum.isPublished(status) && !NoticeStatusEnum.isPublished(existing.getStatus())) {
            fillPublisherInfo(updateObj);
            updateObj.setPublishTime(LocalDateTime.now());
            noticeReadMapper.deleteByNoticeId(updateReqVO.getId());
        }
        validateTargetSystems(updateReqVO.getTargetLeaves(), NoticeStatusEnum.isPublished(status));
        noticeMapper.updateById(updateObj);
        if (updateReqVO.getTargetLeaves() != null) {
            replaceTargetSystems(updateReqVO.getId(), updateReqVO.getTargetLeaves());
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteNotice(Long id) {
        NoticeDO existing = validateNoticeExists(id);
        assertCanManage(existing);
        if (NoticeStatusEnum.isDeleted(existing.getStatus())) {
            return;
        }
        int rows = noticeMapper.update(null, new LambdaUpdateWrapper<NoticeDO>()
                .eq(NoticeDO::getId, id)
                .set(NoticeDO::getStatus, NoticeStatusEnum.DELETED.getStatus()));
        if (rows <= 0) {
            throw exception(NOTICE_DELETE_FAIL);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteNoticeList(List<Long> ids) {
        if (CollUtil.isEmpty(ids)) {
            return;
        }
        for (Long id : ids) {
            deleteNotice(id);
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void publishNotice(Long id) {
        NoticeDO existing = validateNoticeExists(id);
        assertCanManage(existing);
        if (!NoticeStatusEnum.isDraft(existing.getStatus())) {
            throw exception(NOTICE_PUBLISH_FAIL);
        }
        validateTargetSystems(toLeaves(noticeDeptMapper.selectListByNoticeId(id)), true);
        NoticeDO update = new NoticeDO();
        update.setId(id);
        update.setStatus(NoticeStatusEnum.PUBLISHED.getStatus());
        update.setPublishTime(LocalDateTime.now());
        fillPublisherInfo(update);
        noticeMapper.updateById(update);
        noticeReadMapper.deleteByNoticeId(id);
    }

    @Override
    public void revokeNotice(Long id) {
        NoticeDO existing = validateNoticeExists(id);
        assertCanManage(existing);
        if (!NoticeStatusEnum.isPublished(existing.getStatus())) {
            throw exception(NOTICE_REVOKE_FAIL);
        }
        noticeMapper.update(null, new LambdaUpdateWrapper<NoticeDO>()
                .eq(NoticeDO::getId, id)
                .set(NoticeDO::getStatus, NoticeStatusEnum.DRAFT.getStatus()));
    }

    @Override
    public PageResult<NoticeDO> getNoticePage(NoticePageReqVO reqVO) {
        Long userId = getLoginUserId();
        PageResult<NoticeDO> pageResult = noticeMapper.selectScopedPage(reqVO, query -> applyManageScope(query, userId));
        fillNoticeExtras(pageResult.getList(), userId, false);
        return pageResult;
    }

    @Override
    public PageResult<NoticeDO> getWorkbenchPage(NoticePageReqVO reqVO, boolean includeRead) {
        reqVO.setStatus(NoticeStatusEnum.PUBLISHED.getStatus());
        Long userId = getLoginUserId();
        PageResult<NoticeDO> pageResult = noticeMapper.selectScopedPage(reqVO,
                query -> applyReaderScope(query, userId, !includeRead));
        fillNoticeExtras(pageResult.getList(), userId, true);
        return pageResult;
    }

    @Override
    public NoticeDO getNotice(Long id) {
        NoticeDO notice = noticeMapper.selectById(id);
        if (notice == null) {
            return null;
        }
        Long userId = getLoginUserId();
        boolean manage = canManage(notice, userId);
        fillPublisherNameIfAbsent(notice);
        fillNoticeExtras(Collections.singletonList(notice), userId, true);
        if (!manage && !Boolean.TRUE.equals(notice.getCanRead())) {
            throw exception(NOTICE_NOT_FOUND);
        }
        return notice;
    }

    @Override
    public NoticeDO getPublishedNotice(Long id) {
        NoticeDO notice = noticeMapper.selectById(id);
        fillPublisherNameIfAbsent(notice);
        if (notice == null || !NoticeStatusEnum.isPublished(notice.getStatus())) {
            throw exception(NOTICE_NOT_FOUND);
        }
        Long userId = getLoginUserId();
        fillNoticeExtras(Collections.singletonList(notice), userId, true);
        if (!Boolean.TRUE.equals(notice.getCanRead())) {
            throw exception(NOTICE_NOT_FOUND);
        }
        return notice;
    }

    @Override
    public List<NoticeTargetSystemRespVO> getTargetSystemOptions() {
        List<NoticeTargetSystemRespVO> result = new ArrayList<>();
        for (SubSystemHangableNodeRespVO node : CollUtil.emptyIfNull(subSystemWorkshopService.getHangableTree())) {
            collectLeaves(node, result);
        }
        return result;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void markNoticeRead(Long id) {
        NoticeDO notice = getPublishedNotice(id);
        Long userId = getLoginUserId();
        if (userId == null || noticeReadMapper.selectByNoticeIdAndUserId(notice.getId(), userId) != null) {
            return;
        }
        NoticeReadDO read = new NoticeReadDO();
        read.setNoticeId(notice.getId());
        read.setUserId(userId);
        read.setReadTime(LocalDateTime.now());
        noticeReadMapper.insert(read);
    }

    @VisibleForTesting
    public NoticeDO validateNoticeExists(Long id) {
        if (id == null) {
            throw exception(NOTICE_NOT_FOUND);
        }
        NoticeDO notice = noticeMapper.selectById(id);
        if (notice == null) {
            throw exception(NOTICE_NOT_FOUND);
        }
        return notice;
    }

    /**
     * 表单只允许草稿/已发布，已删除只能走删除接口
     */
    private Integer normalizeEditableStatus(Integer status) {
        if (status == null) {
            return NoticeStatusEnum.DRAFT.getStatus();
        }
        if (NoticeStatusEnum.isDraft(status) || NoticeStatusEnum.isPublished(status)) {
            return status;
        }
        throw exception(NOTICE_STATUS_INVALID);
    }

    private void fillPublisherInfo(NoticeDO notice) {
        Long userId = getLoginUserId();
        if (userId == null) {
            return;
        }
        AdminUserDO user = adminUserService.getUser(userId);
        if (user == null) {
            return;
        }
        if (StrUtil.isBlank(notice.getPublisherName())) {
            notice.setPublisherName(user.getNickname());
        }
        if (StrUtil.isBlank(notice.getDeptName()) && user.getDeptId() != null) {
            DeptDO dept = deptService.getDept(user.getDeptId());
            if (dept != null) {
                notice.setDeptName(dept.getName());
            }
        }
    }

    private void fillPublisherNameIfAbsent(NoticeDO notice) {
        if (notice == null || StrUtil.isNotBlank(notice.getPublisherName())) {
            return;
        }
        String creator = notice.getCreator();
        if (StrUtil.isBlank(creator) || !NumberUtil.isLong(creator)) {
            return;
        }
        AdminUserDO user = adminUserService.getUser(Long.valueOf(creator));
        if (user != null && StrUtil.isNotBlank(user.getNickname())) {
            notice.setPublisherName(user.getNickname());
        }
    }

    private void validateTargetSystems(List<NoticeTargetSystemRespVO> leaves, boolean publishing) {
        List<NoticeTargetSystemRespVO> normalized = normalizeLeaves(leaves);
        if (publishing && normalized.isEmpty()) {
            throw exception(NOTICE_DEPT_REQUIRED);
        }
        if (normalized.isEmpty()) {
            return;
        }
        Set<String> allowed = getTargetSystemOptions().stream()
                .map(item -> leafKey(item.getSubSystemId(), item.getWorkshopCode()))
                .collect(Collectors.toSet());
        for (NoticeTargetSystemRespVO leaf : normalized) {
            if (!allowed.contains(leafKey(leaf.getSubSystemId(), leaf.getWorkshopCode()))) {
                throw exception(NOTICE_DEPT_FORBIDDEN);
            }
        }
    }

    private void replaceTargetSystems(Long noticeId, List<NoticeTargetSystemRespVO> leaves) {
        noticeDeptMapper.deleteByNoticeId(noticeId);
        for (NoticeTargetSystemRespVO leaf : normalizeLeaves(leaves)) {
            NoticeDeptDO row = new NoticeDeptDO();
            row.setNoticeId(noticeId);
            row.setSubSystemId(leaf.getSubSystemId());
            row.setWorkshopCode(StrUtil.nullToEmpty(leaf.getWorkshopCode()).trim());
            noticeDeptMapper.insert(row);
        }
    }

    private List<NoticeTargetSystemRespVO> toLeaves(List<NoticeDeptDO> rows) {
        List<NoticeTargetSystemRespVO> leaves = new ArrayList<>();
        for (NoticeDeptDO row : CollUtil.emptyIfNull(rows)) {
            if (row.getSubSystemId() == null) {
                continue;
            }
            NoticeTargetSystemRespVO leaf = new NoticeTargetSystemRespVO();
            leaf.setSubSystemId(row.getSubSystemId());
            leaf.setWorkshopCode(StrUtil.nullToEmpty(row.getWorkshopCode()).trim());
            leaves.add(leaf);
        }
        return leaves;
    }

    private List<Long> listSystemIds(Long noticeId) {
        return noticeDeptMapper.selectListByNoticeId(noticeId).stream()
                .map(NoticeDeptDO::getSubSystemId)
                .filter(id -> id != null)
                .distinct()
                .collect(Collectors.toList());
    }

    private void fillNoticeExtras(List<NoticeDO> notices, Long userId, boolean withRead) {
        if (CollUtil.isEmpty(notices)) {
            return;
        }
        List<NoticeDO> present = notices.stream().filter(item -> item != null && item.getId() != null)
                .collect(Collectors.toList());
        if (present.isEmpty()) {
            return;
        }
        present.forEach(this::fillPublisherNameIfAbsent);
        Set<Long> noticeIds = present.stream().map(NoticeDO::getId).collect(Collectors.toSet());
        Map<Long, List<NoticeTargetSystemRespVO>> leafMap = new HashMap<>();
        for (NoticeDeptDO row : noticeDeptMapper.selectListByNoticeIds(noticeIds)) {
            if (row.getSubSystemId() == null) {
                continue;
            }
            NoticeTargetSystemRespVO leaf = new NoticeTargetSystemRespVO();
            leaf.setSubSystemId(row.getSubSystemId());
            leaf.setWorkshopCode(StrUtil.nullToEmpty(row.getWorkshopCode()).trim());
            leafMap.computeIfAbsent(row.getNoticeId(), key -> new ArrayList<>()).add(leaf);
        }
        Map<String, String> leafNames = loadLeafNames();
        Set<Long> readIds = Collections.emptySet();
        Map<String, LocalDateTime> joinedAt = Collections.emptyMap();
        LocalDateTime userCreated = null;
        if (withRead && userId != null) {
            readIds = noticeReadMapper.selectListByNoticeIdsAndUserId(noticeIds, userId).stream()
                    .map(NoticeReadDO::getNoticeId)
                    .collect(Collectors.toSet());
            joinedAt = earliestJoinTime(userId);
            AdminUserDO reader = adminUserService.getUser(userId);
            userCreated = reader == null ? null : reader.getCreateTime();
        }
        Set<String> readerLeafKeys = joinedAt.keySet();
        for (NoticeDO notice : present) {
            List<NoticeTargetSystemRespVO> targets = leafMap.getOrDefault(notice.getId(), Collections.emptyList());
            notice.setTargetLeaves(targets);
            notice.setTargetSystemLabel(targetLabel(targets, leafNames));
            boolean canRead = targets.isEmpty() || targets.stream()
                    .anyMatch(leaf -> readerLeafKeys.contains(leafKey(leaf.getSubSystemId(), leaf.getWorkshopCode())));
            notice.setCanRead(canRead);
            boolean afterJoin = publishedAfterJoin(notice, targets, joinedAt, userCreated);
            notice.setRead(readIds.contains(notice.getId()) || (withRead && !afterJoin));
        }
    }

    /** 同一系统叶子挂了多条时，用最早的创建时间当作入职时间。 */
    private Map<String, LocalDateTime> earliestJoinTime(Long userId) {
        Map<String, LocalDateTime> joinedAt = new HashMap<>();
        for (SubSystemUsersDO row : subSystemUsersMapper.selectListByMainUserId(userId)) {
            if (row.getSubSystemId() == null || row.getCreateTime() == null) {
                continue;
            }
            joinedAt.merge(leafKey(row.getSubSystemId(), row.getWorkshopId()), row.getCreateTime(),
                    (left, right) -> left.isBefore(right) ? left : right);
        }
        return joinedAt;
    }

    /**
     * 发布时间不早于挂上这片叶子的时间，才算需要提醒的新公告。
     * 没指定叶子的旧公告，比的是 JUMP 用户创建时间。
     * 没有发布时间的存量公告，用创建时间代替。
     */
    private boolean publishedAfterJoin(NoticeDO notice, List<NoticeTargetSystemRespVO> targets,
                                       Map<String, LocalDateTime> joinedAt, LocalDateTime userCreated) {
        LocalDateTime published = notice.getPublishTime() != null ? notice.getPublishTime() : notice.getCreateTime();
        if (published == null) {
            return false;
        }
        if (CollUtil.isEmpty(targets)) {
            return userCreated != null && !published.isBefore(userCreated);
        }
        for (NoticeTargetSystemRespVO leaf : targets) {
            LocalDateTime joined = joinedAt.get(leafKey(leaf.getSubSystemId(), leaf.getWorkshopCode()));
            if (joined != null && !published.isBefore(joined)) {
                return true;
            }
        }
        return false;
    }

    private String targetLabel(List<NoticeTargetSystemRespVO> targets, Map<String, String> leafNames) {
        if (CollUtil.isEmpty(targets)) {
            return "全部用户";
        }
        return targets.stream()
                .map(leaf -> leafNames.getOrDefault(leafKey(leaf.getSubSystemId(), leaf.getWorkshopCode()),
                        leafKey(leaf.getSubSystemId(), leaf.getWorkshopCode())))
                .collect(Collectors.joining("、"));
    }

    private void applyManageScope(LambdaQueryWrapperX<NoticeDO> query, Long userId) {
        SystemScope scope = currentSystemScope(userId);
        if (scope.all) {
            return;
        }
        String creator = userId == null ? "" : String.valueOf(userId);
        if (scope.systemIds.isEmpty()) {
            query.eq(NoticeDO::getCreator, creator);
            return;
        }
        String allowedSql = scope.systemIds.stream().map(String::valueOf).collect(Collectors.joining(","));
        String tenant = tenantSql("d");
        String tenant2 = tenantSql("d2");
        query.and(wrapper -> wrapper.eq(NoticeDO::getCreator, creator)
                .or()
                .apply("EXISTS (SELECT 1 FROM system_notice_dept d WHERE d.notice_id = system_notice.id "
                        + "AND d.deleted = 0" + tenant + " AND d.sub_system_id IN (" + allowedSql + ")) "
                        + "AND NOT EXISTS (SELECT 1 FROM system_notice_dept d2 WHERE d2.notice_id = system_notice.id "
                        + "AND d2.deleted = 0" + tenant2 + " AND d2.sub_system_id NOT IN (" + allowedSql + "))"));
    }

    private void applyReaderScope(LambdaQueryWrapperX<NoticeDO> query, Long userId, boolean unreadOnly) {
        String tenant = tenantSql("d");
        query.and(wrapper -> {
            wrapper.apply("NOT EXISTS (SELECT 1 FROM system_notice_dept d WHERE d.notice_id = system_notice.id "
                    + "AND d.deleted = 0" + tenant + ")");
            if (userId != null) {
                wrapper.or().apply("EXISTS (SELECT 1 FROM system_notice_dept d "
                        + "INNER JOIN sub_system_users u ON u.sub_system_id = d.sub_system_id "
                        + "AND u.deleted = 0 AND u.main_user_id = {0} "
                        + leafMatchSql("d", "u")
                        + "WHERE d.notice_id = system_notice.id AND d.deleted = 0" + tenant + ")", userId);
            }
        });
        if (unreadOnly && userId != null) {
            String readTenant = tenantSql("r");
            String userTenant = tenantSql("su");
            // 没有发布时间的存量公告用创建时间。只提醒挂上叶子之后发布的公告。
            String published = "COALESCE(system_notice.publish_time, system_notice.create_time)";
            query.apply("NOT EXISTS (SELECT 1 FROM system_notice_read r WHERE r.notice_id = system_notice.id "
                    + "AND r.deleted = 0" + readTenant + " AND r.user_id = {0})", userId);
            query.apply("("
                    + "(NOT EXISTS (SELECT 1 FROM system_notice_dept d WHERE d.notice_id = system_notice.id "
                    + "AND d.deleted = 0" + tenant + ") "
                    + "AND " + published + " >= (SELECT su.create_time FROM system_users su "
                    + "WHERE su.id = {0} AND su.deleted = 0" + userTenant + ")) "
                    + "OR EXISTS (SELECT 1 FROM system_notice_dept d "
                    + "INNER JOIN sub_system_users u ON u.sub_system_id = d.sub_system_id "
                    + "AND u.deleted = 0 AND u.main_user_id = {0} "
                    + "AND u.create_time <= " + published + " "
                    + leafMatchSql("d", "u")
                    + "WHERE d.notice_id = system_notice.id AND d.deleted = 0" + tenant + ")"
                    + ")", userId);
        }
    }

    private void assertCanManage(NoticeDO notice) {
        if (notice != null && !canManage(notice, getLoginUserId())) {
            throw exception(NOTICE_NOT_FOUND);
        }
    }

    private boolean canManage(NoticeDO notice, Long userId) {
        if (notice == null) {
            return false;
        }
        SystemScope scope = currentSystemScope(userId);
        if (scope.all) {
            return true;
        }
        if (userId != null && String.valueOf(userId).equals(notice.getCreator())) {
            return true;
        }
        List<Long> targets = notice.getId() == null ? Collections.emptyList() : listSystemIds(notice.getId());
        return !targets.isEmpty() && scope.systemIds.containsAll(targets);
    }

    private SystemScope currentSystemScope(Long userId) {
        SystemScope scope = new SystemScope();
        if (userId == null) {
            return scope;
        }
        Set<Long> allowed = subSystemAccessService.getAllowedSubSystemIds(userId);
        if (allowed == null) {
            scope.all = true;
            return scope;
        }
        scope.systemIds.addAll(allowed);
        return scope;
    }

    private void collectLeaves(SubSystemHangableNodeRespVO node, List<NoticeTargetSystemRespVO> result) {
        if (node == null) {
            return;
        }
        if ("leaf".equals(node.getNodeType())) {
            NoticeTargetSystemRespVO leaf = new NoticeTargetSystemRespVO();
            leaf.setSubSystemId(node.getSubSystemId());
            leaf.setWorkshopCode(StrUtil.nullToEmpty(node.getWorkshopCode()).trim());
            leaf.setName(node.getLabel());
            result.add(leaf);
            return;
        }
        for (SubSystemHangableNodeRespVO child : CollUtil.emptyIfNull(node.getChildren())) {
            collectLeaves(child, result);
        }
    }

    private List<NoticeTargetSystemRespVO> normalizeLeaves(List<NoticeTargetSystemRespVO> leaves) {
        if (CollUtil.isEmpty(leaves)) {
            return Collections.emptyList();
        }
        List<NoticeTargetSystemRespVO> result = new ArrayList<>();
        Set<String> seen = new LinkedHashSet<>();
        for (NoticeTargetSystemRespVO leaf : leaves) {
            if (leaf == null || leaf.getSubSystemId() == null) {
                continue;
            }
            String code = StrUtil.nullToEmpty(leaf.getWorkshopCode()).trim();
            if (!seen.add(leafKey(leaf.getSubSystemId(), code))) {
                continue;
            }
            NoticeTargetSystemRespVO normalized = new NoticeTargetSystemRespVO();
            normalized.setSubSystemId(leaf.getSubSystemId());
            normalized.setWorkshopCode(code);
            result.add(normalized);
        }
        return result;
    }

    private Map<String, String> loadLeafNames() {
        Map<String, String> names = new HashMap<>();
        for (SubSystemDO system : CollUtil.emptyIfNull(subSystemMapper.selectListOrderByOauth2ClientId())) {
            if (system.getId() != null && StrUtil.isNotBlank(system.getSystemName())) {
                names.put(leafKey(system.getId(), ""), system.getSystemName());
            }
        }
        for (SubSystemWorkshopDO workshop : CollUtil.emptyIfNull(subSystemWorkshopMapper.selectEnabledList())) {
            if (workshop.getSubSystemId() == null || StrUtil.isBlank(workshop.getWorkshopCode())) {
                continue;
            }
            String code = workshop.getWorkshopCode().trim();
            String name = StrUtil.blankToDefault(StrUtil.trim(workshop.getWorkshopName()), code);
            if (!name.contains(code)) {
                name = name + "(" + code + ")";
            }
            names.put(leafKey(workshop.getSubSystemId(), code), name);
        }
        return names;
    }

    private static String leafKey(Long subSystemId, String workshopCode) {
        return subSystemId + "|" + StrUtil.nullToEmpty(workshopCode).trim();
    }

    /** 业务用户 workshop_id 与通知叶子编号对齐。空叶子只匹配没挂车间的人。 */
    private static String leafMatchSql(String deptAlias, String userAlias) {
        return " AND ((COALESCE(" + deptAlias + ".workshop_code, '') = '' "
                + "AND (" + userAlias + ".workshop_id IS NULL OR BTRIM(" + userAlias + ".workshop_id) = '')) "
                + "OR (" + userAlias + ".workshop_id IS NOT NULL AND BTRIM(" + userAlias + ".workshop_id) = "
                + deptAlias + ".workshop_code)) ";
    }

    private String tenantSql(String alias) {
        if (TenantContextHolder.isIgnore()) {
            return "";
        }
        Long tenantId = TenantContextHolder.getTenantId();
        if (tenantId == null) {
            return "";
        }
        return " AND " + alias + ".tenant_id = " + tenantId;
    }

    private static final class SystemScope {
        private boolean all;
        private final Set<Long> systemIds = new HashSet<>();
    }

}
