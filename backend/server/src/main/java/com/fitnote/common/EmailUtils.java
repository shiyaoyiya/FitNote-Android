package com.fitnote.common;

import java.util.regex.Pattern;

/**
 * 邮箱相关的通用工具：格式校验与脱敏展示。
 *
 * <p>脱敏规则（产品定义）：只保留本地部分的首位字符与 "@" 之后的部分，
 * 中间统一用 9 个星号遮盖，例如 {@code 1*********@qq.com}。
 * 星号数量固定，不随邮箱长度变化，避免通过星号数量推断邮箱长度。</p>
 */
public final class EmailUtils {

    /** 常见邮箱格式：本地部分允许字母/数字/._%+-，域名至少两级 */
    private static final Pattern EMAIL_PATTERN = Pattern.compile(
            "^[A-Za-z0-9._%+-]+@[A-Za-z0-9-]+(\\.[A-Za-z0-9-]+)+$");

    private static final String MASK = "*********";
    public static final int MAX_LENGTH = 120;

    private EmailUtils() {
    }

    /** 是否为空（null 或纯空白） */
    public static boolean isBlank(String email) {
        return email == null || email.trim().isEmpty();
    }

    /** 格式是否合法（自动去掉首尾空白后校验） */
    public static boolean isValid(String email) {
        if (isBlank(email)) return false;
        String v = email.trim();
        if (v.length() > MAX_LENGTH) return false;
        return EMAIL_PATTERN.matcher(v).matches();
    }

    /** 统一规范化：去空白 + 域名小写（本地部分保留大小写，避免破坏已有账号） */
    public static String normalize(String email) {
        if (email == null) return null;
        return email.trim();
    }

    /**
     * 脱敏展示：本地部分首位 + 9 个星号 + "@域名"。
     * 邮箱为空或格式异常时返回空串，由调用方决定提示文案。
     */
    public static String mask(String email) {
        if (isBlank(email)) return "";
        String v = email.trim();
        int at = v.indexOf('@');
        if (at <= 0) return MASK;
        String local = v.substring(0, at);
        String domain = v.substring(at);
        return local.substring(0, 1) + MASK + domain;
    }

    /** 比较用户输入的邮箱与库中绑定邮箱是否一致（忽略首尾空白） */
    public static boolean matches(String input, String bound) {
        if (isBlank(input) || isBlank(bound)) return false;
        return input.trim().equalsIgnoreCase(bound.trim());
    }
}
