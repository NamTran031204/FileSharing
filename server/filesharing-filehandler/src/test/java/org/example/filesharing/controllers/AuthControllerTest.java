package org.example.filesharing.controllers;

import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.GlobalExceptionHandler;
import com.file.service.filesharing.core.exceptions.specException.UserBusinessException;
import com.file.service.filesharing.core.setting.RuntimeSettings;
import org.example.filesharing.configurations.AuthCookies;
import org.example.filesharing.services.AuthSessionService;
import org.example.filesharing.services.AuthSessionService.IssuedSession;
import org.example.filesharing.services.GoogleAuthService;
import org.example.filesharing.services.MetadataService;
import org.example.filesharing.services.UserService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Duration;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyBoolean;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

// AC-2/AC-14b: login/google dat cookie, refresh/logout ma loi; AuthCookies that, service bi mock
@WebMvcTest(controllers = AuthController.class)
@AutoConfigureMockMvc(addFilters = false)
@Import({AuthCookies.class, GlobalExceptionHandler.class})
class AuthControllerTest {

    private static final String LOGIN = "{\"email\":\"u@test.com\",\"password\":\"Passw0rd!\"}";
    private static final String GOOGLE = "{\"credential\":\"cred\"}";

    @Autowired
    MockMvc mvc;
    @MockBean
    UserService userService;
    @MockBean
    GoogleAuthService googleAuthService;
    @MockBean
    MetadataService metadataService;
    @MockBean
    AuthSessionService authSessionService;
    @MockBean
    RuntimeSettings runtimeSettings;
    // JwtAuthenticationFilter la bean Filter nen WebMvcTest van nap, can cac dependency cua no
    @MockBean
    org.example.filesharing.services.JwtService jwtService;
    @MockBean
    org.springframework.security.core.userdetails.UserDetailsService userDetailsService;
    @MockBean
    org.example.filesharing.services.AdminPermissionResolver adminPermissionResolver;
    @MockBean
    org.example.filesharing.repositories.UserAccessTokenRepo userAccessTokenRepo;

    @BeforeEach
    void setUp() {
        when(runtimeSettings.duration(any())).thenReturn(Duration.ofDays(7));
    }

    private List<String> cookies(MockHttpServletResponse r) {
        return r.getHeaders(HttpHeaders.SET_COOKIE);
    }

    private MockHttpServletResponse postJson(String url, String body) throws Exception {
        return mvc.perform(post(url).contentType(MediaType.APPLICATION_JSON).content(body)).andReturn().getResponse();
    }

    @Test
    void login_datCookieAccessVaRefresh_bodyKhongCoToken() throws Exception {
        when(userService.loginUser(any(), any())).thenReturn(new IssuedSession("ACC", "REF"));
        MockHttpServletResponse r = postJson("/api/auth/login", LOGIN);
        assertEquals(200, r.getStatus());
        List<String> c = cookies(r);
        assertEquals(2, c.size(), c.toString());
        assertTrue(c.stream().anyMatch(x -> x.startsWith("fs_access_token=ACC") && x.contains("Path=/api;") && x.contains("HttpOnly")), c.toString());
        assertTrue(c.stream().anyMatch(x -> x.startsWith("fs_refresh_token=REF") && x.contains("Path=/api/auth") && x.contains("HttpOnly")), c.toString());
        String body = r.getContentAsString();
        assertTrue(!body.contains("ACC") && !body.contains("REF"), body);
        assertTrue(body.contains("\"isSuccessful\":true"), body);
    }

    @Test
    void login_refreshNull_chiCookieAccessVaLenhXoaRefresh() throws Exception {
        when(userService.loginUser(any(), any())).thenReturn(new IssuedSession("ACC", null));
        List<String> c = cookies(postJson("/api/auth/login", LOGIN));
        assertEquals(2, c.size(), c.toString());
        assertTrue(c.stream().anyMatch(x -> x.startsWith("fs_access_token=ACC")), c.toString());
        assertTrue(c.stream().anyMatch(x -> x.startsWith("fs_refresh_token=;") && x.contains("Max-Age=0")), c.toString());
    }

    @Test
    void login_mongoError_khongSetCookie_code6100() throws Exception {
        when(userService.loginUser(any(), any())).thenThrow(new UserBusinessException(ErrorCode.MONGO_ERROR));
        MockHttpServletResponse r = postJson("/api/auth/login", LOGIN);
        assertTrue(cookies(r).isEmpty(), cookies(r).toString());
        assertEquals(500, r.getStatus());
        assertTrue(r.getContentAsString().contains("\"code\":\"6100\""), r.getContentAsString());
    }

    @Test
    void googleLoginVaRegister_datCookie() throws Exception {
        when(googleAuthService.authenticateWithGoogle(anyString(), anyBoolean(), any())).thenReturn(new IssuedSession("A", "R"));
        for (String url : List.of("/api/auth/google/login", "/api/auth/google/register")) {
            MockHttpServletResponse r = postJson(url, GOOGLE);
            assertEquals(200, r.getStatus(), url);
            assertEquals(2, cookies(r).size(), url);
        }
    }

    @Test
    void refresh_rong_401va5205_xoaHaiCookie() throws Exception {
        when(authSessionService.refresh(any(), any(), any())).thenReturn(Optional.empty());
        MockHttpServletResponse r = mvc.perform(post("/api/auth/refresh-token")).andReturn().getResponse();
        assertEquals(401, r.getStatus());
        assertTrue(r.getContentAsString().contains("\"code\":\"5205\""), r.getContentAsString());
        List<String> c = cookies(r);
        assertEquals(2, c.size(), c.toString());
        assertTrue(c.stream().allMatch(x -> x.contains("Max-Age=0")), c.toString());
    }

    @Test
    void refresh_thanhCong_datCookieMoi() throws Exception {
        when(authSessionService.refresh(any(), any(), any())).thenReturn(Optional.of(new IssuedSession("A2", "R2")));
        MockHttpServletResponse r = mvc.perform(post("/api/auth/refresh-token")).andReturn().getResponse();
        assertEquals(200, r.getStatus());
        assertTrue(cookies(r).stream().anyMatch(x -> x.startsWith("fs_refresh_token=R2")), cookies(r).toString());
    }

    // quyet dinh cua parent: Mongo loi khi refresh -> 500, KHONG xoa cookie
    @Test
    void refresh_mongoError_500_khongXoaCookie() throws Exception {
        when(authSessionService.refresh(any(), any(), any())).thenThrow(new UserBusinessException(ErrorCode.MONGO_ERROR));
        MockHttpServletResponse r = mvc.perform(post("/api/auth/refresh-token")).andReturn().getResponse();
        assertEquals(500, r.getStatus());
        assertTrue(r.getContentAsString().contains("\"code\":\"6100\""), r.getContentAsString());
        assertTrue(cookies(r).isEmpty(), cookies(r).toString());
    }

    @Test
    void logout_luon200_xoaCookie() throws Exception {
        MockHttpServletResponse r = mvc.perform(post("/api/auth/logout")).andReturn().getResponse();
        assertEquals(200, r.getStatus());
        assertEquals(2, cookies(r).size());
        assertTrue(cookies(r).stream().allMatch(x -> x.contains("Max-Age=0")), cookies(r).toString());
    }
}
