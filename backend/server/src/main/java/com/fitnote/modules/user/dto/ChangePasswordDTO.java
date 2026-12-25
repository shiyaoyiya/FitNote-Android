package com.fitnote.modules.user.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 修改密码（登录态下自助修改）：必须已绑定邮箱，并输入一遍绑定邮箱确认是本人操作。
 */
@Data
public class ChangePasswordDTO {
    @NotBlank(message = "请输入绑定邮箱确认身份")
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
