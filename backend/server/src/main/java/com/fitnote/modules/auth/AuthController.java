package com.fitnote.modules.auth;

import com.fitnote.common.Result;
import com.fitnote.modules.auth.dto.*;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.*;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final AuthService authService;

    @PostMapping("/user/register")
    public Result<UserLoginVO> userRegister(@Valid @RequestBody RegisterDTO dto) {
        return Result.ok(authService.register(dto));
    }

    @PostMapping("/user/login")
    public Result<UserLoginVO> userLogin(@Valid @RequestBody UserLoginDTO dto) {
        return Result.ok(authService.userLogin(dto));
    }

    @PostMapping("/admin/login")
    public Result<AdminLoginVO> adminLogin(@Valid @RequestBody AdminLoginDTO dto) {
        return Result.ok(authService.adminLogin(dto));
    }

    @PostMapping("/refresh")
    public Result<TokenRefreshVO> refresh(HttpServletRequest request) {
        return Result.ok(authService.refresh(request));
    }

    @PostMapping("/logout")
    public Result<?> logout() {
        // 无状态 JWT 模式：前端清除本地 Token 即可
        return Result.ok();
    }

    @PostMapping("/wechat/login")
    public Result<UserLoginVO> wechatLogin(@Valid @RequestBody WechatLoginDTO dto) {
        return Result.ok(authService.wechatLogin(dto));
    }

    @PostMapping("/wechat/bind-account")
    public Result<Void> bindAccount(@Valid @RequestBody WechatBindAccountDTO dto) {
        authService.bindWechatAccount(dto);
        return Result.ok();
    }

    /**
     * 忘记密码 - 预检：输入用户名后返回绑定邮箱的脱敏提示（如 1*********@qq.com）。
     * 前端把这条提示放在邮箱输入框的 placeholder 上，要求用户输入完整邮箱。
     */
    @PostMapping("/user/forgot-password/precheck")
    public Result<ForgotPasswordHintVO> precheckForgotPassword(@Valid @RequestBody ForgotPasswordPrecheckDTO dto) {
        return Result.ok(authService.precheckForgotPassword(dto));
    }

    /**
     * 忘记密码 - 保存新密码：用户名不存在 / 邮箱与绑定邮箱不一致时保存失败。
     */
    @PostMapping("/user/reset-password")
    public Result<Void> resetPassword(@Valid @RequestBody ResetPasswordDTO dto) {
        authService.resetPassword(dto);
        return Result.ok();
    }
}
