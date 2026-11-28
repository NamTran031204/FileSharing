package org.example.filesharing.filters;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import jakarta.servlet.FilterChain;
import org.example.filesharing.configurations.AuthCookies;
import org.example.filesharing.entities.models.UserAccessTokenEntity;
import org.example.filesharing.enums.AccessTokenStatus;
import org.example.filesharing.repositories.UserAccessTokenRepo;
import org.springframework.dao.DataAccessResourceFailureException;
import java.util.Optional;
import org.example.filesharing.entities.models.UserEntity;
import org.example.filesharing.services.JwtService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;

import java.time.Instant;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {

    private static final String EMAIL = "u@test.com";
    private static final Instant MOC = Instant.parse("2026-01-01T00:00:10Z");

    private JwtService jwtService;
    private UserDetailsService userDetailsService;
    private JwtAuthenticationFilter filter;
    private UserEntity user;
    private UserAccessTokenRepo sessionRepo;

    @BeforeEach
    void setUp() {
        SecurityContextHolder.clearContext();
        jwtService = mock(JwtService.class);
        userDetailsService = mock(UserDetailsService.class);
        sessionRepo = mock(UserAccessTokenRepo.class);
        filter = new JwtAuthenticationFilter(jwtService, userDetailsService,
                mock(org.example.filesharing.services.AdminPermissionResolver.class),
                sessionRepo, mock(AuthCookies.class), new ObjectMapper());
        user = UserEntity.builder().userId("uid").email(EMAIL).enabled(true).userGrantedRoles(new java.util.ArrayList<>()).build();
        when(sessionRepo.findByTokenId("j1")).thenReturn(Optional.of(session(AccessTokenStatus.ACTIVE)));
        when(userDetailsService.loadUserByUsername(EMAIL)).thenReturn(user);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    private UserAccessTokenEntity session(AccessTokenStatus st) {
        return UserAccessTokenEntity.builder().userId("uid").tokenId("j1").status(st).build();
    }

    private Claims claims(String jti, Date iat) {
        var b = Jwts.claims().subject(EMAIL);
        if (jti != null) b.id(jti);
        if (iat != null) b.issuedAt(iat);
        return b.build();
    }

    private MockHttpServletResponse run(Date iat) throws Exception {
        return runWith(claims("j1", iat));
    }

    private MockHttpServletResponse runWith(Claims c) throws Exception {
        when(jwtService.parse("t")).thenReturn(c);
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer t");
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, chain);
        // chain luon duoc goi (tru nhanh 500), quyet dinh nam o authentication
        if (res.getStatus() == 200) verify(chain).doFilter(any(), any());
        return res;
    }

    @Test
    void phienRevoked_khongAuthenticated() throws Exception {
        when(sessionRepo.findByTokenId("j1")).thenReturn(Optional.of(session(AccessTokenStatus.REVOKED)));
        run(new Date());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void khongCoBanGhiPhien_khongAuthenticated() throws Exception {
        when(sessionRepo.findByTokenId("j1")).thenReturn(Optional.empty());
        run(new Date());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    // AC-13: JWT cu khong jti
    @Test
    void khongJti_khongAuthenticated() throws Exception {
        runWith(claims(null, new Date()));
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void phienCuaUserKhac_khongAuthenticated() throws Exception {
        when(sessionRepo.findByTokenId("j1")).thenReturn(Optional.of(
                UserAccessTokenEntity.builder().userId("khac").tokenId("j1").status(AccessTokenStatus.ACTIVE).build()));
        run(new Date());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    // AC-14c: Mongo loi khi tra phien -> 500 code 6100, khong phai 401
    @Test
    void dataAccessException_500va6100() throws Exception {
        when(sessionRepo.findByTokenId("j1")).thenThrow(new DataAccessResourceFailureException("x"));
        MockHttpServletResponse res = runWith(claims("j1", new Date()));
        assertEquals(500, res.getStatus());
        assertTrue(res.getContentAsString().contains("\"code\":\"6100\""), res.getContentAsString());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void cookieAccess_duocDungKhiKhongCoBearer() throws Exception {
        AuthCookies cookies = mock(AuthCookies.class);
        when(cookies.readAccess(any())).thenReturn("t");
        filter = new JwtAuthenticationFilter(jwtService, userDetailsService,
                mock(org.example.filesharing.services.AdminPermissionResolver.class), sessionRepo, cookies, new ObjectMapper());
        when(jwtService.parse("t")).thenReturn(claims("j1", new Date()));
        filter.doFilter(new MockHttpServletRequest(), new MockHttpServletResponse(), mock(FilterChain.class));
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void userDisabled_khongAuthenticated() throws Exception {
        user.setEnabled(false);
        run(new Date(MOC.plusSeconds(100).toEpochMilli()));
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void iatTruocMoc_khongAuthenticated() throws Exception {
        user.setSessionsValidAfter(MOC);
        run(new Date(MOC.minusSeconds(1).toEpochMilli()));
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void iatSauMoc_authenticated() throws Exception {
        user.setSessionsValidAfter(MOC);
        run(new Date(MOC.plusSeconds(1).toEpochMilli()));
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void iatCungGiayVoiMoc_catVeGiayNenHopLe() throws Exception {
        user.setSessionsValidAfter(MOC);
        run(new Date(MOC.toEpochMilli() + 500));
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void sessionsValidAfterNull_tokenCuVanChay() throws Exception {
        run(null);
        assertNotNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void thieuIatNhungCoMoc_tuChoi() throws Exception {
        user.setSessionsValidAfter(MOC);
        run(null);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void shouldNotFilter_chiLogoutVaRefreshDangPost() {
        for (String path : new String[]{"/api/auth/logout", "/api/auth/refresh-token"}) {
            assertTrue(filter.shouldNotFilter(new MockHttpServletRequest("POST", path)));
        }
        assertFalse(filter.shouldNotFilter(new MockHttpServletRequest("POST", "/api/auth/login")));
        assertFalse(filter.shouldNotFilter(new MockHttpServletRequest("POST", "/api/auth/logout/x")));
        assertFalse(filter.shouldNotFilter(new MockHttpServletRequest("GET", "/api/auth/logout")));
        assertFalse(filter.shouldNotFilter(new MockHttpServletRequest("GET", "/api/users")));
    }
}
