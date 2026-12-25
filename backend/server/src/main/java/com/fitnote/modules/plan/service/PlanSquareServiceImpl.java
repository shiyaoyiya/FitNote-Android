package com.fitnote.modules.plan.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.fitnote.common.BusinessException;
import com.fitnote.common.PageVO;
import com.fitnote.common.ResultCode;
import com.fitnote.entity.SharedPlan;
import com.fitnote.entity.SharedPlanCollect;
import com.fitnote.mapper.SharedPlanCollectMapper;
import com.fitnote.mapper.SharedPlanMapper;
import com.fitnote.modules.plan.dto.PlanPageQuery;
import com.fitnote.modules.plan.vo.PlanDetailVO;
import com.fitnote.modules.plan.vo.PlanDownloadVO;
import com.fitnote.modules.plan.vo.PlanSummaryVO;
import com.fitnote.modules.plan.vo.PlanTagVO;
import com.fitnote.modules.plan.vo.PlanDayVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
@Service
@RequiredArgsConstructor
public class PlanSquareServiceImpl implements PlanSquareService {

    private final SharedPlanMapper sharedPlanMapper;
    private final SharedPlanCollectMapper collectMapper;
    private final PlanLoadHelper loadHelper;
    private final PlanCountService countService;
    private final PlanSnapshotValidator snapshotValidator;

    @Override
    public PageVO<PlanSummaryVO> page(PlanPageQuery query) {
        int page = query.getPage() == null || query.getPage() < 1 ? 1 : query.getPage();
        int size = query.getSize() == null || query.getSize() < 1 ? 10 : query.getSize();

        LambdaQueryWrapper<SharedPlan> wrapper = new LambdaQueryWrapper<>();
        // 列表不查 plan_data 大字段
        wrapper.select(SharedPlan.class, t -> !"plan_data".equals(t.getColumn()));
        wrapper.eq(SharedPlan::getStatus, 1);
        // 仅广场可见（visibility=1）的公开内容出现在广场列表中
        wrapper.eq(SharedPlan::getVisibility, 1);
        if (StringUtils.hasText(query.getKeyword())) {
            String keyword = query.getKeyword().trim();
            String pattern = "%" + escapeLike(keyword) + "%";
            wrapper.and(w -> w
                    .like(SharedPlan::getName, keyword)
                    .or().like(SharedPlan::getDescription, keyword)
                    .or().apply("JSON_SEARCH(plan_data, 'one', {0}, NULL, '$.days[*].templateName') IS NOT NULL", pattern)
                    .or().apply("JSON_SEARCH(plan_data, 'one', {0}, NULL, '$.days[*].actions[*].name') IS NOT NULL", pattern)
                    .or().apply(
                            "EXISTS (SELECT 1 FROM shared_plan_tag_rel ptr INNER JOIN shared_plan_tag pt ON pt.id = ptr.tag_id "
                                    + "WHERE ptr.plan_id = shared_plan.id AND pt.name LIKE {0})",
                            pattern
                    ));
        }
        if (query.getTagId() != null) {
            wrapper.inSql(SharedPlan::getId,
                    "SELECT plan_id FROM shared_plan_tag_rel WHERE tag_id = " + query.getTagId());
        }
        // 固定热门排序：下载量优先，再按收藏量、提交时间兜底（与模板广场热门口径对齐）
        wrapper.orderByDesc(SharedPlan::getDownloadCount)
                .orderByDesc(SharedPlan::getCollectCount)
                .orderByDesc(SharedPlan::getCreateTime);

        Page<SharedPlan> p = new Page<>(page, size);
        Page<SharedPlan> result = sharedPlanMapper.selectPage(p, wrapper);
        List<SharedPlan> records = result.getRecords();
        if (records.isEmpty()) {
            return new PageVO<>(result.getTotal(), Collections.emptyList());
        }

        List<Long> ids = records.stream().map(SharedPlan::getId).collect(Collectors.toList());
        Map<Long, List<PlanTagVO>> tagMap = loadHelper.loadTags(ids);
        Map<Long, String> userNames = loadHelper.loadUserNames(records.stream()
                .map(SharedPlan::getUserId)
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toSet()));

