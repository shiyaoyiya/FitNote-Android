package com.fitnote.modules.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

/**
 * 绑定 / 更换邮箱。邮箱须符合格式，且不能与其他账号重复。
 *
 * <p>换绑（账号已有邮箱）时必须额外带上原绑定邮箱 oldEmail，
 * 用于验证是本人操作；首次绑定可以为空。</p>
 */
@Data
public class BindEmailDTO {
    @NotBlank(message = "邮箱必填")
    @Email(message = "邮箱格式不正确")
    private String email;

    /** 原绑定邮箱（仅换绑时需要，首次绑定留空） */
    private String oldEmail;
}
