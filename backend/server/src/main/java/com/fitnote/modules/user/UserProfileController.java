package com.fitnote.modules.user;

import com.fitnote.common.BusinessException;
import com.fitnote.common.EmailUtils;
import com.fitnote.common.Result;
import com.fitnote.common.ResultCode;
import com.fitnote.common.StoragePaths;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.fitnote.entity.SysUser;
import com.fitnote.mapper.SysUserMapper;
import com.fitnote.modules.user.dto.BindEmailDTO;
import com.fitnote.modules.user.dto.ChangePasswordDTO;
import com.fitnote.modules.user.dto.ChangeUsernameDTO;
import com.fitnote.modules.user.dto.UserProfileDTO;
import com.fitnote.modules.user.vo.UserProfileVO;
import com.fitnote.security.SecurityUtils;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.util.StringUtils;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * 普通用户（小程序 / APP / H5）自己的个人资料接口
 * 路径：/api/user/profile、/api/user/avatar、/api/user/email、/api/user/username、/api/user/password
 *
 * 权限：必须为 USER 类型 JWT（由 JwtAuthFilter + anyRequest.authenticated 保证）
 * 所有操作仅能查看 / 修改当前登录用户自己的资料。
 *
 * 账号体系说明：
 *  - 用户名（username）是登录账号；昵称（nickname）仅用于展示，可由本人在个人资料中修改；
 *  - 邮箱是敏感操作（改用户名 / 改密码）的身份凭证，未绑定前不允许改这两项。
 */
@RestController
@RequestMapping("/api/user")
@RequiredArgsConstructor
public class UserProfileController {

    private final SysUserMapper userMapper;
    private final PasswordEncoder encoder;

    @Value("${fitnote.avatar.base-dir:./data/avatars}")
    private String avatarBaseDir;

    /** 头像 web 访问前缀（配合 WebMvcConfig 静态映射） */
    @Value("${fitnote.avatar.url-prefix:/avatars}")
    private String avatarUrlPrefix;

    /** 单文件大小上限 5MB（multipart 全局上限为 50MB，这里再防御一次） */
    private static final long MAX_AVATAR_BYTES = 5L * 1024 * 1024;

    /**
     * 获取当前登录用户的个人资料
     */
    @GetMapping("/profile")
    public Result<UserProfileVO> getProfile() {
        Long userId = SecurityUtils.getUserIdOrThrow();
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        return Result.ok(toVO(u));
    }

