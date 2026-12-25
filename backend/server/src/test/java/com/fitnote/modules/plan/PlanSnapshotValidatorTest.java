package com.fitnote.modules.plan;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fitnote.common.BusinessException;
import com.fitnote.modules.plan.service.PlanSnapshotValidator;
import com.fitnote.modules.plan.vo.DayStripVO;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PlanSnapshotValidatorTest {

    private final PlanSnapshotValidator validator = new PlanSnapshotValidator(new ObjectMapper());

    private static String validPlan() {
        return """
                {"version":1,"mode":"cycle","length":3,"days":[
                  {"day":1,"kind":"training","templateName":"推日","color":"#7C5CFF","actions":[{"name":"杠铃卧推","targetSets":4},{"name":"上斜哑铃卧推","targetSets":3}]},
                  {"day":2,"kind":"rest"},
                  {"day":3,"kind":"training","templateName":"拉日","color":"#002fa7","actions":[{"name":"引体向上","targetSets":3}]}
                ]}
                """;
    }

    @Test
    void validSnapshotDerivesSummaryAndStrip() throws Exception {
        PlanSnapshotValidator.Result result = validator.validate(validPlan());
        assertEquals("cycle", result.getMode());
        assertEquals(3, result.getLength());
        assertEquals(2, result.getTrainingDayCount());
        assertEquals(2, result.getTemplateCount());
        assertEquals(3, result.getActionCount());
        assertEquals(10, result.getTotalSets());
        assertEquals(3, result.getDayStrip().size());
        DayStripVO second = result.getDayStrip().get(1);
        assertEquals(2, second.getDay());
        assertEquals("rest", second.getKind());
        assertEquals(null, second.getTemplateName());
        assertEquals(null, second.getColor());
        assertEquals(3, result.getDays().size());
        // 归一化后的快照仍是合法 JSON
        new ObjectMapper().readTree(result.getPlanData());
    }

    @Test
    void rejectsNonJson() {
        BusinessException e = assertThrows(BusinessException.class, () -> validator.validate("{not-json"));
        assertEquals(400, e.getCode().code);
    }

    @Test
    void rejectsVersionMismatch() {
        String raw = validPlan().replace("\"version\":1", "\"version\":2");
        assertBad(raw, "version");
    }

    @Test
    void rejectsInvalidMode() {
        String raw = validPlan().replace("\"mode\":\"cycle\"", "\"mode\":\"yoga\"");
        assertBad(raw, "mode");
    }

    @Test
    void rejectsCycleLongerThan14Days() {
        StringBuilder days = new StringBuilder();
        for (int i = 1; i <= 15; i++) {
            days.append("{\"day\":").append(i).append(",\"kind\":\"rest\"}");
            if (i < 15) days.append(",");
        }
        String raw = "{\"version\":1,\"mode\":\"cycle\",\"length\":15,\"days\":[" + days + "]}";
        assertBad(raw, "14");
    }

    @Test
    void rejectsWeeklyLengthNotSeven() {
        String raw = "{\"version\":1,\"mode\":\"weekly\",\"length\":6,\"days\":[ " +
                "{\"day\":1,\"kind\":\"rest\"},{\"day\":2,\"kind\":\"rest\"},{\"day\":3,\"kind\":\"rest\"}," +
                "{\"day\":4,\"kind\":\"rest\"},{\"day\":5,\"kind\":\"rest\"},{\"day\":6,\"kind\":\"rest\"}]}";
        assertBad(raw, "weekly");
    }

    @Test
    void rejectsDaysSizeMismatch() {
        String raw = validPlan().replace("\"length\":3", "\"length\":2");
        assertBad(raw, "length");
    }

    @Test
    void rejectsNonContinuousDayNumber() {
        String raw = "{\"version\":1,\"mode\":\"cycle\",\"length\":2," +
                "\"days\":[{\"day\":1,\"kind\":\"rest\"},{\"day\":3,\"kind\":\"rest\"}]}";
        assertBad(raw, "2");
    }

    @Test
    void rejectsTrainingDayWithoutTemplateName() {
        String raw = "{\"version\":1,\"mode\":\"cycle\",\"length\":1," +
                "\"days\":[{\"day\":1,\"kind\":\"training\",\"color\":\"#7C5CFF\",\"actions\":[{\"name\":\"卧推\",\"targetSets\":3}]}]}";
        assertBad(raw, "模板名称");
    }

    @Test
    void rejectsInvalidColor() {
        String raw = "{\"version\":1,\"mode\":\"cycle\",\"length\":1," +
                "\"days\":[{\"day\":1,\"kind\":\"training\",\"templateName\":\"推日\",\"color\":\"red\",\"actions\":[{\"name\":\"卧推\",\"targetSets\":3}]}]}";
        assertBad(raw, "#RRGGBB");
    }

    @Test
    void rejectsTrainingDayWithoutActions() {
        String raw = "{\"version\":1,\"mode\":\"cycle\",\"length\":1," +
                "\"days\":[{\"day\":1,\"kind\":\"training\",\"templateName\":\"推日\",\"color\":\"#7C5CFF\",\"actions\":[]}]}";
        assertBad(raw, "动作");
    }

    @Test
    void rejectsEmptyActionName() {
        String raw = "{\"version\":1,\"mode\":\"cycle\",\"length\":1," +
                "\"days\":[{\"day\":1,\"kind\":\"training\",\"templateName\":\"推日\",\"color\":\"#7C5CFF\",\"actions\":[{\"name\":\"  \",\"targetSets\":3}]}]}";
        assertBad(raw, "动作名称");
    }

    @Test
    void rejectsTargetSetsOutOfRange() {
        String low = "{\"version\":1,\"mode\":\"cycle\",\"length\":1," +
                "\"days\":[{\"day\":1,\"kind\":\"training\",\"templateName\":\"推日\",\"color\":\"#7C5CFF\",\"actions\":[{\"name\":\"卧推\",\"targetSets\":0}]}]}";
        assertBad(low, "1.");
        String high = "{\"version\":1,\"mode\":\"cycle\",\"length\":1," +
                "\"days\":[{\"day\":1,\"kind\":\"training\",\"templateName\":\"推日\",\"color\":\"#7C5CFF\",\"actions\":[{\"name\":\"卧推\",\"targetSets\":21}]}]}";
        assertBad(high, "1.");
    }

    @Test
    void rejectsAllRestPlan() {
        String raw = "{\"version\":1,\"mode\":\"cycle\",\"length\":2," +
                "\"days\":[{\"day\":1,\"kind\":\"rest\"},{\"day\":2,\"kind\":\"rest\"}]}";
        assertBad(raw, "训练日");
    }

    private void assertBad(String raw, String expectedFragment) {
        BusinessException e = assertThrows(BusinessException.class, () -> validator.validate(raw));
        assertEquals(400, e.getCode().code);
        assertTrue(e.getMessage().contains(expectedFragment),
                "消息应包含 [" + expectedFragment + "]，实际：" + e.getMessage());
    }
}