        List<PlanSummaryVO> vos = records.stream().map(plan -> {
            PlanSummaryVO vo = new PlanSummaryVO();
            loadHelper.fillSummary(vo, plan,
                    tagMap.getOrDefault(plan.getId(), Collections.emptyList()),
                    plan.getUserId() == null ? null : userNames.get(plan.getUserId()));
            return vo;
        }).collect(Collectors.toList());
        return new PageVO<>(result.getTotal(), vos);
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\")
                .replace("%", "\\%")
                .replace("_", "\\_");
    }

    @Override
    public PlanDetailVO detail(Long id, Long currentUserId, boolean isAdmin) {
        SharedPlan plan = sharedPlanMapper.selectById(id);
        if (plan == null || plan.getStatus() == null || plan.getStatus() != 1
                || (plan.getVisibility() != null && plan.getVisibility() != 1)) {
            throw new BusinessException(ResultCode.NOT_FOUND, "计划不存在或已下架");
        }
        countService.incrView(id);
        // 重新读取以返回最新浏览/收藏/下载计数
        SharedPlan latest = sharedPlanMapper.selectById(id);
        if (latest == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "计划不存在或已下架");
        }

        List<PlanDayVO> days = parseDays(latest);
        Map<Long, List<PlanTagVO>> tagMap = loadHelper.loadTags(Collections.singletonList(id));
        PlanDetailVO vo = new PlanDetailVO();
        loadHelper.fillSummary(vo, latest,
                tagMap.getOrDefault(id, Collections.emptyList()),
                loadHelper.resolveUserName(latest.getUserId()));
        vo.setDays(days);
        if (currentUserId != null) {
            Long cnt = collectMapper.selectCount(new LambdaQueryWrapper<SharedPlanCollect>()
                    .eq(SharedPlanCollect::getUserId, currentUserId)
                    .eq(SharedPlanCollect::getPlanId, id));
            vo.setCollected(cnt != null && cnt > 0);
        } else {
            vo.setCollected(false);
        }
        return vo;
    }

    @Override
    public PlanDetailVO detailByCode(String shareCode) {
        if (!StringUtils.hasText(shareCode)) {
            throw new BusinessException(ResultCode.NOT_FOUND, "分享已失效");
        }
        SharedPlan plan = sharedPlanMapper.selectOne(new LambdaQueryWrapper<SharedPlan>()
                .eq(SharedPlan::getShareCode, shareCode.trim()));
        if (plan == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "分享已失效");
        }
        int visibility = plan.getVisibility() == null ? 1 : plan.getVisibility();
        int status = plan.getStatus() == null ? -1 : plan.getStatus();
        boolean accessible = (status == 0 && (visibility == 0 || visibility == 1)) || (visibility == 1 && status == 1);
        if (!accessible) {
            if (status == 4) {
                throw new BusinessException(ResultCode.NOT_FOUND, "该分享因被举报正在复核，暂不可查看");
            }
            throw new BusinessException(ResultCode.NOT_FOUND, "分享已失效");
        }
        PlanDetailVO vo = new PlanDetailVO();
        loadHelper.fillSummary(vo, plan,
                loadHelper.loadTags(Collections.singletonList(plan.getId()))
                        .getOrDefault(plan.getId(), Collections.emptyList()),
                loadHelper.resolveUserName(plan.getUserId()));
        vo.setDays(parseDays(plan));
        vo.setCollected(false);
        vo.setPlanData(plan.getPlanData());
        return vo;
    }

    @Override
    public PlanDownloadVO download(Long id, Long userId) {
        SharedPlan plan = sharedPlanMapper.selectById(id);
        if (plan == null || plan.getStatus() == null || plan.getStatus() != 1
                || (plan.getVisibility() != null && plan.getVisibility() != 1)) {
            throw new BusinessException(ResultCode.NOT_FOUND, "计划不存在或已下架");
        }
        // 下载前再次校验快照（与提交同一套规则）
        snapshotValidator.validate(plan.getPlanData());
        countService.incrDownload(id);

        // 重新读取以返回最新计数
        SharedPlan latest = sharedPlanMapper.selectById(id);
        if (latest == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "计划不存在或已下架");
        }
        PlanDownloadVO vo = new PlanDownloadVO();
        loadHelper.fillSummary(vo, latest,
                loadHelper.loadTags(Collections.singletonList(id)).getOrDefault(id, Collections.emptyList()),
                loadHelper.resolveUserName(latest.getUserId()));
        vo.setPlanData(latest.getPlanData());
        return vo;
    }

    @Override
    public PlanDownloadVO downloadByCode(String shareCode, Long userId) {
        if (!StringUtils.hasText(shareCode)) {
            throw new BusinessException(ResultCode.NOT_FOUND, "分享已失效");
        }
        SharedPlan plan = sharedPlanMapper.selectOne(new LambdaQueryWrapper<SharedPlan>()
                .eq(SharedPlan::getShareCode, shareCode.trim()));
        if (plan == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "分享已失效");
        }
        int visibility = plan.getVisibility() == null ? 1 : plan.getVisibility();
        int status = plan.getStatus() == null ? -1 : plan.getStatus();
        boolean accessible = (status == 0 && (visibility == 0 || visibility == 1)) || (visibility == 1 && status == 1);
        if (!accessible) {
            if (status == 4) {
                throw new BusinessException(ResultCode.NOT_FOUND, "该分享因被举报正在复核，暂不可查看");
            }
            throw new BusinessException(ResultCode.NOT_FOUND, "分享已失效");
        }
        snapshotValidator.validate(plan.getPlanData());
        countService.incrDownload(plan.getId());
        SharedPlan latest = sharedPlanMapper.selectById(plan.getId());
        if (latest == null) {
            throw new BusinessException(ResultCode.NOT_FOUND, "计划不存在或已下架");
        }
        PlanDownloadVO vo = new PlanDownloadVO();
        loadHelper.fillSummary(vo, latest,
                loadHelper.loadTags(Collections.singletonList(latest.getId())).getOrDefault(latest.getId(), Collections.emptyList()),
                loadHelper.resolveUserName(latest.getUserId()));
        vo.setPlanData(latest.getPlanData());
        return vo;
    }

    @Override
    public List<PlanTagVO> tagList() {
        return loadHelper.listAllTags();
    }

    private List<PlanDayVO> parseDays(SharedPlan plan) {
        try {
            return snapshotValidator.validate(plan.getPlanData()).getDays();
        } catch (Exception e) {
            log.warn("计划 {} 快照解析失败，详情 days 置空: {}", plan.getId(), e.getMessage());
            return Collections.emptyList();
        }
    }
}
