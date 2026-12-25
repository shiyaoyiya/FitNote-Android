package com.fitnote.modules.plan.service;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitnote.entity.SharedPlan;
import com.fitnote.entity.SharedPlanTag;
import com.fitnote.entity.SharedPlanTagRel;
import com.fitnote.entity.SysUser;
import com.fitnote.mapper.SharedPlanTagMapper;
import com.fitnote.mapper.SharedPlanTagRelMapper;
import com.fitnote.mapper.SysUserMapper;
import com.fitnote.modules.plan.vo.DayStripVO;
import com.fitnote.modules.plan.vo.PlanSummaryVO;
import com.fitnote.modules.plan.vo.PlanTagVO;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/** 计划模块共享查询辅助：批量加载标签、分享人用户名，解析冗余 JSON 列。 */
@Slf4j
@Component
@RequiredArgsConstructor
public class PlanLoadHelper {

    private final SharedPlanTagMapper planTagMapper;
    private final SharedPlanTagRelMapper planTagRelMapper;
    private final SysUserMapper userMapper;
    private final ObjectMapper objectMapper;

    public List<PlanTagVO> listAllTags() {
        return planTagMapper.selectList(
                new LambdaQueryWrapper<SharedPlanTag>().orderByAsc(SharedPlanTag::getSortOrder))
                .stream().map(this::toTagVO).collect(Collectors.toList());
    }

    public Map<Long, List<PlanTagVO>> loadTags(List<Long> planIds) {
        if (planIds == null || planIds.isEmpty()) return Collections.emptyMap();
        List<SharedPlanTagRel> rels = planTagRelMapper.selectList(
                new LambdaQueryWrapper<SharedPlanTagRel>().in(SharedPlanTagRel::getPlanId, planIds));
        if (rels.isEmpty()) return Collections.emptyMap();
        Set<Long> tagIds = rels.stream().map(SharedPlanTagRel::getTagId).collect(Collectors.toSet());
        Map<Long, PlanTagVO> tagVoMap = planTagMapper.selectBatchIds(tagIds).stream()
                .map(this::toTagVO)
                .collect(Collectors.toMap(PlanTagVO::getId, v -> v, (a, b) -> a));
        Map<Long, List<PlanTagVO>> result = new HashMap<>();
        for (SharedPlanTagRel rel : rels) {
            PlanTagVO tv = tagVoMap.get(rel.getTagId());
            if (tv != null) result.computeIfAbsent(rel.getPlanId(), k -> new ArrayList<>()).add(tv);
        }
        return result;
    }

    public Map<Long, String> loadUserNames(Set<Long> userIds) {
        if (userIds == null || userIds.isEmpty()) return Collections.emptyMap();
        return userMapper.selectBatchIds(userIds).stream()
                .collect(Collectors.toMap(SysUser::getId, SysUser::getUsername, (a, b) -> a));
    }

    public String resolveUserName(Long userId) {
        if (userId == null) return null;
        SysUser u = userMapper.selectById(userId);
        return u == null ? null : u.getUsername();
    }

    public void fillSummary(PlanSummaryVO vo, SharedPlan p, List<PlanTagVO> tags, String userName) {
        vo.setId(p.getId());
        vo.setName(p.getName());
        vo.setDescription(p.getDescription());
        vo.setCoverColor(p.getCoverColor());
        vo.setMode(p.getMode());
        vo.setLength(p.getLength());
        vo.setTrainingDayCount(p.getTrainingDayCount());
        vo.setTemplateCount(p.getTemplateCount());
        vo.setActionCount(p.getActionCount());
        vo.setTotalSets(p.getTotalSets());
        vo.setDayStrip(parseDayStrip(p.getDayStripJson()));
        vo.setViewCount(p.getViewCount());
        vo.setCollectCount(p.getCollectCount());
        vo.setDownloadCount(p.getDownloadCount());
        vo.setCreateTime(p.getCreateTime());
        vo.setTags(tags);
        vo.setUserName(userName);
    }

    public List<DayStripVO> parseDayStrip(String json) {
        if (json == null || json.isBlank()) return Collections.emptyList();
        try {
            return objectMapper.readValue(json, new TypeReference<List<DayStripVO>>() {});
        } catch (Exception e) {
            log.warn("解析 day_strip_json 失败: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    public List<Integer> parseRejectDays(String json) {
        if (json == null || json.isBlank()) return Collections.emptyList();
        try {
            return objectMapper.readValue(json, new TypeReference<List<Integer>>() {});
        } catch (Exception e) {
            log.warn("解析 reject_days_json 失败: {}", e.getMessage());
            return Collections.emptyList();
        }
    }

    private PlanTagVO toTagVO(SharedPlanTag t) {
        PlanTagVO v = new PlanTagVO();
        v.setId(t.getId());
        v.setName(t.getName());
        v.setColor(t.getColor());
        return v;
    }
}
