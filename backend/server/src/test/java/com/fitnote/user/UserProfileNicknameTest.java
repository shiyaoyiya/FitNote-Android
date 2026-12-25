package com.fitnote.user;

import com.fitnote.common.BusinessException;
import com.fitnote.entity.SysUser;
import com.fitnote.mapper.SysUserMapper;
import com.fitnote.modules.user.UserProfileController;
import com.fitnote.modules.user.dto.UserProfileDTO;
import com.fitnote.modules.user.vo.UserProfileVO;
import com.fitnote.security.DualUserPrincipal;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserProfileNicknameTest {
    @Mock SysUserMapper userMapper;
    @Mock PasswordEncoder passwordEncoder;

    private UserProfileController controller;
    private SysUser user;

    @BeforeEach
    void setUp() {
        controller = new UserProfileController(userMapper, passwordEncoder);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(
                        new DualUserPrincipal(7L, "USER", "", "login_name"), null, List.of()));
        user = new SysUser();
        user.setId(7L);
        user.setUsername("login_name");
        user.setStatus(1);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void updateProfileTrimsAndPersistsDisplayNicknameWithoutChangingLoginIdentity() {
        when(userMapper.selectById(7L)).thenReturn(user);
        UserProfileDTO dto = new UserProfileDTO();
        dto.setNickname("  铁人阿明  ");

        UserProfileVO response = controller.updateProfile(dto).getData();

        assertEquals("铁人阿明", response.getNickname());
        assertEquals("login_name", response.getUsername());
        assertEquals("铁人阿明", user.getNickname());
        verify(userMapper).updateById(user);
    }

    @Test
    void blankOrTooLongNicknameIsRejectedWithoutWriting() {
        when(userMapper.selectById(7L)).thenReturn(user);
        for (String invalid : List.of("   ", "x".repeat(31), "bad\u0000name")) {
            UserProfileDTO dto = new UserProfileDTO();
            dto.setNickname(invalid);
            assertThrows(BusinessException.class, () -> controller.updateProfile(dto));
        }
        verify(userMapper, never()).updateById(any(SysUser.class));
    }
}
