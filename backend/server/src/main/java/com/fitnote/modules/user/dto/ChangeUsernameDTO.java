package com.fitnote.modules.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

/**
 * 修改用户名：必须已绑定邮箱，并输入一遍绑定邮箱确认是本人操作。
 */
@Data
public class ChangeUsernameDTO {
    @NotBlank(message = "新用户名必填")
    @Size(min = 3, max = 30, message = "用户名 3-30 字符")
    @Pattern(regexp = "^[A-Za-z0-9_\\u4e00-\\u9fa5]+$", message = "用户名仅支持中英文、数字与下划线")
    private String newUsername;

    @NotBlank(message = "请输入绑定邮箱确认身份")
    private String email;
}
