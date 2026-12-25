package com.fitnote.modules.plan.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitnote.common.BusinessException;
import com.fitnote.common.PageVO;
import com.fitnote.common.ResultCode;
import com.fitnote.entity.SharedPlan;
import com.fitnote.mapper.SharedPlanMapper;
import com.fitnote.modules.notification.NotificationService;
import com.fitnote.modules.plan.dto.PlanAuditDTO;
import com.fitnote.modules.plan.dto.PlanOfflineDTO;
import com.fitnote.modules.plan.vo.AuditPlanVO;
import com.fitnote.modules.plan.vo.PlanDayVO;
import com.fitnote.modules.plan.vo.PlanTagVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PlanAuditServiceImpl implements PlanAuditService {

    private final SharedPlanMapper sharedPlanMapper;
    private final PlanLoadHelper loadHelper;
    private final PlanSnapshotValidator snapshotValidator;
    private final ObjectMapper objectMapper;
    private final NotificationService notificationService;

    @Override
    public PageVO<AuditPlanVO> auditPage(Integer page, Integer size, Integer status) {
        int p = page == null || page < 1 ? 1 : page;
        int s = size == null || size < 1 ? 10 : size;

        LambdaQueryWrapper<SharedPlan> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(SharedPlan.class, t -> !"plan_data".equals(t.getColumn()));
        // 仅「申请上架广场」的分享进入审核队列；仅链接可见的私密分享不在这里
        wrapper.eq(SharedPlan::getVisibility, 1);
        if (status != null) {
            wrapper.eq(SharedPlan::getStatus, status);
        }
        wrapper.orderByDesc(SharedPlan::getCreateTime);

        Page<SharedPlan> result = sharedPlanMapper.selectPage(new Page<>(p, s), wrapper);
        List<SharedPlan> records = result.getRecords();
        if (records.isEmpty()) {
            return new PageVO<>(result.getTotal(), Collections.emptyList());
        }

        List<Long> ids = records.stream().map(SharedPlan::getId).collect(Collectors.toList());
        Map<Long, List<PlanTagVO>> tagMap = loadHelper.loadTags(ids);
        Set<Long> userIds = records.stream()
                .map(SharedPlan::getUserId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> userNames = loadHelper.loadUserNames(userIds);

        List<AuditPlanVO> vos = records.stream().map(plan -> toVO(plan,
                tagMap.getOrDefault(plan.getId(), Collections.emptyList()),
                plan.getUserId() == null ? null : userNames.get(plan.getUserId()),
                false)).collect(Collectors.toList());
        return new PageVO<>(result.getTotal(), vos);
    }

    @Override
    public AuditPlanVO auditDetail(Long id) {
        SharedPlan plan = sharedPlanMapper.selectById(id);
        if (plan == null) throw new BusinessException(ResultCode.NOT_FOUND, "计划不存在");
        AuditPlanVO vo = toVO(plan,
                loadHelper.loadTags(Collections.singletonList(id)).getOrDefault(id, Collections.emptyList()),
                loadHelper.resolveUserName(plan.getUserId()), true);
        return vo;
    }

    @Override
    public void audit(Long id, PlanAuditDTO dto, Long adminId) {
        SharedPlan plan = sharedPlanMapper.selectById(id);
        if (plan == null) throw new BusinessException(ResultCode.NOT_FOUND, "计划不存在");
        if (plan.getStatus() == null || plan.getStatus() != 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "仅待审核状态可审核");
        }
        if (plan.getVisibility() != null && plan.getVisibility() != 1) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "该分享仅链接可见，未申请上架广场");
        }

        List<Integer> rejectDays = Collections.emptyList();
        if (dto.getStatus() == 2) {
            String reason = dto.getRejectReason() == null ? "" : dto.getRejectReason().trim();
            if (reason.isEmpty()) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "驳回原因必填");
            }
            rejectDays = sanitizeRejectDays(dto.getRejectDays(), plan.getLength());
        }

        SharedPlan up = new SharedPlan();
        up.setId(id);
        up.setStatus(dto.getStatus());
        up.setAuditAdminId(adminId);
        up.setAuditTime(LocalDateTime.now());
        if (dto.getStatus() == 2) {
            up.setRejectReason(dto.getRejectReason().trim());
            up.setRejectDaysJson(toJson(rejectDays));
        } else {
            up.setRejectReason(null);
            up.setRejectDaysJson(null);
        }
        sharedPlanMapper.updateById(up);

        // 审核结果通知：驳回（type=7）与人工通过上架（type=10）
        try {
            if (dto.getStatus() == 2) {
                notificationService.notifyPlanRejected(plan.getUserId(), plan.getId(), plan.getName(),
                        dto.getRejectReason().trim());
            } else if (dto.getStatus() == 1) {
                notificationService.notifyShareApproved(plan.getUserId(), plan.getId(), plan.getName(), "plan");
            }
        } catch (Exception e) {
            log.warn("计划审核通知发送失败 planId={}: {}", id, e.getMessage());
        }
    }

    @Override
    public void offline(Long id, PlanOfflineDTO dto, Long adminId) {
        SharedPlan plan = sharedPlanMapper.selectById(id);
        if (plan == null) throw new BusinessException(ResultCode.NOT_FOUND, "计划不存在");
        // 仅已上架（status=1）计划可下架；待审核（0）/ 已驳回（2）/ 已下架（3）不允许此接口操作
        if (plan.getStatus() == null || plan.getStatus() != 1) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "仅已上架的计划可下架");
        }
        String reason = dto == null || dto.getRejectReason() == null ? "" : dto.getRejectReason().trim();
        if (reason.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "下架原因必填");
        }
        SharedPlan up = new SharedPlan();
        up.setId(id);
        up.setStatus(3);
        up.setRejectReason(reason);
        up.setRejectDaysJson("[]");
        up.setAuditAdminId(adminId);
        up.setAuditTime(LocalDateTime.now());
        sharedPlanMapper.updateById(up);

        // 推送站内通知给计划分享人（失败不影响下架主流程）
        try {
            notificationService.notifyPlanOffline(plan.getUserId(), plan.getId(), plan.getName(), reason);
        } catch (Exception e) {
            log.warn("计划下架通知发送失败 planId={}: {}", id, e.getMessage());
        }
    }

    private List<Integer> sanitizeRejectDays(List<Integer> rejectDays, Integer length) {
        if (rejectDays == null || rejectDays.isEmpty()) return Collections.emptyList();
        int max = length == null ? 0 : length;
        Set<Integer> distinct = new LinkedHashSet<>();
        for (Integer day : rejectDays) {
            if (day == null) continue;
            if (day < 1 || day > max) {
                throw new BusinessException(ResultCode.BAD_REQUEST,
                        "驳回日号必须落在 1.." + max + " 之间");
            }
            distinct.add(day);
        }
        return List.copyOf(distinct);
    }

    private AuditPlanVO toVO(SharedPlan plan, List<PlanTagVO> tags, String userName, boolean withDetail) {
        AuditPlanVO vo = new AuditPlanVO();
        loadHelper.fillSummary(vo, plan, tags, userName);
        vo.setStatus(plan.getStatus());
        vo.setRejectReason(plan.getRejectReason());
        vo.setRejectDays(loadHelper.parseRejectDays(plan.getRejectDaysJson()));
        vo.setAuditTime(plan.getAuditTime());
        vo.setShareCode(plan.getShareCode());
        vo.setShareUrl(plan.getShareUrl());
        if (withDetail) {
            List<PlanDayVO> days;
            try {
                days = snapshotValidator.validate(plan.getPlanData()).getDays();
            } catch (Exception e) {
                log.warn("计划 {} 快照解析失败: {}", plan.getId(), e.getMessage());
                days = Collections.emptyList();
            }
            vo.setDays(days);
            vo.setPlanData(plan.getPlanData());
        }
        return vo;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.INTERNAL, "驳回日号序列化失败：" + e.getMessage());
        }
    }
}
