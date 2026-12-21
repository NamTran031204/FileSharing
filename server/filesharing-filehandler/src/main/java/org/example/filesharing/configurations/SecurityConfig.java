package org.example.filesharing.configurations;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import lombok.RequiredArgsConstructor;
import org.example.filesharing.utils.SecurityResponseWriter;
import com.file.service.filesharing.core.enums.auth.UserGrantedRole;
import org.example.filesharing.filters.JwtAuthenticationFilter;
import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingKey;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfException;
import org.springframework.security.web.csrf.CsrfToken;
import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.XorCsrfTokenRequestAttributeHandler;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.context.annotation.Bean;
import org.springframework.http.HttpMethod;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.AuthenticationProvider;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

@Configuration
@EnableWebSecurity
@EnableMethodSecurity
@RequiredArgsConstructor
public class SecurityConfig {

    private final JwtAuthenticationFilter jwtAuthFilter;
    private final UserDetailsService userDetailsService;
    // ObjectProvider de context test khong co RuntimeSettings van dung duoc, mac dinh localhost:5173
    private final ObjectProvider<RuntimeSettings> runtimeSettings;
    private final ObjectMapper objectMapper;
    @Value("${application.security.cookie.secure:false}")
    private boolean cookieSecure;
    @Value("${application.security.cookie.same-site:Lax}")
    private String cookieSameSite;

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
        http
                .cors(cors -> cors.configurationSource(corsConfigurationSource()))
                // double-submit cookie: chi kiem khi request mang cookie xac thuc (Bearer-only va /api/public/** qua)
                .csrf(csrf -> csrf
                        .csrfTokenRepository(csrfCookieRepo())
                        .csrfTokenRequestHandler(new XorCsrfTokenRequestAttributeHandler())
                        .requireCsrfProtectionMatcher(this::needsCsrf))

                .authorizeHttpRequests(auth -> auth
                        .requestMatchers(
                                "/api/auth/**"
                        ).permitAll()
                        // proof link cho khach khong tai khoan, tu kiem token trong service
                        .requestMatchers("/api/public/**").permitAll()

                        // cong phia: da dang nhap va khong co ROLE_USER; tung hanh dong do @PreAuthorize
                        .requestMatchers("/api/admin/**").access((authentication, ctx) -> {
                            Authentication a = authentication.get();
                            boolean adminSide = a != null && a.isAuthenticated()
                                    && !(a instanceof AnonymousAuthenticationToken)
                                    && a.getAuthorities().stream()
                                    .noneMatch(g -> UserGrantedRole.ROLE_USER.name().equals(g.getAuthority()));
                            return new AuthorizationDecision(adminSide);
                        })
                        .requestMatchers(
                                "/v3/api-docs/**",
                                "/swagger-ui/**",
                                "/swagger-ui.html",
                                "/swagger-resources/**",
                                "/webjars/**"
                        ).permitAll()
                        .dispatcherTypeMatchers(DispatcherType.ASYNC).permitAll()
                        // API ban than cua tai khoan phia quan tri (TK 5.5): tai khoan do chi duoc doc/sua chinh minh
                        .requestMatchers(HttpMethod.GET, "/api/users").authenticated()
                        .requestMatchers(HttpMethod.PUT, "/api/users/*").authenticated()
                        .anyRequest().hasAuthority(UserGrantedRole.ROLE_USER.name())
                )

                // chua xac thuc -> 401, da xac thuc thieu quyen -> 403 (envelope CommonResponse)
                .exceptionHandling(e -> e
                        .authenticationEntryPoint((req, res, ex) ->
                                SecurityResponseWriter.write(req, res, objectMapper, 401, ErrorCode.UNAUTHORIZED))
                        .accessDeniedHandler((req, res, ex) -> {
                            // chi nhan biet loi CSRF qua header nay, 403 con co nguyen nhan khac
                            if (ex instanceof CsrfException) {
                                res.setHeader("X-CSRF-Error", "invalid");
                                SecurityResponseWriter.write(req, res, objectMapper, 403, ErrorCode.CSRF_INVALID);
                            } else {
                                SecurityResponseWriter.write(req, res, objectMapper, 403, ErrorCode.FORBIDDEN);
                            }
                        }))

