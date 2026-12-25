package com.fitnote.modules.user.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 用户个人资料视图对象
 * 字段与前端 cloudUser 结构对齐，便于刷新本地登录态。
 * 昵称仅作为展示资料；未设置时客户端可回退显示用户名。邮箱只下发脱敏串。
 */
@Data
public class UserProfileVO {
    private Long id;
    private String username;
    /** 展示昵称；未设置时为空串 */
    private String nickname;
    /** 头像访问路径 */
    private String avatarUrl;
    /** 脱敏邮箱，如 1*********@qq.com；未绑定时为空串 */
    private String emailMasked;
    /** 是否已绑定邮箱（修改用户名/密码的前置条件） */
    private Boolean emailBound;
    private String phone;
    private Integer gender;
    private LocalDate birthday;
    private Integer totalTrainDays;
    private BigDecimal totalVolumeKg;
    private LocalDateTime registerTime;
}
