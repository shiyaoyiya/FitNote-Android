package com.fitnote.modules.user.vo;

import lombok.Data;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Data
public class UserDetailVO {
    private Long id;
    private String username;
    private String avatarUrl;
    /** 脱敏邮箱（1*********@qq.com），未绑定为空串 */
    private String emailMasked;
    private Boolean emailBound;
    private String phone;
    private Integer gender;
    private LocalDate birthday;
    private Integer status;
    private String openid;
    private Integer loginType;
    private Integer totalTrainDays;
    private BigDecimal totalVolumeKg;
    private LocalDateTime lastLoginTime;
    private LocalDateTime lastActiveTime;
    private LocalDateTime registerTime;
}
