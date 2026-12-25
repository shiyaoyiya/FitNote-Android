package com.fitnote.modules.auth.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 忘记密码 - 第二步：用户名 + 完整绑定邮箱 + 新密码。
 * 用户名不存在或邮箱与绑定邮箱不一致时保存失败。
 */
@Data
public class ResetPasswordDTO {
    @NotBlank(message = "用户名必填")
    private String username;
    @NotBlank(message = "邮箱必填")
    private String email;
    @NotBlank(message = "新密码必填")
    @Size(min = 6, max = 30, message = "密码 6-30 字符")
    private String newPassword;
    @NotBlank(message = "确认密码必填")
    private String confirmPassword;

    @AssertTrue(message = "两次密码不一致")
    public boolean isMatch() {
        return newPassword != null && newPassword.equals(confirmPassword);
    }
}