                .sessionManagement(session ->
                        session.sessionCreationPolicy(SessionCreationPolicy.STATELESS)
                )

                .authenticationProvider(authenticationProvider())

                .addFilterBefore(jwtAuthFilter, UsernamePasswordAuthenticationFilter.class);

        return http.build();
    }

    private static final RequestMatcher PUBLIC_API =
            PathPatternRequestMatcher.withDefaults().matcher("/api/public/**");

    private boolean needsCsrf(HttpServletRequest r) {
        return !Set.of("GET", "HEAD", "OPTIONS", "TRACE").contains(r.getMethod())
                && !PUBLIC_API.matches(r)
                && hasAuthCookie(r);
    }

    private static boolean hasAuthCookie(HttpServletRequest r) {
        Cookie[] cookies = r.getCookies();
        if (cookies == null) return false;
        for (Cookie c : cookies) {
            if (AuthCookies.ACCESS_COOKIE.equals(c.getName()) || AuthCookies.REFRESH_COOKIE.equals(c.getName())) {
                return true;
            }
        }
        return false;
    }

    // R1: CsrfAuthenticationStrategy (qua SessionManagementFilter) goi saveToken(null) sau request da xac thuc
    // -> cookie CSRF bi xoa va doi token; bo qua lenh xoa de token on dinh (GP D18)
    private record StableCsrfTokenRepository(CookieCsrfTokenRepository delegate) implements CsrfTokenRepository {
        @Override
        public CsrfToken generateToken(HttpServletRequest request) {
            return delegate.generateToken(request);
        }

        @Override
        public void saveToken(CsrfToken token, HttpServletRequest request, HttpServletResponse response) {
            if (token != null) delegate.saveToken(token, request, response);
        }

        @Override
        public CsrfToken loadToken(HttpServletRequest request) {
            return delegate.loadToken(request);
        }
    }

    private CsrfTokenRepository csrfCookieRepo() {
        CookieCsrfTokenRepository repo = CookieCsrfTokenRepository.withHttpOnlyFalse();
        repo.setCookieName("FS-XSRF-TOKEN");
        repo.setHeaderName("X-XSRF-TOKEN");
        repo.setCookieCustomizer(c -> c.httpOnly(false).secure(cookieSecure).sameSite(cookieSameSite));
        return new StableCsrfTokenRepository(repo);
    }

    @Bean
    public AuthenticationProvider authenticationProvider() {
        DaoAuthenticationProvider authProvider = new DaoAuthenticationProvider();
        authProvider.setUserDetailsService(userDetailsService);
        authProvider.setPasswordEncoder(passwordEncoder());
        return authProvider;
    }

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration config)
            throws Exception {
        return config.getAuthenticationManager();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        return new BCryptPasswordEncoder();
    }

    @Bean
    public CorsConfigurationSource corsConfigurationSource() {
        UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource() {
            // dung lai viec khop duong dan /api/**, nhung origin doc tu setting moi request
            @Override
            public CorsConfiguration getCorsConfiguration(HttpServletRequest request) {
                return super.getCorsConfiguration(request) == null ? null : buildCorsConfiguration();
            }
        };
        source.registerCorsConfiguration("/api/**", buildCorsConfiguration());
        return source;
    }

    private CorsConfiguration buildCorsConfiguration() {
        CorsConfiguration configuration = new CorsConfiguration();

        RuntimeSettings rs = runtimeSettings.getIfAvailable();
        configuration.setAllowedOrigins(rs == null
                ? List.of("http://localhost:5173")
                : rs.list(SettingKey.SECURITY_CORS_ALLOWED_ORIGINS));

        configuration.setAllowedMethods(Arrays.asList(
                "GET", "POST", "PUT", "DELETE", "PATCH", "OPTIONS", "HEAD"
        ));

        configuration.setAllowedHeaders(Arrays.asList(
                "Authorization",
                "Content-Type",
                "Accept",
                "Origin",
                "X-Requested-With",
                "X-Guest-Key",
                "X-XSRF-TOKEN"
        ));

        configuration.setExposedHeaders(Arrays.asList(
                "Authorization",
                "Content-Disposition",
                "X-CSRF-Error"
        ));

        configuration.setAllowCredentials(true);

        configuration.setMaxAge(3600L);
        return configuration;
    }
}
