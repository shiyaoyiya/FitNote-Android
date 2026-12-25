package com.fitnote.modules.plan.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitnote.common.BusinessException;
import com.fitnote.common.PageVO;
import com.fitnote.common.ResultCode;
import com.fitnote.entity.SharedPlan;
import com.fitnote.entity.SharedPlanCollect;
import com.fitnote.entity.SharedPlanTagRel;
import com.fitnote.mapper.SharedPlanCollectMapper;
import com.fitnote.mapper.SharedPlanMapper;
import com.fitnote.mapper.SharedPlanTagRelMapper;
import com.fitnote.modules.plan.dto.PlanPageQuery;
import com.fitnote.modules.plan.dto.SharePlanDTO;
import com.fitnote.modules.plan.dto.UpdateSharePlanDTO;
import com.fitnote.modules.plan.vo.MyPlanVO;
import com.fitnote.modules.plan.vo.PlanSummaryVO;
import com.fitnote.modules.plan.vo.PlanTagVO;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class PlanUserServiceImpl implements PlanUserService {

    private static final java.util.regex.Pattern COLOR = java.util.regex.Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final String CODE_ALPHABET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789";
    private static final SecureRandom RANDOM = new SecureRandom();

    private final SharedPlanMapper sharedPlanMapper;
    private final SharedPlanTagRelMapper tagRelMapper;
    private final SharedPlanCollectMapper collectMapper;
    private final PlanLoadHelper loadHelper;
    private final PlanCountService countService;
    private final PlanSnapshotValidator snapshotValidator;
    private final ObjectMapper objectMapper;

    @Value("${fitnote.share.base-url:http://47.106.64.79:5303}")
    private String shareBaseUrl;

    @Override
    @Transactional
    public Map<String, Object> share(SharePlanDTO dto, Long userId) {
        PlanSnapshotValidator.Result snapshot = snapshotValidator.validate(dto.getPlanData());
        String coverColor = normalizeCoverColor(dto.getCoverColor());

        SharedPlan plan = new SharedPlan();
        plan.setUserId(userId);
        plan.setName(dto.getName().trim());
        plan.setDescription(dto.getDescription().trim());
        plan.setCoverColor(coverColor);
        plan.setMode(snapshot.getMode());
        plan.setLength(snapshot.getLength());
        plan.setTrainingDayCount(snapshot.getTrainingDayCount());
        plan.setTemplateCount(snapshot.getTemplateCount());
        plan.setActionCount(snapshot.getActionCount());
        plan.setTotalSets(snapshot.getTotalSets());
        plan.setDayStripJson(toJson(snapshot.getDayStrip()));
        plan.setPlanData(snapshot.getPlanData());
        plan.setStatus(0);
        plan.setViewCount(0);
        plan.setCollectCount(0);
        plan.setDownloadCount(0);
        String shareCode = nextShareCode();
        plan.setShareCode(shareCode);
        plan.setShareUrl(shareBaseUrl + "/share/plan/" + shareCode);
        sharedPlanMapper.insert(plan);

        replaceTags(plan.getId(), dto.getTagIds());

        return Map.of(
                "id", plan.getId(),
                "shareCode", plan.getShareCode(),
                "shareUrl", plan.getShareUrl()
        );
    }

    @Override
    public PageVO<MyPlanVO> mine(Long userId, PlanPageQuery query) {
        int page = query.getPage() == null || query.getPage() < 1 ? 1 : query.getPage();
        int size = query.getSize() == null || query.getSize() < 1 ? 10 : query.getSize();

        LambdaQueryWrapper<SharedPlan> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(SharedPlan.class, t -> !"plan_data".equals(t.getColumn()));
        wrapper.eq(SharedPlan::getUserId, userId);
        if (StringUtils.hasText(query.getKeyword())) {
            wrapper.like(SharedPlan::getName, query.getKeyword().trim());
        }
        wrapper.orderByDesc(SharedPlan::getCreateTime);

        Page<SharedPlan> result = sharedPlanMapper.selectPage(new Page<>(page, size), wrapper);
        List<SharedPlan> records = result.getRecords();
        if (records.isEmpty()) {
            return new PageVO<>(result.getTotal(), Collections.emptyList());
        }

        List<Long> ids = records.stream().map(SharedPlan::getId).collect(Collectors.toList());
        Map<Long, List<PlanTagVO>> tagMap = loadHelper.loadTags(ids);
        String userName = loadHelper.resolveUserName(userId);

        List<MyPlanVO> vos = records.stream().map(plan -> {
            MyPlanVO vo = new MyPlanVO();
            loadHelper.fillSummary(vo, plan,
                    tagMap.getOrDefault(plan.getId(), Collections.emptyList()), userName);
            vo.setStatus(plan.getStatus());
            vo.setRejectReason(plan.getRejectReason());
            vo.setRejectDays(loadHelper.parseRejectDays(plan.getRejectDaysJson()));
            vo.setAuditTime(plan.getAuditTime());
            vo.setShareCode(plan.getShareCode());
            vo.setShareUrl(plan.getShareUrl());
            return vo;
        }).collect(Collectors.toList());
        return new PageVO<>(result.getTotal(), vos);
    }

    @Override
    @Transactional
    public void update(Long id, UpdateSharePlanDTO dto, Long userId) {
        requireOwned(id, userId);
        String coverColor = normalizeCoverColor(dto.getCoverColor());
        sharedPlanMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                .eq(SharedPlan::getId, id)
                .eq(SharedPlan::getUserId, userId)
                .set(SharedPlan::getName, dto.getName().trim())
                .set(SharedPlan::getDescription, dto.getDescription().trim())
                .set(SharedPlan::getCoverColor, coverColor)
                .set(SharedPlan::getStatus, 0)
                .set(SharedPlan::getRejectReason, null)
                .set(SharedPlan::getRejectDaysJson, null)
                .set(SharedPlan::getAuditAdminId, null)
                .set(SharedPlan::getAuditTime, null));
        replaceTags(id, dto.getTagIds());
    }

    @Override
    public void takeOffline(Long id, Long userId) {
        SharedPlan plan = requireOwned(id, userId);
        if (plan.getStatus() == null || (plan.getStatus() != 0 && plan.getStatus() != 1)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "仅待审核或已上架的计划可下架");
        }
        sharedPlanMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                .eq(SharedPlan::getId, id)
                .eq(SharedPlan::getUserId, userId)
                .set(SharedPlan::getStatus, 3)
                .set(SharedPlan::getRejectReason, null)
                .set(SharedPlan::getRejectDaysJson, null)
                .set(SharedPlan::getAuditAdminId, null)
                .set(SharedPlan::getAuditTime, java.time.LocalDateTime.now()));
    }

    @Override
    public void resubmit(Long id, Long userId) {
        SharedPlan plan = requireOwned(id, userId);
        if (plan.getStatus() == null || (plan.getStatus() != 2 && plan.getStatus() != 3)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "仅已驳回或已下架的计划可重新提交");
        }
        sharedPlanMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                .eq(SharedPlan::getId, id)
                .set(SharedPlan::getStatus, 0)
                .set(SharedPlan::getRejectReason, null)
                .set(SharedPlan::getRejectDaysJson, null)
                .set(SharedPlan::getAuditAdminId, null)
                .set(SharedPlan::getAuditTime, null));
    }

    @Override
    public void collect(Long id, Long userId) {
        SharedPlan plan = sharedPlanMapper.selectById(id);
        if (plan == null || plan.getStatus() == null || plan.getStatus() != 1) {
            throw new BusinessException(ResultCode.NOT_FOUND, "计划不存在或未上架");
        }
        Long cnt = collectMapper.selectCount(new LambdaQueryWrapper<SharedPlanCollect>()
                .eq(SharedPlanCollect::getUserId, userId)
                .eq(SharedPlanCollect::getPlanId, id));
        if (cnt != null && cnt > 0) {
            // 幂等：重复收藏不重复计数
            return;
        }
        SharedPlanCollect c = new SharedPlanCollect();
        c.setUserId(userId);
        c.setPlanId(id);
        collectMapper.insert(c);
        countService.incrCollect(id);
    }

    @Override
    public void uncollect(Long id, Long userId) {
        int deleted = collectMapper.delete(new LambdaQueryWrapper<SharedPlanCollect>()
                .eq(SharedPlanCollect::getUserId, userId)
                .eq(SharedPlanCollect::getPlanId, id));
        if (deleted > 0) {
            countService.decrCollect(id);
        }
    }

    @Override
    public PageVO<PlanSummaryVO> collections(Long userId, PlanPageQuery query) {
        int page = query.getPage() == null || query.getPage() < 1 ? 1 : query.getPage();
        int size = query.getSize() == null || query.getSize() < 1 ? 10 : Math.min(query.getSize(), 100);
        LambdaQueryWrapper<SharedPlanCollect> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(SharedPlanCollect::getUserId, userId);
        // 已下架/已删除的计划不再出现在收藏列表（与模板收藏口径一致）
        wrapper.inSql(SharedPlanCollect::getPlanId,
                "SELECT id FROM shared_plan WHERE status = 1 AND deleted = 0");
        wrapper.orderByDesc(SharedPlanCollect::getCreateTime)
                .orderByDesc(SharedPlanCollect::getId);
        Page<SharedPlanCollect> result = collectMapper.selectPage(new Page<>(page, size), wrapper);
        if (result.getRecords().isEmpty()) {
            return new PageVO<>(result.getTotal(), Collections.emptyList());
        }
        List<Long> ids = result.getRecords().stream()
                .map(SharedPlanCollect::getPlanId)
                .collect(Collectors.toList());
        Map<Long, SharedPlan> plans = sharedPlanMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(SharedPlan::getId, p -> p));
        Map<Long, List<PlanTagVO>> tagMap = loadHelper.loadTags(ids);
        Map<Long, String> names = loadHelper.loadUserNames(plans.values().stream()
                .map(SharedPlan::getUserId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet()));
        List<PlanSummaryVO> vos = ids.stream().map(plans::get)
                .filter(java.util.Objects::nonNull)
                .map(plan -> {
                    PlanSummaryVO vo = new PlanSummaryVO();
                    loadHelper.fillSummary(vo, plan,
                            tagMap.getOrDefault(plan.getId(), Collections.emptyList()),
                            plan.getUserId() == null ? null : names.get(plan.getUserId()));
                    return vo;
                }).collect(Collectors.toList());
        return new PageVO<>(result.getTotal(), vos);
    }

    private SharedPlan requireOwned(Long id, Long userId) {
        SharedPlan plan = sharedPlanMapper.selectById(id);
        if (plan == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "计划不存在");
        }
        if (userId == null || !userId.equals(plan.getUserId())) {
            throw new BusinessException(ResultCode.FORBIDDEN, "无权操作他人计划");
        }
        return plan;
    }

    private void replaceTags(Long planId, List<Long> tagIds) {
        tagRelMapper.delete(new LambdaQueryWrapper<SharedPlanTagRel>()
                .eq(SharedPlanTagRel::getPlanId, planId));
        if (tagIds == null) return;
        for (Long tagId : new LinkedHashSet<>(tagIds)) {
            if (tagId == null || tagId <= 0) continue;
            SharedPlanTagRel rel = new SharedPlanTagRel();
            rel.setPlanId(planId);
            rel.setTagId(tagId);
            tagRelMapper.insert(rel);
        }
    }

    private String normalizeCoverColor(String raw) {
        String color = raw == null ? "" : raw.trim();
        if (!StringUtils.hasText(color)) {
            return "#378BFF";
        }
        if (!COLOR.matcher(color).matches()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "封面色必须为 #RRGGBB 格式");
        }
        return color;
    }

    private String toJson(Object value) {
        try {
            return objectMapper.writeValueAsString(value);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.INTERNAL, "快照摘要序列化失败：" + e.getMessage());
        }
    }

    private String nextShareCode() {
        for (int attempt = 0; attempt < 5; attempt++) {
            StringBuilder sb = new StringBuilder(8);
            for (int i = 0; i < 8; i++) {
                sb.append(CODE_ALPHABET.charAt(RANDOM.nextInt(CODE_ALPHABET.length())));
            }
            String code = sb.toString();
            Long cnt = sharedPlanMapper.selectCount(new LambdaQueryWrapper<SharedPlan>()
                    .eq(SharedPlan::getShareCode, code));
            if (cnt == null || cnt == 0) {
                return code;
            }
        }
        throw new BusinessException(ResultCode.INTERNAL, "分享码生成失败，请重试");
    }
}
