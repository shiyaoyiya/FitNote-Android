package com.fitnote.modules.user.dto;

import lombok.Data;

/**
 * 用户自助更新个人资料 DTO
 * 只允许更新展示昵称 / 头像 / 手机号 / 性别 / 生日。
 * 用户名、邮箱、密码分别走独立接口（改用户名/改密码需要邮箱校验）。
 */
@Data
public class UserProfileDTO {
    /** 展示昵称，可空表示不更新；仅用于展示，不改变登录用户名 */
    private String nickname;
    /** 头像访问路径（相对 /avatars/xxx.png），可空表示不更新 */
    private String avatarUrl;
    /** 手机号，可空表示不更新 */
    private String phone;
    /** 性别 0未知 1男 2女，可空表示不更新 */
    private Integer gender;
    /** 生日 yyyy-MM-dd，可空表示不更新 */
    private java.time.LocalDate birthday;
}
