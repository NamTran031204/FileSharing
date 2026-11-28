package org.example.filesharing.services;

import com.file.service.filesharing.core.enums.auth.AuthProvider;
import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingKey;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import org.example.filesharing.entities.models.UserEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.util.Base64;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtServiceTest {

    private static final String KEY = Base64.getEncoder().encodeToString(new byte[48]);
    private static final String KEY2 = Base64.getEncoder().encodeToString("khac-nhau-khac-nhau-khac-nhau-khac-nhau-1234".getBytes());

    private RuntimeSettings settings;
    private JwtService jwt;
    private final UserEntity user = UserEntity.builder().email("u@test.com").build();

    @BeforeEach
    void setUp() {
        settings = mock(RuntimeSettings.class);
        when(settings.duration(SettingKey.AUTH_JWT_ACCESS_TTL)).thenReturn(Duration.ofHours(1));
        jwt = new JwtService(settings);
        ReflectionTestUtils.setField(jwt, "secretKey", KEY);
    }

    @Test
    void accessTokenCoJtiVaParseDuoc() {
        JwtService.AccessToken t = jwt.issueAccessToken(user, AuthProvider.LOCAL, null);
        Claims c = jwt.parse(t.value());
        assertEquals(t.jti(), c.getId());
        assertEquals("u@test.com", c.getSubject());
        assertEquals("LOCAL", c.get("provider", String.class));
    }

    @Test
    void parseIgnoringExpiryTraClaimsTokenHetHan() {
        when(settings.duration(SettingKey.AUTH_JWT_ACCESS_TTL)).thenReturn(Duration.ofSeconds(-10));
        JwtService.AccessToken t = jwt.issueAccessToken(user, AuthProvider.GOOGLE, "sub1");
        assertThrows(JwtException.class, () -> jwt.parse(t.value()));
        Claims c = jwt.parseIgnoringExpiry(t.value());
        assertEquals(t.jti(), c.getId());
        assertEquals("sub1", c.get("providerId", String.class));
    }

    @Test
    void chuKySaiNemKheCaKhiBoQuaHan() {
        String token = jwt.issueAccessToken(user, AuthProvider.LOCAL, null).value();
        ReflectionTestUtils.setField(jwt, "secretKey", KEY2);
        assertThrows(JwtException.class, () -> jwt.parse(token));
        assertThrows(JwtException.class, () -> jwt.parseIgnoringExpiry(token));
    }

    @Test
    void refreshDucVaSha256() {
        String r1 = jwt.newRefreshToken();
        assertEquals(43, r1.length());
        assertNotEquals(r1, jwt.newRefreshToken());
        // sha256("abc")
        assertEquals("ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad", JwtService.sha256Hex("abc"));
    }
}