    /**
     * 修改当前登录用户的个人资料（展示昵称 / 头像 / 手机号 / 性别 / 生日）
     * 仅非空字段会被更新；用户名、邮箱、密码分别由独立接口处理。
     */
    @PutMapping("/profile")
    public Result<UserProfileVO> updateProfile(@RequestBody UserProfileDTO dto) {
        Long userId = SecurityUtils.getUserIdOrThrow();
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        if (u.getStatus() == null || u.getStatus() != 1) {
            throw new BusinessException(ResultCode.FORBIDDEN, "账号已被停用");
        }

        boolean changed = false;
        if (dto.getNickname() != null) {
            String nickname = dto.getNickname().trim();
            if (nickname.isEmpty() || nickname.length() > 30) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "昵称需为 1-30 个字符");
            }
            if (nickname.chars().anyMatch(Character::isISOControl)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "昵称包含不支持的控制字符");
            }
            u.setNickname(nickname);
            changed = true;
        }
        if (dto.getAvatarUrl() != null) {
            String a = dto.getAvatarUrl().trim();
            // 仅允许相对 /avatars/** 路径，杜绝 SSRF / 越权外链
            if (!a.isEmpty() && !a.startsWith(avatarUrlPrefix + "/") && !a.startsWith("/avatars/")) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "头像地址非法");
            }
            u.setAvatarUrl(a.isEmpty() ? null : a);
            changed = true;
        }
        if (dto.getPhone() != null) {
            String p = dto.getPhone().trim();
            if (!p.isEmpty() && !p.matches("^1[3-9]\\d{9}$")) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "手机号格式不正确");
            }
            u.setPhone(p.isEmpty() ? null : p);
            changed = true;
        }
        if (dto.getGender() != null) {
            int g = dto.getGender();
            if (g < 0 || g > 2) throw new BusinessException(ResultCode.BAD_REQUEST, "性别取值非法");
            u.setGender(g);
            changed = true;
        }
        if (dto.getBirthday() != null) {
            if (dto.getBirthday().isAfter(LocalDate.now())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "生日不能晚于今天");
            }
            u.setBirthday(dto.getBirthday());
            changed = true;
        }

        if (changed) {
            u.setLastActiveTime(LocalDateTime.now());
            userMapper.updateById(u);
        }
        // 回查最新数据返回
        SysUser fresh = userMapper.selectById(userId);
        return Result.ok(toVO(fresh));
    }

    /**
     * 绑定 / 更换邮箱。
     * 要求格式合法（DTO 上 @Email + EmailUtils 双重校验），且不能与其他账号重复。
     * 账号已绑定邮箱时属于"换绑"，必须先输入原绑定邮箱通过身份验证，否则任何人都能改绑。
     * 绑定成功后接口只返回脱敏串（1*********@qq.com），完整邮箱不再下发。
     */
    @PostMapping("/email")
    public Result<UserProfileVO> bindEmail(@Valid @RequestBody BindEmailDTO dto) {
        Long userId = SecurityUtils.getUserIdOrThrow();
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        requireActive(u);

        String email = EmailUtils.normalize(dto.getEmail());
        if (!EmailUtils.isValid(email)) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "邮箱格式不正确");
        }

        // 换绑：已有邮箱时必须验证原邮箱，避免邮箱被他人随意改走
        if (!EmailUtils.isBlank(u.getEmail())) {
            String oldEmail = EmailUtils.normalize(dto.getOldEmail());
            if (EmailUtils.isBlank(oldEmail)) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "请输入当前绑定的完整邮箱以验证身份");
            }
            if (!EmailUtils.matches(oldEmail, u.getEmail())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "原邮箱不正确，请输入完整的当前绑定邮箱");
            }
            if (EmailUtils.matches(email, u.getEmail())) {
                throw new BusinessException(ResultCode.BAD_REQUEST, "新邮箱与当前绑定邮箱相同");
            }
        }

        // 同一邮箱只能绑定一个账号
        SysUser exists = userMapper.selectOne(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getEmail, email)
                .last("LIMIT 1"));
        if (exists != null && !exists.getId().equals(userId)) {
            throw new BusinessException(ResultCode.CONFLICT, "该邮箱已被其他账号绑定");
        }

        u.setEmail(email);
        u.setLastActiveTime(LocalDateTime.now());
        userMapper.updateById(u);
        return Result.ok(toVO(u));
    }

    /**
     * 修改用户名（用户名即登录账号）。
     * 前置条件：已绑定邮箱；且请求里必须带上完整绑定邮箱，确认是本人操作。
     */
    @PutMapping("/username")
    public Result<UserProfileVO> changeUsername(@Valid @RequestBody ChangeUsernameDTO dto) {
        Long userId = SecurityUtils.getUserIdOrThrow();
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        requireActive(u);
        requireBoundEmail(u);

        if (!EmailUtils.matches(dto.getEmail(), u.getEmail())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "邮箱不正确，请输入完整的绑定邮箱");
        }

        String newUsername = dto.getNewUsername().trim();
        if (newUsername.length() < 3 || newUsername.length() > 30) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "用户名 3-30 字符");
        }
        if (newUsername.equals(u.getUsername())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "新用户名与当前用户名相同");
        }
        Long cnt = userMapper.selectCount(new LambdaQueryWrapper<SysUser>()
                .eq(SysUser::getUsername, newUsername));
        if (cnt != null && cnt > 0) throw new BusinessException(ResultCode.CONFLICT, "用户名已存在");

        u.setUsername(newUsername);
        u.setLastActiveTime(LocalDateTime.now());
        userMapper.updateById(u);

        SysUser fresh = userMapper.selectById(userId);
        return Result.ok(toVO(fresh));
    }

    /**
     * 修改密码（登录态下自助修改）。
     * 前置条件：已绑定邮箱；且请求里必须带上完整绑定邮箱。
     */
    @PutMapping("/password")
    public Result<Void> changePassword(@Valid @RequestBody ChangePasswordDTO dto) {
        Long userId = SecurityUtils.getUserIdOrThrow();
        SysUser u = userMapper.selectById(userId);
        if (u == null) throw new BusinessException(ResultCode.NOT_FOUND, "用户不存在");
        requireActive(u);
        requireBoundEmail(u);

        if (!EmailUtils.matches(dto.getEmail(), u.getEmail())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "邮箱不正确，请输入完整的绑定邮箱");
        }

        u.setPassword(encoder.encode(dto.getNewPassword()));
        u.setLastActiveTime(LocalDateTime.now());
        userMapper.updateById(u);
        return Result.ok();
    }

    /**
     * 上传当前用户头像（multipart/form-data）
     * 返回可直接用于 PUT /api/user/profile 的 avatarUrl（相对路径 /avatars/xxx.png）
     */
    @PostMapping("/avatar")
    public Result<String> uploadAvatar(@RequestParam("file") MultipartFile file) throws IOException {
        Long userId = SecurityUtils.getUserIdOrThrow();
        if (file == null || file.isEmpty()) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "头像文件为空");
        }
        if (file.getSize() > MAX_AVATAR_BYTES) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "头像不能超过 5MB");
        }
        String contentType = file.getContentType();
        if (contentType == null || !contentType.toLowerCase().startsWith("image/")) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "仅支持图片格式");
        }
        String original = file.getOriginalFilename();
        String ext = ".png";
        if (StringUtils.hasText(original) && original.contains(".")) {
            ext = original.substring(original.lastIndexOf('.')).toLowerCase();
        }
        // 简单白名单
        if (!ext.matches("\\.(png|jpg|jpeg|webp|gif)")) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "仅支持 png/jpg/jpeg/webp/gif 格式");
        }

        // 相对路径统一锚定到 server 模块根目录，避免随启动工作目录变化导致头像目录漂移
        Path dir = StoragePaths.resolve(avatarBaseDir);
        Files.createDirectories(dir);
        String filename = "u" + userId + "_" + System.currentTimeMillis() + "_" +
                UUID.randomUUID().toString().replace("-", "").substring(0, 8) + ext;
        Path target = dir.resolve(filename);
        Files.copy(file.getInputStream(), target, StandardCopyOption.REPLACE_EXISTING);

        String url = avatarUrlPrefix + "/" + filename;
        // 直接把头像写回当前用户，省去前端再调一次 PUT
        SysUser u = userMapper.selectById(userId);
        if (u != null) {
            u.setAvatarUrl(url);
            u.setLastActiveTime(LocalDateTime.now());
            userMapper.updateById(u);
        }
        return Result.ok(url);
    }

    /** 敏感操作前置校验：必须已绑定邮箱 */
    private void requireBoundEmail(SysUser u) {
        if (EmailUtils.isBlank(u.getEmail())) {
            throw new BusinessException(ResultCode.BAD_REQUEST, "请先绑定邮箱后再进行此操作");
        }
    }

    /** 账号状态校验：封禁账号不允许做敏感操作 */
    private void requireActive(SysUser u) {
        if (u.getStatus() == null || u.getStatus() != 1) {
            throw new BusinessException(ResultCode.FORBIDDEN, "账号已被停用");
        }
    }

    private UserProfileVO toVO(SysUser u) {
        UserProfileVO vo = new UserProfileVO();
        vo.setId(u.getId());
        vo.setUsername(u.getUsername());
        vo.setNickname(u.getNickname() == null ? "" : u.getNickname());
        vo.setAvatarUrl(u.getAvatarUrl());
        vo.setEmailMasked(EmailUtils.mask(u.getEmail()));
        vo.setEmailBound(!EmailUtils.isBlank(u.getEmail()));
        vo.setPhone(u.getPhone());
        vo.setGender(u.getGender());
        vo.setBirthday(u.getBirthday());
        vo.setTotalTrainDays(u.getTotalTrainDays());
        vo.setTotalVolumeKg(u.getTotalVolumeKg());
        vo.setRegisterTime(u.getRegisterTime());
        return vo;
    }
}
