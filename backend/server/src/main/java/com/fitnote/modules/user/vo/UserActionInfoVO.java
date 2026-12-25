package com.fitnote.modules.user.vo;

import lombok.Data;

import java.math.BigDecimal;

/** 用户画像页 —— 动作信息（点「动作总数」卡片弹出） */
@Data
public class UserActionInfoVO {
    /** 动作名 */
    private String name;
    /** 动作部位（胸部/背部/腿部/肩部/手臂/腹部…），取自动作库的 categoryName */
    private String categoryName;
    /** 该动作累计容量 kg */
    private BigDecimal totalVolumeKg;
    /** 该动作累计有效组数 */
    private Integer setCount;
    /** 练过这个动作的天数 */
    private Integer usageDays;
    /** 最近一次使用日期 yyyy-MM-dd；从未使用为空串 */
    private String lastUsedDate;
}
