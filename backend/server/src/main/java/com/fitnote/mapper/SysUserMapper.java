package com.fitnote.mapper;

import com.baomidou.mybatisplus.core.mapper.BaseMapper;
import com.fitnote.entity.SysUser;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;
import org.apache.ibatis.annotations.Update;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

public interface SysUserMapper extends BaseMapper<SysUser> {

    /**
     * 原子性地 GREATEST 更新用户训练统计。
     * 避免 select-then-update 的并发丢更新问题。
     * total_train_days 为 null 时按 0 比较；total_volume_kg 同理。
     */
    @Update("UPDATE sys_user SET " +
            "  total_train_days = GREATEST(COALESCE(total_train_days, 0), #{days}), " +
            "  total_volume_kg = GREATEST(COALESCE(total_volume_kg, 0), #{volumeKg}), " +
            "  last_active_time = NOW(), " +
            "  update_time = NOW() " +
            "WHERE id = #{userId}")
    int updateTrainStatsGreatest(@Param("userId") Long userId,
                                 @Param("days") Integer days,
                                 @Param("volumeKg") BigDecimal volumeKg);

    /**
     * 全站累计训练容量（kg）—— SQL 聚合，替代「selectList(null) 全表加载再 stream 求和」。
     * 手写 SQL 不会自动追加逻辑删除条件，这里显式过滤 deleted = 0。
     */
    @Select("SELECT COALESCE(SUM(total_volume_kg), 0) FROM sys_user WHERE deleted = 0")
    BigDecimal sumTotalVolumeKg();

    /**
     * 按注册日期统计新增用户数 —— SQL GROUP BY，替代「拉全量实体再 Java groupingBy」。
     * 返回每行：{ d = DATE(register_time), c = COUNT(*) }
     */
    @Select("SELECT DATE(register_time) AS d, COUNT(*) AS c FROM sys_user " +
            "WHERE deleted = 0 AND register_time >= #{start} GROUP BY DATE(register_time)")
    List<Map<String, Object>> countRegisterByDay(@Param("start") LocalDateTime start);

    /**
     * 按最后活跃日期统计活跃用户数 —— SQL GROUP BY。
     * 返回每行：{ d = DATE(last_active_time), c = COUNT(*) }
     */
    @Select("SELECT DATE(last_active_time) AS d, COUNT(*) AS c FROM sys_user " +
            "WHERE deleted = 0 AND last_active_time >= #{start} GROUP BY DATE(last_active_time)")
    List<Map<String, Object>> countActiveByDay(@Param("start") LocalDateTime start);
}
