package org.example.filesharing.configurations;

import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingKey;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.example.filesharing.services.AuthSessionService.IssuedSession;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import java.time.Duration;

/** Doc/ghi/xoa cookie phien. Sai path la trinh duyet khong xoa duoc, nen clear dung cung path voi write. */
@Component
public class AuthCookies {

    public static final String ACCESS_COOKIE = "fs_access_token";
    public static final String REFRESH_COOKIE = "fs_refresh_token";
    public static final String ACCESS_PATH = "/api";
    public static final String REFRESH_PATH = "/api/auth";

    private final RuntimeSettings settings;
    private final boolean secure;
    private final String sameSite;

    public AuthCookies(RuntimeSettings settings,
                       @Value("${application.security.cookie.secure:false}") boolean secure,
                       @Value("${application.security.cookie.same-site:Lax}") String sameSite) {
        this.settings = settings;
        this.secure = secure;
        this.sameSite = sameSite;
    }

    public void write(HttpServletResponse res, IssuedSession s) {
        Duration ttl = settings.duration(SettingKey.AUTH_JWT_REFRESH_TTL);
        add(res, build(ACCESS_COOKIE, s.accessToken(), ACCESS_PATH, ttl));
        if (s.refreshToken() == null) {
            // tranh cookie refresh cu con sot
            add(res, build(REFRESH_COOKIE, "", REFRESH_PATH, Duration.ZERO));
        } else {
            add(res, build(REFRESH_COOKIE, s.refreshToken(), REFRESH_PATH, ttl));
        }
    }

    public void clear(HttpServletResponse res) {
        add(res, build(ACCESS_COOKIE, "", ACCESS_PATH, Duration.ZERO));
        add(res, build(REFRESH_COOKIE, "", REFRESH_PATH, Duration.ZERO));
    }

    public String readAccess(HttpServletRequest req) {
        return read(req, ACCESS_COOKIE);
    }

    public String readRefresh(HttpServletRequest req) {
        return read(req, REFRESH_COOKIE);
    }

    private static String read(HttpServletRequest req, String name) {
        Cookie[] cookies = req.getCookies();
        if (cookies == null) return null;
        for (Cookie c : cookies) {
            if (name.equals(c.getName()) && c.getValue() != null && !c.getValue().isBlank()) return c.getValue();
        }
        return null;
    }

    private ResponseCookie build(String name, String value, String path, Duration maxAge) {
        return ResponseCookie.from(name, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite(sameSite)
                .path(path)
                .maxAge(maxAge)
                .build();
    }

    private static void add(HttpServletResponse res, ResponseCookie c) {
        res.addHeader(HttpHeaders.SET_COOKIE, c.toString());
    }
}
