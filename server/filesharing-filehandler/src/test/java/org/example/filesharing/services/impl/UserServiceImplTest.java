package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.enums.auth.UserGrantedRole;
import org.example.filesharing.entities.dtos.user.UserDto;
import org.example.filesharing.entities.models.UserEntity;
import org.example.filesharing.entities.models.user.AuthProviderInfo;
import com.file.service.filesharing.core.enums.auth.AuthProvider;
import org.example.filesharing.repositories.AdminRoleRepo;
import org.example.filesharing.repositories.UserRepo;
import org.example.filesharing.services.AdminPermission;
import org.example.filesharing.services.AdminPermissionResolver;
import org.example.filesharing.services.AuditService;
import org.example.filesharing.entities.dtos.auth.UserRegisterRequestDto;
import org.example.filesharing.entities.dtos.auth.UserRegisterResponseDto;
import org.example.filesharing.services.AuthSessionService;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

// AC-2 / AC-6c (BE): permissions va adminSide cua GET /api/users (self)
class UserServiceImplTest {

    private UserServiceImpl svc(UserRepo repo, AuditService audit) {
        return new UserServiceImpl(repo, null, null, null, audit,
                new AdminPermissionResolver(mock(AdminRoleRepo.class)));
    }

    private UserDto getSelf(UserGrantedRole... roles) {
        UserRepo repo = mock(UserRepo.class);
        AuditService audit = mock(AuditService.class);
        UserEntity u = UserEntity.builder().userId("me").email("me@test.com")
                .userGrantedRoles(new ArrayList<>(List.of(roles))).build();
        when(repo.findById("me")).thenReturn(Optional.of(u));
        when(audit.getCurrentUserId()).thenReturn("me");
        return svc(repo, audit).getUserById("");
    }

    @Test
    void userVaSa_permissionsRong_khongAdminSide() {
        UserDto d = getSelf(UserGrantedRole.ROLE_USER, UserGrantedRole.ROLE_SA);
        assertTrue(d.getPermissions().isEmpty());
        assertFalse(d.getAdminSide());
    }

    @Test
    void saThuan_fullCatalogue_adminSide() {
        UserDto d = getSelf(UserGrantedRole.ROLE_SA);
        assertEquals(AdminPermission.allNames().size(), d.getPermissions().size());
        assertTrue(d.getAdminSide());
    }

    @Test
    void nguoiKhac_khongLoQuyen() {
        UserRepo repo = mock(UserRepo.class);
        AuditService audit = mock(AuditService.class);
        when(repo.findById("other")).thenReturn(Optional.of(UserEntity.builder().userId("other")
                .userGrantedRoles(new ArrayList<>(List.of(UserGrantedRole.ROLE_SA))).build()));
        when(audit.getCurrentUserId()).thenReturn("me");
        UserDto d = svc(repo, audit).getUserById("other");
        assertNull(d.getPermissions());
        assertNull(d.getAdminSide());
    }

    // AC-3: dang ky khong cap phien (khong goi issue) va response khong mang token
    @Test
    void registerUser_khongCapPhien_khongTraToken() {
        UserRepo repo = mock(UserRepo.class);
        PasswordEncoder enc = mock(PasswordEncoder.class);
        AuthSessionService sessions = mock(AuthSessionService.class);
        when(enc.encode(any())).thenReturn("hash");
        when(repo.findByEmail("new@test.com")).thenReturn(Optional.empty());
        when(repo.save(any(UserEntity.class))).thenAnswer(i -> i.getArgument(0));
        UserServiceImpl s = new UserServiceImpl(repo, enc, sessions, null, mock(AuditService.class),
                new AdminPermissionResolver(mock(AdminRoleRepo.class)));
        UserRegisterRequestDto in = new UserRegisterRequestDto();
        in.setEmail("new@test.com");
        in.setPassword("pw123456");
        in.setConfirmPassword("pw123456");
        UserRegisterResponseDto out = s.registerUser(in, AuthProviderInfo.builder().provider(AuthProvider.LOCAL).build());
        verifyNoInteractions(sessions);
        assertTrue(java.util.Arrays.stream(UserRegisterResponseDto.class.getDeclaredFields())
                .noneMatch(f -> f.getName().toLowerCase().contains("token")));
        assertEquals("new@test.com", out.getEmail());
    }
}
