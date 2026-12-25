package com.fitnote.modules.sharing.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fitnote.common.BusinessException;
import com.fitnote.common.PageVO;
import com.fitnote.common.ResultCode;
import com.fitnote.entity.ShareReport;
import com.fitnote.entity.SharedPlan;
import com.fitnote.entity.SharedTemplate;
import com.fitnote.entity.SysUser;
import com.fitnote.mapper.ShareReportMapper;
import com.fitnote.mapper.SharedPlanMapper;
import com.fitnote.mapper.SharedTemplateMapper;
import com.fitnote.mapper.SysUserMapper;
import com.fitnote.modules.notification.NotificationService;
import com.fitnote.modules.sharing.vo.ReportItemVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * 举报：用户提交 → 24 小时内 2 个不同账号（且举报信用未耗尽）举报即自动隐藏待复核 →
 * 管理端按内容整体裁定（下架 / 恢复）。
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class ReportServiceImpl implements ReportService {

    public static final String TYPE_TEMPLATE = "template";
    public static final String TYPE_PLAN = "plan";

    /** 同一内容 24 小时内达到该数量的不同举报人 → 自动隐藏。 */
    public static final int AUTO_HIDE_REPORTERS = 2;
    public static final int AUTO_HIDE_WINDOW_HOURS = 24;
    /** 累计不实举报达到该次数后，该账号的举报只记录、不再触发自动隐藏。 */
    public static final int UNFAIR_LIMIT = 3;

    /** status = 4：被举报隐藏待复核（与审计状态共用一列）。 */
    public static final int STATUS_HIDDEN = 4;
    public static final int STATUS_APPROVED = 1;
    public static final int STATUS_OFFLINE = 3;
    public static final int STATUS_PENDING = 0;

    private final ShareReportMapper reportMapper;
    private final SharedTemplateMapper templateMapper;
    private final SharedPlanMapper planMapper;
    private final SysUserMapper userMapper;
    private final NotificationService notificationService;

    @Override
    @Transactional
    public void submit(String targetType, Long targetId, Integer reason, String detail, Long userId) {
        String type = normalizeType(targetType);
        if (targetId == null) throw new BusinessException(ResultCode.BAD_REQUEST, "被举报内容不能为空");
        if (reason == null || reason < 1 || reason > 5) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "举报理由非法");
        }
        String safeDetail = detail == null ? null : detail.trim();
        if (safeDetail != null && safeDetail.length() > 200) {
            safeDetail = safeDetail.substring(0, 200);
        }

        Target target = loadTarget(type, targetId);
        if (target == null) throw new BusinessException(ResultCode.NOT_FOUND, "内容不存在或已下架");
        if (!isAccessible(target.visibility(), target.status())) {
            throw new BusinessException(ResultCode.NOT_FOUND, "内容不存在或已下架");
        }
        if (userId != null && userId.equals(target.userId())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "不能举报自己的分享");
        }

        Long exists = reportMapper.selectCount(new LambdaQueryWrapper<ShareReport>()
                .eq(ShareReport::getTargetType, type)
                .eq(ShareReport::getTargetId, targetId)
                .eq(ShareReport::getReporterUserId, userId));
        if (exists != null && exists > 0) {
            throw new BusinessException(ResultCode.CONFLICT, "已举报过该内容");
        }

        ShareReport report = new ShareReport();
        report.setTargetType(type);
        report.setTargetId(targetId);
        report.setReporterUserId(userId);
        report.setReason(reason);
        report.setDetail(safeDetail);
        report.setStatus(0);
        reportMapper.insert(report);

        maybeAutoHide(type, targetId, target);
    }

    private void maybeAutoHide(String type, Long targetId, Target target) {
        Integer status = target.status();
        Integer visibility = target.visibility();
        boolean hideable = status != null
                && (status == STATUS_APPROVED
                || (visibility != null && visibility == 0 && status == STATUS_PENDING));
        if (!hideable) return;

        LocalDateTime since = LocalDateTime.now().minusHours(AUTO_HIDE_WINDOW_HOURS);
        List<ShareReport> recent = reportMapper.selectList(new LambdaQueryWrapper<ShareReport>()
                .eq(ShareReport::getTargetType, type)
                .eq(ShareReport::getTargetId, targetId)
                .eq(ShareReport::getStatus, 0)
                .ge(ShareReport::getCreateTime, since));
        if (recent == null || recent.isEmpty()) return;

        Set<Long> qualified = new HashSet<>();
        for (ShareReport r : recent) {
            Long reporter = r.getReporterUserId();
            if (reporter == null || qualified.contains(reporter)) continue;
            if (unfairCount(reporter) >= UNFAIR_LIMIT) continue;
            qualified.add(reporter);
        }
        if (qualified.size() < AUTO_HIDE_REPORTERS) return;

        if (type.equals(TYPE_TEMPLATE)) {
            templateMapper.update(null, new LambdaUpdateWrapper<SharedTemplate>()
                    .eq(SharedTemplate::getId, targetId)
                    .set(SharedTemplate::getStatus, STATUS_HIDDEN)
                    .set(SharedTemplate::getAuditTime, LocalDateTime.now()));
        } else {
            planMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                    .eq(SharedPlan::getId, targetId)
                    .set(SharedPlan::getStatus, STATUS_HIDDEN)
                    .set(SharedPlan::getAuditTime, LocalDateTime.now()));
        }
        try {
            notificationService.notifyShareReportedHidden(target.userId(), targetId, target.name(), type);
        } catch (Exception e) {
            log.warn("举报隐藏通知失败 type={} id={}: {}", type, targetId, e.getMessage());
        }
    }

    @Override
    public PageVO<ReportItemVO> page(Integer status, String targetType, int page, int size) {
        int p = Math.max(page, 1);
        int s = size < 1 ? 10 : Math.min(size, 100);
        LambdaQueryWrapper<ShareReport> w = new LambdaQueryWrapper<>();
        if (status != null) w.eq(ShareReport::getStatus, status);
        if (StringUtils.hasText(targetType)) w.eq(ShareReport::getTargetType, targetType.trim());
        w.orderByDesc(ShareReport::getCreateTime).orderByDesc(ShareReport::getId);
        Page<ShareReport> result = reportMapper.selectPage(new Page<>(p, s), w);
        List<ShareReport> records = result.getRecords();
        if (records == null || records.isEmpty()) {
            return new PageVO<>(result.getTotal(), Collections.emptyList());
        }

        List<Long> templateIds = records.stream()
                .filter(r -> TYPE_TEMPLATE.equals(r.getTargetType()))
                .map(ShareReport::getTargetId).distinct().collect(Collectors.toList());
        List<Long> planIds = records.stream()
                .filter(r -> TYPE_PLAN.equals(r.getTargetType()))
                .map(ShareReport::getTargetId).distinct().collect(Collectors.toList());
        Map<Long, SharedTemplate> templates = templateIds.isEmpty() ? Collections.emptyMap()
                : templateMapper.selectBatchIds(templateIds).stream()
                .collect(Collectors.toMap(SharedTemplate::getId, t -> t, (a, b) -> a));
        Map<Long, SharedPlan> plans = planIds.isEmpty() ? Collections.emptyMap()
                : planMapper.selectBatchIds(planIds).stream()
                .collect(Collectors.toMap(SharedPlan::getId, p2 -> p2, (a, b) -> a));

        Set<Long> userIds = new HashSet<>();
        for (ShareReport r : records) {
            if (r.getReporterUserId() != null) userIds.add(r.getReporterUserId());
            Target t = resolveTarget(r.getTargetType(), r.getTargetId(), templates, plans);
            if (t != null && t.userId != null) userIds.add(t.userId);
        }
        Map<Long, String> names = new HashMap<>();
        if (!userIds.isEmpty()) {
            for (SysUser u : userMapper.selectBatchIds(userIds)) {
                names.put(u.getId(), u.getUsername());
            }
        }

        Map<Long, Long> unfairCache = new HashMap<>();
        List<ReportItemVO> vos = new ArrayList<>();
        for (ShareReport r : records) {
            ReportItemVO vo = new ReportItemVO();
            vo.setId(r.getId());
            vo.setTargetType(r.getTargetType());
            vo.setTargetId(r.getTargetId());
            Target t = resolveTarget(r.getTargetType(), r.getTargetId(), templates, plans);
            if (t != null) {
                vo.setTargetName(t.name);
                vo.setTargetStatus(t.status);
                vo.setTargetVisibility(t.visibility);
                vo.setAuthorId(t.userId);
                vo.setAuthorName(t.userId == null ? null : names.get(t.userId));
            }
            vo.setReporterId(r.getReporterUserId());
            vo.setReporterName(r.getReporterUserId() == null ? null : names.get(r.getReporterUserId()));
            long unfair = r.getReporterUserId() == null ? 0
                    : unfairCache.computeIfAbsent(r.getReporterUserId(), this::unfairCount);
            vo.setReporterUnfairCount(unfair);
            vo.setReason(r.getReason());
            vo.setReasonText(reasonText(r.getReason()));
            vo.setDetail(r.getDetail());
            vo.setStatus(r.getStatus());
            vo.setCreateTime(r.getCreateTime());
            vo.setHandleTime(r.getHandleTime());
            vos.add(vo);
        }
        return new PageVO<>(result.getTotal(), vos);
    }

    @Override
    @Transactional
    public void handle(String targetType, Long targetId, Integer action, Long adminId) {
        String type = normalizeType(targetType);
        if (targetId == null) throw new BusinessException(ResultCode.BAD_REQUEST, "目标 ID 必填");
        if (action == null || (action != 1 && action != 2)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "处置动作非法");
        }
        Target target = loadTarget(type, targetId);
        if (target == null) throw new BusinessException(ResultCode.NOT_FOUND, "内容不存在");

        LocalDateTime now = LocalDateTime.now();
        if (action == 1) {
            if (type.equals(TYPE_TEMPLATE)) {
                templateMapper.update(null, new LambdaUpdateWrapper<SharedTemplate>()
                        .eq(SharedTemplate::getId, targetId)
                        .set(SharedTemplate::getStatus, STATUS_OFFLINE)
                        .set(SharedTemplate::getRejectReason, "经举报核实违规")
                        .set(SharedTemplate::getAuditAdminId, adminId)
                        .set(SharedTemplate::getAuditTime, now));
                try {
                    notificationService.notifyTemplateOffline(target.userId(), targetId, target.name(), "经举报核实违规");
                } catch (Exception e) {
                    log.warn("模板违规下架通知失败 id={}: {}", targetId, e.getMessage());
                }
            } else {
                planMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                        .eq(SharedPlan::getId, targetId)
                        .set(SharedPlan::getStatus, STATUS_OFFLINE)
                        .set(SharedPlan::getRejectReason, "经举报核实违规")
                        .set(SharedPlan::getAuditAdminId, adminId)
                        .set(SharedPlan::getAuditTime, now));
                try {
                    notificationService.notifyPlanOffline(target.userId(), targetId, target.name(), "经举报核实违规");
                } catch (Exception e) {
                    log.warn("计划违规下架通知失败 id={}: {}", targetId, e.getMessage());
                }
            }
            markReports(type, targetId, 1, adminId, now);
            return;
        }

        // action == 2：不违规 → 若处于隐藏态则恢复；并把该目标的待处理举报记为不实举报（计入举报者信用）
        Integer curStatus = target.status();
        Integer curVisibility = target.visibility();
        if (curStatus != null && curStatus == STATUS_HIDDEN) {
            int restore = curVisibility != null && curVisibility == 0 ? STATUS_PENDING : STATUS_APPROVED;
            if (type.equals(TYPE_TEMPLATE)) {
                templateMapper.update(null, new LambdaUpdateWrapper<SharedTemplate>()
                        .eq(SharedTemplate::getId, targetId)
                        .set(SharedTemplate::getStatus, restore)
                        .set(SharedTemplate::getAuditTime, now));
            } else {
                planMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                        .eq(SharedPlan::getId, targetId)
                        .set(SharedPlan::getStatus, restore)
                        .set(SharedPlan::getAuditTime, now));
            }
            try {
                notificationService.notifyShareRestored(target.userId(), targetId, target.name(), type);
            } catch (Exception e) {
                log.warn("复核恢复通知失败 type={} id={}: {}", type, targetId, e.getMessage());
            }
        }
        markReports(type, targetId, 2, adminId, now);
    }

    private void markReports(String type, Long targetId, int toStatus, Long adminId, LocalDateTime now) {
        ShareReport up = new ShareReport();
        up.setStatus(toStatus);
        up.setHandleAdminId(adminId);
        up.setHandleTime(now);
        reportMapper.update(up, new LambdaUpdateWrapper<ShareReport>()
                .eq(ShareReport::getTargetType, type)
                .eq(ShareReport::getTargetId, targetId)
                .eq(ShareReport::getStatus, 0));
    }

    private long unfairCount(Long reporterId) {
        Long cnt = reportMapper.selectCount(new LambdaQueryWrapper<ShareReport>()
                .eq(ShareReport::getReporterUserId, reporterId)
                .eq(ShareReport::getStatus, 2));
        return cnt == null ? 0 : cnt;
    }

    private Target loadTarget(String type, Long id) {
        if (type.equals(TYPE_TEMPLATE)) {
            SharedTemplate t = templateMapper.selectById(id);
            return t == null ? null : new Target(t.getUserId(), t.getName(), t.getStatus(),
                    t.getVisibility() == null ? 1 : t.getVisibility());
        }
        SharedPlan p = planMapper.selectById(id);
        return p == null ? null : new Target(p.getUserId(), p.getName(), p.getStatus(),
                p.getVisibility() == null ? 1 : p.getVisibility());
    }

    private Target resolveTarget(String type, Long id, Map<Long, SharedTemplate> templates, Map<Long, SharedPlan> plans) {
        if (type.equals(TYPE_TEMPLATE)) {
            SharedTemplate t = templates.get(id);
            return t == null ? null : new Target(t.getUserId(), t.getName(), t.getStatus(),
                    t.getVisibility() == null ? 1 : t.getVisibility());
        }
        SharedPlan p = plans.get(id);
        return p == null ? null : new Target(p.getUserId(), p.getName(), p.getStatus(),
                p.getVisibility() == null ? 1 : p.getVisibility());
    }

    /** 可被举报的状态：私密未上架（可解析私链）或公开已上架。 */
    private boolean isAccessible(Integer visibility, Integer status) {
        if (status == null) return false;
        int vis = visibility == null ? 1 : visibility;
        return (vis == 0 && status == STATUS_PENDING) || (vis == 1 && status == STATUS_APPROVED);
    }

    private String normalizeType(String targetType) {
        String t = targetType == null ? "" : targetType.trim().toLowerCase();
        if (!t.equals(TYPE_TEMPLATE) && !t.equals(TYPE_PLAN)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "目标类型非法");
        }
        return t;
    }

    private String reasonText(Integer reason) {
        if (reason == null) return "其他";
        switch (reason) {
            case 1: return "广告引流";
            case 2: return "垃圾信息";
            case 3: return "不良信息";
            case 4: return "侵权抄袭";
            default: return "其他";
        }
    }

    private record Target(Long userId, String name, Integer status, int visibility) {
    }
}