package com.fitnote.modules.auth;

import com.fitnote.modules.auth.dto.*;

import jakarta.servlet.http.HttpServletRequest;

public interface AuthService {
    UserLoginVO register(RegisterDTO dto);
    UserLoginVO userLogin(UserLoginDTO dto);
    AdminLoginVO adminLogin(AdminLoginDTO dto);
    TokenRefreshVO refresh(HttpServletRequest req);
    UserLoginVO wechatLogin(WechatLoginDTO dto);
    void bindWechatAccount(WechatBindAccountDTO dto);

    /** 忘记密码：按用户名查绑定邮箱的脱敏提示 */
    ForgotPasswordHintVO precheckForgotPassword(ForgotPasswordPrecheckDTO dto);

    /** 忘记密码：用户名 + 绑定邮箱 + 新密码，校验通过后直接重置密码 */
    void resetPassword(ResetPasswordDTO dto);
}
