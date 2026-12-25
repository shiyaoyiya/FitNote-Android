package com.fitnote.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.util.Arrays;
import java.util.List;

/**
 * 启动时确保「计划广场标签」字典表存在默认业务标签（与 template_tag 词表独立）。
 * UPSERT：ON DUPLICATE KEY UPDATE，不删除 shared_plan_tag_rel 关联。
 */
@Component
@RequiredArgsConstructor
@Slf4j
@Order(Ordered.HIGHEST_PRECEDENCE + 2)
public class SeedPlanTagEnsurer implements ApplicationRunner {

    private final JdbcTemplate jdbc;

    // id, name, color, sort_order
    private static final List<Object[]> TAGS = Arrays.asList(new Object[][]{
            {1, "增肌", "#722ed1", 1},
            {2, "减脂", "#52c41a", 2},
            {3, "力量", "#fa8c16", 3},
            {4, "耐力", "#13c2c2", 4},
            {5, "新手", "#4DB6AC", 5},
            {6, "居家", "#8076a3", 6},
            {7, "器械", "#002fa7", 7},
            {8, "分化", "#d44848", 8},
    });

    @Override
    public void run(ApplicationArguments args) {
        try {
            for (Object[] row : TAGS) {
                long id = ((Number) row[0]).longValue();
                String name = (String) row[1];
                String color = (String) row[2];
                int sortOrder = ((Number) row[3]).intValue();
                jdbc.update(
                        "INSERT INTO shared_plan_tag (id, name, color, sort_order) VALUES (?, ?, ?, ?) " +
                                "ON DUPLICATE KEY UPDATE name = VALUES(name), color = VALUES(color), sort_order = VALUES(sort_order)",
                        id, name, color, sortOrder
                );
            }
            log.info("[SeedPlanTag] ✅ 已确保 shared_plan_tag 存在 {} 个默认业务标签，保留 shared_plan_tag_rel 关联", TAGS.size());
        } catch (Exception e) {
            log.error("[SeedPlanTag] 初始化 shared_plan_tag 失败：{}", e.getMessage(), e);
        }
    }
}
