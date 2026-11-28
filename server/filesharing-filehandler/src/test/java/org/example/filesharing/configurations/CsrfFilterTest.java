package org.example.filesharing.configurations;

import com.file.service.filesharing.core.exceptions.GlobalExceptionHandler;
import org.example.filesharing.repositories.AdminRoleRepo;
import org.example.filesharing.repositories.UserAccessTokenRepo;
import org.example.filesharing.services.AdminPermissionResolver;
import org.example.filesharing.services.JwtService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.servlet.http.Cookie;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

// CSRF double-submit: chi request mang cookie xac thuc moi bi kiem
@WebMvcTest(controllers = CsrfFilterTest.StubController.class)
@Import({SecurityConfig.class, CsrfFilterTest.StubController.class, GlobalExceptionHandler.class,
        AdminPermissionResolver.class})
class CsrfFilterTest {

    @RestController
    static class StubController {
        @PostMapping("/api/auth/x")
        String auth() {
            return "ok";
        }

        @PostMapping("/api/public/proof/x")
        String publicApi() {
            return "ok";
        }
    }

    @Autowired
    MockMvc mvc;
    @MockBean
    JwtService jwtService;
    @MockBean
    UserDetailsService userDetailsService;
    @MockBean
    AdminRoleRepo adminRoleRepo;
    @MockBean
    UserAccessTokenRepo userAccessTokenRepo;
    @MockBean
    AuthCookies authCookies;

    private void assertCsrfBi403(MockHttpServletResponse res) throws Exception {
        assertEquals(403, res.getStatus());
        assertEquals("invalid", res.getHeader("X-CSRF-Error"));
        assertTrue(res.getContentAsString().contains("\"code\":\"5208\""), res.getContentAsString());
    }

    @Test
    void cookieAccessThieuHeader_403() throws Exception {
        assertCsrfBi403(mvc.perform(post("/api/auth/x").cookie(new Cookie(AuthCookies.ACCESS_COOKIE, "a")))
                .andReturn().getResponse());
    }

    @Test
    void cookieRefreshHeaderSai_403() throws Exception {
        assertCsrfBi403(mvc.perform(post("/api/auth/x").cookie(new Cookie(AuthCookies.REFRESH_COOKIE, "r"))
                        .cookie(new Cookie("FS-XSRF-TOKEN", "abc")).header("X-XSRF-TOKEN", "sai"))
                .andReturn().getResponse());
    }

    @Test
    void bearerOnly_qua() throws Exception {
        // token khong hop le -> an danh, van phai qua tang CSRF (permitAll)
        org.mockito.Mockito.when(jwtService.parse("t")).thenThrow(new io.jsonwebtoken.MalformedJwtException("x"));
        var res = mvc.perform(post("/api/auth/x").header("Authorization", "Bearer t")).andReturn().getResponse();
        assertEquals(200, res.getStatus());
        assertNull(res.getHeader("X-CSRF-Error"));
    }

    @Test
    void khongCookie_qua() throws Exception {
        assertEquals(200, mvc.perform(post("/api/auth/x")).andReturn().getResponse().getStatus());
    }

    @Test
    void publicApiCoCookie_qua() throws Exception {
        var res = mvc.perform(post("/api/public/proof/x").cookie(new Cookie(AuthCookies.ACCESS_COOKIE, "a")))
                .andReturn().getResponse();
        assertEquals(200, res.getStatus());
        assertNull(res.getHeader("X-CSRF-Error"));
    }
}
