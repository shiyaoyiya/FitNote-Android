package com.fitnote.modules.auth.dto;

import lombok.AllArgsConstructor;
import lombok.Data;

/**
 * 忘记密码预检结果：给前端渲染邮箱输入框的提示文案（脱敏邮箱）。
 */
@Data
@AllArgsConstructor
public class ForgotPasswordHintVO {
    /** 用户名（回显，便于前端展示） */
    private String username;
    /** 脱敏后的绑定邮箱，如 1*********@qq.com；未绑定时为空串 */
    private String maskedEmail;
    /** 是否已绑定邮箱；未绑定时前端提示「该账号未绑定邮箱，无法自助找回」 */
    private Boolean emailBound;
}
