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
import com.fitnote.entity.SysUser;
import com.fitnote.mapper.SharedPlanCollectMapper;
import com.fitnote.mapper.SharedPlanMapper;
import com.fitnote.mapper.SharedPlanTagRelMapper;
import com.fitnote.mapper.SysUserMapper;
import com.fitnote.modules.plan.dto.PlanPageQuery;
import com.fitnote.modules.plan.dto.PrivateSharePlanDTO;
import com.fitnote.modules.plan.dto.SharePlanDTO;
import com.fitnote.modules.plan.dto.UpdateSharePlanDTO;
import com.fitnote.modules.plan.vo.MyPlanVO;
import com.fitnote.modules.plan.vo.PlanSummaryVO;
import com.fitnote.modules.plan.vo.PlanTagVO;
import com.fitnote.modules.sharing.ModerationDecision;
import com.fitnote.modules.sharing.ModerationInput;
import com.fitnote.modules.sharing.service.ModerationService;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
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

    /** visibility: 0 仅链接可见 / 1 广场可见 */
    public static final int VISIBILITY_PRIVATE = 0;
    public static final int VISIBILITY_PUBLIC = 1;

    private final SharedPlanMapper sharedPlanMapper;
    private final SharedPlanTagRelMapper tagRelMapper;
    private final SharedPlanCollectMapper collectMapper;
    private final PlanLoadHelper loadHelper;
    private final PlanCountService countService;
    private final PlanSnapshotValidator snapshotValidator;
    private final ObjectMapper objectMapper;
    private final ModerationService moderationService;
    private final SysUserMapper sysUserMapper;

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
        // 旧版提交入口：保持「申请上架广场」语义，等人工审核
        plan.setVisibility(VISIBILITY_PUBLIC);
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
    @Transactional
    public Map<String, Object> sharePrivate(PrivateSharePlanDTO dto, Long userId) {
        PlanSnapshotValidator.Result snapshot = snapshotValidator.validate(dto.getPlanData());
        String name = dto.getName().trim();
        String description = dto.getDescription() == null ? "" : dto.getDescription().trim();
        String coverColor = normalizeCoverColor(dto.getCoverColor());

        ModerationDecision decision = moderate(userId, name, description, dto.getPlanData(), false, null);
        if (decision.getAction() == ModerationDecision.Action.BLOCK) {
            throw new BusinessException(ResultCode.BAD_REQUEST, decision.getMessage());
        }

        SharedPlan plan = new SharedPlan();
        plan.setUserId(userId);
        plan.setName(name);
        plan.setDescription(description);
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
        plan.setVisibility(VISIBILITY_PRIVATE);
        plan.setViewCount(0);
        plan.setCollectCount(0);
        plan.setDownloadCount(0);
        String shareCode = nextShareCode();
        plan.setShareCode(shareCode);
        plan.setShareUrl(shareBaseUrl + "/share/plan/" + shareCode);
        sharedPlanMapper.insert(plan);
        replaceTags(plan.getId(), dto.getTagIds());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", plan.getId());
        out.put("shareCode", plan.getShareCode());
        out.put("shareUrl", plan.getShareUrl());
        out.put("visibility", plan.getVisibility());
        out.put("status", plan.getStatus());
        return out;
    }

    @Override
    @Transactional
    public Map<String, Object> publish(Long id, UpdateSharePlanDTO dto, Long userId) {
        SharedPlan plan = requireOwned(id, userId);
        if (plan.getStatus() != null && plan.getStatus() == 4) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "内容正在举报复核中，暂不能操作");
        }
        String name = dto.getName().trim();
        String description = dto.getDescription().trim();
        String coverColor = normalizeCoverColor(dto.getCoverColor());

        ModerationDecision decision = moderate(userId, name, description, plan.getPlanData(), true, id);
        if (decision.getAction() == ModerationDecision.Action.BLOCK) {
            throw new BusinessException(ResultCode.BAD_REQUEST, decision.getMessage());
        }
        int newStatus = decision.getAction() == ModerationDecision.Action.PASS ? 1 : 0;

        sharedPlanMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                .eq(SharedPlan::getId, id)
                .eq(SharedPlan::getUserId, userId)
                .set(SharedPlan::getName, name)
                .set(SharedPlan::getDescription, description)
                .set(SharedPlan::getCoverColor, coverColor)
                .set(SharedPlan::getVisibility, VISIBILITY_PUBLIC)
                .set(SharedPlan::getStatus, newStatus)
                .set(SharedPlan::getRejectReason, null)
                .set(SharedPlan::getRejectDaysJson, null)
                .set(SharedPlan::getAuditAdminId, null)
                .set(SharedPlan::getAuditTime, null));
        replaceTags(id, dto.getTagIds());

        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("visibility", VISIBILITY_PUBLIC);
        out.put("status", newStatus);
        out.put("moderation", decision.getAction().name());
        if (decision.getMessage() != null) out.put("message", decision.getMessage());
        return out;
    }

    @Override
    public void unpublish(Long id, Long userId) {
        SharedPlan plan = requireOwned(id, userId);
        if (plan.getStatus() != null && plan.getStatus() == 4) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "内容正在举报复核中，暂不能操作");
        }
        sharedPlanMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                .eq(SharedPlan::getId, id)
                .eq(SharedPlan::getUserId, userId)
                .set(SharedPlan::getVisibility, VISIBILITY_PRIVATE)
                .set(SharedPlan::getStatus, 0)
                .set(SharedPlan::getRejectReason, null)
                .set(SharedPlan::getRejectDaysJson, null)
                .set(SharedPlan::getAuditAdminId, null)
                .set(SharedPlan::getAuditTime, null));
    }

    @Override
    public void revoke(Long id, Long userId) {
        requireOwned(id, userId);
        sharedPlanMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                .eq(SharedPlan::getId, id)
                .eq(SharedPlan::getUserId, userId)
                .set(SharedPlan::getShareCode, null)
                .set(SharedPlan::getShareUrl, null));
    }

    @Override
    public Map<String, Object> regenerateLink(Long id, Long userId) {
        SharedPlan plan = requireOwned(id, userId);
        if (plan.getStatus() != null && plan.getStatus() == 4) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "内容正在举报复核中，暂不能操作");
        }
        String code = nextShareCode();
        String url = shareBaseUrl + "/share/plan/" + code;
        sharedPlanMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                .eq(SharedPlan::getId, id)
                .eq(SharedPlan::getUserId, userId)
                .set(SharedPlan::getShareCode, code)
                .set(SharedPlan::getShareUrl, url));
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("id", id);
        out.put("shareCode", code);
        out.put("shareUrl", url);
        return out;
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
            vo.setVisibility(plan.getVisibility() == null ? VISIBILITY_PUBLIC : plan.getVisibility());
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
        SharedPlan plan = requireOwned(id, userId);
        String name = dto.getName().trim();
        String description = dto.getDescription().trim();
        String coverColor = normalizeCoverColor(dto.getCoverColor());

        int vis = plan.getVisibility() == null ? VISIBILITY_PUBLIC : plan.getVisibility();
        int newStatus;
        if (vis == VISIBILITY_PUBLIC) {
            // 公开内容改展示信息：重新走机审。秒过保持上架；存疑回到待审。
            ModerationDecision decision = moderate(userId, name, description, plan.getPlanData(), true, id);
            if (decision.getAction() == ModerationDecision.Action.BLOCK) {
                throw new BusinessException(ResultCode.BAD_REQUEST, decision.getMessage());
            }
            newStatus = decision.getAction() == ModerationDecision.Action.PASS ? 1 : 0;
        } else {
            newStatus = 0;
        }

        sharedPlanMapper.update(null, new LambdaUpdateWrapper<SharedPlan>()
                .eq(SharedPlan::getId, id)
                .eq(SharedPlan::getUserId, userId)
                .set(SharedPlan::getName, name)
                .set(SharedPlan::getDescription, description)
                .set(SharedPlan::getCoverColor, coverColor)
                .set(SharedPlan::getStatus, newStatus)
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
                .set(SharedPlan::getAuditTime, LocalDateTime.now()));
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
                .set(SharedPlan::getVisibility, VISIBILITY_PUBLIC)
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
                "SELECT id FROM shared_plan WHERE status = 1 AND visibility = 1 AND deleted = 0");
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

    /**
     * 组装机审输入：文本字段 + 发布者近期公开提交事实。
     * excludeId 为本次操作的记录自身（更新 / 申请上架时不计入自己）。
     */
    private ModerationDecision moderate(Long userId, String name, String description, String planData,
                                        boolean forPublic, Long excludeId) {
        LocalDateTime now = LocalDateTime.now();
        List<ModerationInput.Field> fields = new ArrayList<>();
        fields.add(new ModerationInput.Field("名称", name));
        fields.add(new ModerationInput.Field("描述", description));
        if (StringUtils.hasText(planData)) {
            fields.add(new ModerationInput.Field("计划内容", planData));
        }

        int recentCount = 0;
        int totalPublic = 0;
        List<String> recentDescriptions = Collections.emptyList();
        LocalDateTime registerTime = null;
        if (forPublic) {
            LocalDateTime since = now.minusHours(24);
            List<SharedPlan> publicShares = sharedPlanMapper.selectList(
                    new LambdaQueryWrapper<SharedPlan>()
                            .select(SharedPlan::getId, SharedPlan::getDescription,
                                    SharedPlan::getUpdateTime, SharedPlan::getVisibility)
                            .eq(SharedPlan::getUserId, userId)
                            .eq(SharedPlan::getVisibility, VISIBILITY_PUBLIC));
            List<SharedPlan> recent = new ArrayList<>();
            if (publicShares != null) {
                for (SharedPlan s : publicShares) {
                    if (excludeId != null && excludeId.equals(s.getId())) continue;
                    totalPublic++;
                    if (s.getUpdateTime() != null && !s.getUpdateTime().isBefore(since)) {
                        recent.add(s);
                    }
                }
            }
            recentCount = recent.size();
            recentDescriptions = recent.stream()
                    .map(SharedPlan::getDescription)
                    .filter(StringUtils::hasText)
                    .collect(Collectors.toList());
            SysUser u = sysUserMapper.selectById(userId);
            registerTime = u == null ? null : u.getRegisterTime();
        }

        return moderationService.evaluate(ModerationInput.builder()
                .fields(fields)
                .description(description)
                .forPublic(forPublic)
                .recentPublicCount24h(recentCount)
                .totalPublicCount(totalPublic)
                .recentDescriptions(recentDescriptions)
                .userRegisterTime(registerTime)
                .now(now)
                .build());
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