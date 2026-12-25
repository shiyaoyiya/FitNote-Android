package com.fitnote.modules.auth.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 忘记密码 - 第一步：输入要找回的用户名，用于查询其绑定邮箱的脱敏提示。
 */
@Data
public class ForgotPasswordPrecheckDTO {
    @NotBlank(message = "用户名必填")
    private String username;
}
