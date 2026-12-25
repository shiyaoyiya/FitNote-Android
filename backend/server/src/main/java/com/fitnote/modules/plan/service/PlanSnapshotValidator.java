package com.fitnote.modules.plan.service;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitnote.common.BusinessException;
import com.fitnote.common.ResultCode;
import com.fitnote.modules.plan.vo.DayStripVO;
import com.fitnote.modules.plan.vo.PlanActionVO;
import com.fitnote.modules.plan.vo.PlanDayVO;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * 计划快照（planData, version=1）服务端校验与摘要派生。
 * 提交、下载、审核详情统一走本校验器；错误 code=400，message 中文化并尽量指明第几天。
 */
@Component
@RequiredArgsConstructor
public class PlanSnapshotValidator {

    private static final Pattern COLOR = Pattern.compile("^#[0-9A-Fa-f]{6}$");
    private static final Set<String> MODES = Set.of("cycle", "weekly");
    private static final int MAX_CYCLE_LENGTH = 14;
    private static final int MAX_TARGET_SETS = 20;

    private final ObjectMapper objectMapper;

    /** 校验并派生摘要；非法快照抛 {@link BusinessException}（400）。 */
    public Result validate(String rawJson) {
        if (!StringUtils.hasText(rawJson)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "计划快照数据不能为空");
        }
        Snapshot snapshot;
        try {
            snapshot = objectMapper.readValue(rawJson, Snapshot.class);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "计划快照不是合法的 JSON：" + e.getMessage());
        }
        if (snapshot == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "计划快照不能为空");
        }

        // 1. version / mode / length
        if (snapshot.getVersion() == null || snapshot.getVersion() != 1) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "快照 version 必须为 1");
        }
        if (!StringUtils.hasText(snapshot.getMode()) || !MODES.contains(snapshot.getMode().trim())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "mode 必须为 cycle 或 weekly");
        }
        String mode = snapshot.getMode().trim();
        if (snapshot.getLength() == null || snapshot.getLength() < 1) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "length 必须为正整数");
        }
        int length = snapshot.getLength();
        if ("weekly".equals(mode) && length != 7) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "weekly 计划 length 恒为 7");
        }
        if ("cycle".equals(mode) && length > MAX_CYCLE_LENGTH) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "cycle 计划长度不能超过 " + MAX_CYCLE_LENGTH + " 天");
        }
        if (snapshot.getDays() == null) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "days 必须为数组");
        }
        if (snapshot.getDays().size() != length) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "days 数量与 length 不符（应为 " + length + " 天）");
        }

        // 2. 逐天校验
        List<Day> cleanedDays = new ArrayList<>(length);
        List<PlanDayVO> dayVOs = new ArrayList<>(length);
        List<DayStripVO> strip = new ArrayList<>(length);
        int trainingDayCount = 0;
        int actionCount = 0;
        int totalSets = 0;
        Set<String> templateNames = new LinkedHashSet<>();

        for (int i = 0; i < length; i++) {
            Day day = snapshot.getDays().get(i);
            int dayNo = i + 1;
            if (day == null) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "第 " + dayNo + " 天数据为空");
            }
            if (day.getDay() == null || day.getDay() != dayNo) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "第 " + dayNo + " 天：day 序号不连续（应为 " + dayNo + "）");
            }
            if (!"training".equals(day.getKind()) && !"rest".equals(day.getKind())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "第 " + dayNo + " 天：kind 必须为 training 或 rest");
            }

            PlanDayVO dayVO = new PlanDayVO();
            DayStripVO stripItem = new DayStripVO();
            stripItem.setDay(dayNo);
            stripItem.setKind(day.getKind());

            if ("rest".equals(day.getKind())) {
                dayVO.setDay(dayNo);
                dayVO.setKind("rest");
                dayVO.setTemplateName(null);
                dayVO.setColor(null);
                dayVO.setActions(new ArrayList<>());
                cleanedDays.add(restDay(dayNo));
            } else {
                String templateName = day.getTemplateName() == null ? "" : day.getTemplateName().trim();
                if (!StringUtils.hasText(templateName)) {
                    throw new BusinessException(ResultCode.BAD_REQUEST, "第 " + dayNo + " 天：模板名称不能为空");
                }
                String color = day.getColor() == null ? "" : day.getColor().trim();
                if (!COLOR.matcher(color).matches()) {
                    throw new BusinessException(ResultCode.BAD_REQUEST, "第 " + dayNo + " 天：封面色必须为 #RRGGBB 格式");
                }
                if (day.getActions() == null || day.getActions().isEmpty()) {
                    throw new BusinessException(ResultCode.BAD_REQUEST, "第 " + dayNo + " 天：至少需要 1 个动作");
                }
                List<PlanActionVO> actionVOs = new ArrayList<>();
                List<Action> cleanedActions = new ArrayList<>();
                for (int a = 0; a < day.getActions().size(); a++) {
                    Action action = day.getActions().get(a);
                    if (action == null) {
                        throw new BusinessException(ResultCode.BAD_REQUEST, "第 " + dayNo + " 天：第 " + (a + 1) + " 个动作为空");
                    }
                    String actionName = action.getName() == null ? "" : action.getName().trim();
                    if (!StringUtils.hasText(actionName)) {
                        throw new BusinessException(ResultCode.BAD_REQUEST, "第 " + dayNo + " 天：第 " + (a + 1) + " 个动作名称不能为空");
                    }
                    if (action.getTargetSets() == null || action.getTargetSets() < 1 || action.getTargetSets() > MAX_TARGET_SETS) {
                        throw new BusinessException(ResultCode.BAD_REQUEST,
                                "第 " + dayNo + " 天：动作「" + actionName + "」目标组数必须在 1.." + MAX_TARGET_SETS);
                    }
                    actionVOs.add(new PlanActionVO(actionName, action.getTargetSets()));
                    cleanedActions.add(action(actionName, action.getTargetSets()));
                    actionCount++;
                    totalSets += action.getTargetSets();
                }
                trainingDayCount++;
                templateNames.add(templateName);

                Day cleaned = new Day();
                cleaned.setDay(dayNo);
                cleaned.setKind("training");
                cleaned.setTemplateName(templateName);
                cleaned.setColor(color);
                cleaned.setActions(cleanedActions);
                cleanedDays.add(cleaned);

                dayVO.setDay(dayNo);
                dayVO.setKind("training");
                dayVO.setTemplateName(templateName);
                dayVO.setColor(color);
                dayVO.setActions(actionVOs);

                stripItem.setTemplateName(templateName);
                stripItem.setColor(color);
            }

            dayVOs.add(dayVO);
            strip.add(stripItem);
        }

        if (trainingDayCount == 0) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "计划至少需要 1 个训练日（全休息不可分享）");
        }

        // 3. 归一化后的快照 JSON 字符串
        Snapshot normalized = new Snapshot();
        normalized.setVersion(1);
        normalized.setMode(mode);
        normalized.setLength(length);
        normalized.setDays(cleanedDays);
        String planData;
        try {
            planData = objectMapper.writeValueAsString(normalized);
        } catch (Exception e) {
            throw new BusinessException(ResultCode.INTERNAL, "快照序列化失败：" + e.getMessage());
        }

        Result result = new Result();
        result.setPlanData(planData);
        result.setMode(mode);
        result.setLength(length);
        result.setTrainingDayCount(trainingDayCount);
        result.setTemplateCount(templateNames.size());
        result.setActionCount(actionCount);
        result.setTotalSets(totalSets);
        result.setDayStrip(strip);
        result.setDays(dayVOs);
        return result;
    }

    private Day restDay(int dayNo) {
        Day d = new Day();
        d.setDay(dayNo);
        d.setKind("rest");
        return d;
    }

    private Action action(String name, int targetSets) {
        Action a = new Action();
        a.setName(name);
        a.setTargetSets(targetSets);
        return a;
    }

    /** 校验 + 派生后的产物。 */
    @Data
    public static class Result {
        private String planData;
        private String mode;
        private Integer length;
        private Integer trainingDayCount;
        private Integer templateCount;
        private Integer actionCount;
        private Integer totalSets;
        private List<DayStripVO> dayStrip;
        private List<PlanDayVO> days;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Snapshot {
        private Integer version;
        private String mode;
        private Integer length;
        private List<Day> days;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Day {
        private Integer day;
        private String kind;
        private String templateName;
        private String color;
        private List<Action> actions;
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    public static class Action {
        private String name;
        private Integer targetSets;
    }
}
