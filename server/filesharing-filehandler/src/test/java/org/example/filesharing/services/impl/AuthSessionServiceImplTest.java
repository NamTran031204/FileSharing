package org.example.filesharing.services.impl;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.file.service.filesharing.core.enums.auth.AuthProvider;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.UserBusinessException;
import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingKey;
import org.example.filesharing.entities.models.RefreshTokenEntity;
import org.example.filesharing.entities.models.UserAccessTokenEntity;
import org.example.filesharing.entities.models.UserEntity;
import org.example.filesharing.enums.AccessTokenStatus;
import org.example.filesharing.repositories.RefreshTokenRepo;
import org.example.filesharing.repositories.UserAccessTokenRepo;
import org.example.filesharing.repositories.UserRepo;
import org.example.filesharing.services.AuthSessionService.IssuedSession;
import org.example.filesharing.services.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.Duration;
import java.time.Instant;
import java.util.Base64;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class AuthSessionServiceImplTest {

    private JwtService jwt;
    private UserAccessTokenRepo uatRepo;
    private RefreshTokenRepo rtRepo;
    private UserRepo userRepo;
    private MongoTemplate mongo;
    private AuthSessionServiceImpl svc;
    private UserEntity user;
    private ListAppender<ILoggingEvent> logs;
    private final MockHttpServletRequest req = new MockHttpServletRequest();

    @BeforeEach
    void setUp() {
        RuntimeSettings settings = mock(RuntimeSettings.class);
        when(settings.duration(SettingKey.AUTH_JWT_ACCESS_TTL)).thenReturn(Duration.ofHours(1));
        when(settings.duration(SettingKey.AUTH_JWT_REFRESH_TTL)).thenReturn(Duration.ofDays(7));
        jwt = new JwtService(settings);
        ReflectionTestUtils.setField(jwt, "secretKey", Base64.getEncoder().encodeToString(new byte[48]));
        uatRepo = mock(UserAccessTokenRepo.class);
        rtRepo = mock(RefreshTokenRepo.class);
        userRepo = mock(UserRepo.class);
        mongo = mock(MongoTemplate.class);
        svc = new AuthSessionServiceImpl(jwt, uatRepo, rtRepo, userRepo, mongo, settings);
        user = UserEntity.builder().userId("u1").email("u@test.com").enabled(true).build();
        when(userRepo.findById("u1")).thenReturn(Optional.of(user));

        logs = new ListAppender<>();
        logs.start();
        ((Logger) LoggerFactory.getLogger(AuthSessionServiceImpl.class)).addAppender(logs);
    }

    @AfterEach
    void tearDown() {
        ((Logger) LoggerFactory.getLogger(AuthSessionServiceImpl.class)).detachAppender(logs);
    }

    private RefreshTokenEntity rec(String raw, String jti, Instant createdAt) {
        return RefreshTokenEntity.builder().id(JwtService.sha256Hex(raw)).userId("u1").jti(jti)
                .expiresAt(Instant.now().plusSeconds(600)).createdAt(createdAt).build();
    }

    private UserAccessTokenEntity session(String jti, AccessTokenStatus st) {
        return UserAccessTokenEntity.builder().userId("u1").tokenId(jti).status(st).build();
    }

    @Test
    void issueGhiRefreshLoiThiRefreshNullVaLogWarnCoUserId() {
        when(rtRepo.insert(any(RefreshTokenEntity.class))).thenThrow(new DataAccessResourceFailureException("x"));
        IssuedSession s = svc.issue(user, AuthProvider.LOCAL, null, req);
        assertNotNull(s.accessToken());
        assertNull(s.refreshToken());
        assertTrue(logs.list.stream().anyMatch(e -> e.getLevel() == Level.WARN && e.getFormattedMessage().contains("u1")));
    }

    @Test
    void issueGhiAccessLoiThiNemMongoError() {
        when(uatRepo.insert(any(UserAccessTokenEntity.class))).thenThrow(new DataAccessResourceFailureException("x"));
        UserBusinessException ex = assertThrows(UserBusinessException.class, () -> svc.issue(user, AuthProvider.LOCAL, null, req));
        assertEquals(ErrorCode.MONGO_ERROR, ex.getErrorCode());
        assertEquals("6100", ex.getErrorCode().getCode());
        verify(rtRepo, never()).insert(any(RefreshTokenEntity.class));
    }

    @Test
    void issueThanhCongCoRefresh() {
        IssuedSession s = svc.issue(user, AuthProvider.LOCAL, null, req);
        assertNotNull(s.refreshToken());
        verify(uatRepo).insert(any(UserAccessTokenEntity.class));
        verify(rtRepo).insert(any(RefreshTokenEntity.class));
    }

    @Test
    void refreshThanhCongXoaBanGhiCuBangFindAndRemove() {
        String access = jwt.issueAccessToken(user, AuthProvider.LOCAL, null).value();
        String jti = jwt.parse(access).getId();
        when(mongo.findAndRemove(any(Query.class), eq(RefreshTokenEntity.class))).thenReturn(rec("r", jti, Instant.now()));
        when(uatRepo.findByTokenId(jti)).thenReturn(Optional.of(session(jti, AccessTokenStatus.ACTIVE)));
        Optional<IssuedSession> out = svc.refresh(access, "r", req);
        assertTrue(out.isPresent());
        assertNotNull(out.get().refreshToken());
        verify(rtRepo, never()).deleteByJti(any());
    }

    @Test
    void refreshFindAndRemoveLoiThiNemMongoError() {
        String access = jwt.issueAccessToken(user, AuthProvider.LOCAL, null).value();
        when(mongo.findAndRemove(any(Query.class), eq(RefreshTokenEntity.class)))
                .thenThrow(new DataAccessResourceFailureException("x"));
        UserBusinessException ex = assertThrows(UserBusinessException.class, () -> svc.refresh(access, "r", req));
        assertEquals(ErrorCode.MONGO_ERROR, ex.getErrorCode());
        verify(uatRepo, never()).insert(any(UserAccessTokenEntity.class));
    }

    @Test
    void refreshCapJtiSaiKhongXoaBanGhi() {
        String access = jwt.issueAccessToken(user, AuthProvider.LOCAL, null).value();
        // findAndRemove tra null vi dieu kien jti khong khop
        when(mongo.findAndRemove(any(Query.class), eq(RefreshTokenEntity.class))).thenReturn(null);
        assertTrue(svc.refresh(access, "r", req).isEmpty());
        // dieu kien truy van phai chua jti cua access token
        org.mockito.ArgumentCaptor<Query> q = org.mockito.ArgumentCaptor.forClass(Query.class);
        verify(mongo).findAndRemove(q.capture(), eq(RefreshTokenEntity.class));
        String jti = jwt.parse(access).getId();
        assertEquals(jti, q.getValue().getQueryObject().get("jti"));
        assertEquals(JwtService.sha256Hex("r"), q.getValue().getQueryObject().get("_id"));
        assertTrue(q.getValue().getQueryObject().containsKey("expiresAt"));
        verify(rtRepo, never()).deleteByJti(any());
        verify(rtRepo, never()).deleteById(any());
    }

    @Test
    void refreshPhienRevokedThiRong() {
        String access = jwt.issueAccessToken(user, AuthProvider.LOCAL, null).value();
        String jti = jwt.parse(access).getId();
        when(mongo.findAndRemove(any(Query.class), eq(RefreshTokenEntity.class))).thenReturn(rec("r", jti, Instant.now()));
        when(uatRepo.findByTokenId(jti)).thenReturn(Optional.of(session(jti, AccessTokenStatus.REVOKED)));
        assertTrue(svc.refresh(access, "r", req).isEmpty());
    }

    @Test
    void refreshUserDisabledThiRong() {
        user.setEnabled(false);
        String access = jwt.issueAccessToken(user, AuthProvider.LOCAL, null).value();
        String jti = jwt.parse(access).getId();
        when(mongo.findAndRemove(any(Query.class), eq(RefreshTokenEntity.class))).thenReturn(rec("r", jti, Instant.now()));
        when(uatRepo.findByTokenId(jti)).thenReturn(Optional.of(session(jti, AccessTokenStatus.ACTIVE)));
        assertTrue(svc.refresh(access, "r", req).isEmpty());
    }

    @Test
    void refreshCreatedAtTruocSessionsValidAfterThiRong() {
        user.setSessionsValidAfter(Instant.now());
        String access = jwt.issueAccessToken(user, AuthProvider.LOCAL, null).value();
        String jti = jwt.parse(access).getId();
        when(mongo.findAndRemove(any(Query.class), eq(RefreshTokenEntity.class)))
                .thenReturn(rec("r", jti, Instant.now().minusSeconds(120)));
        when(uatRepo.findByTokenId(jti)).thenReturn(Optional.of(session(jti, AccessTokenStatus.ACTIVE)));
        assertTrue(svc.refresh(access, "r", req).isEmpty());
    }

    @Test
    void refreshThieuHoacRacThiRong() {
        assertTrue(svc.refresh(null, "r", req).isEmpty());
        assertTrue(svc.refresh("rac", null, req).isEmpty());
        assertTrue(svc.refresh("rac.rac.rac", "r", req).isEmpty());
        verifyNoInteractions(mongo);
    }

    @Test
    void logoutChiCookieRefreshThuHoiAccessCungCap() {
        when(mongo.findAndRemove(any(Query.class), eq(RefreshTokenEntity.class))).thenReturn(rec("r", "jtiR", Instant.now()));
        svc.logout(null, "r");
        verify(mongo).updateFirst(any(Query.class), any(Update.class), eq(UserAccessTokenEntity.class));
        verify(rtRepo).deleteByJti("jtiR");
    }

    @Test
    void logoutAccessHetHanVanThuHoi() {
        String access = jwt.issueAccessToken(user, AuthProvider.LOCAL, null).value();
        String jti = jwt.parse(access).getId();
        svc.logout(access, null);
        verify(mongo).updateFirst(any(Query.class), any(Update.class), eq(UserAccessTokenEntity.class));
        verify(rtRepo).deleteByJti(jti);
    }

    @Test
    void logoutKhongBaoGioNem() {
        when(mongo.findAndRemove(any(Query.class), eq(RefreshTokenEntity.class)))
                .thenThrow(new DataAccessResourceFailureException("x"));
        assertDoesNotThrow(() -> svc.logout("rac", "r"));
        assertDoesNotThrow(() -> svc.logout(null, null));
        assertTrue(logs.list.stream().anyMatch(e -> e.getLevel() == Level.ERROR));
    }
}
