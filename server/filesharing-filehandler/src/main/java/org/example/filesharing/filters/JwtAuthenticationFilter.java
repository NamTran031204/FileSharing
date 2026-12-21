package org.example.filesharing.filters;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import com.file.service.filesharing.core.logging.LogContext;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.example.filesharing.configurations.AuthCookies;
import org.example.filesharing.entities.models.UserAccessTokenEntity;
import org.example.filesharing.entities.models.UserEntity;
import org.example.filesharing.enums.AccessTokenStatus;
import org.example.filesharing.repositories.UserAccessTokenRepo;
import org.example.filesharing.services.AdminPermissionResolver;
import org.example.filesharing.services.JwtService;
import org.example.filesharing.utils.SecurityResponseWriter;
import org.springframework.dao.DataAccessException;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Date;
import java.util.HashSet;
import java.util.Objects;
import java.util.Set;

@Component
@RequiredArgsConstructor
@Slf4j
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final UserDetailsService userDetailsService;
    private final AdminPermissionResolver adminPermissionResolver;
    private final UserAccessTokenRepo userAccessTokenRepo;
    private final AuthCookies authCookies;
    private final ObjectMapper objectMapper;

    // refresh/logout tu doc cookie hoac Bearer, khong can SecurityContext; bo qua de Mongo loi khong chan logout (D17)
    @Override
    protected boolean shouldNotFilter(@NonNull HttpServletRequest request) {
        if (!"POST".equals(request.getMethod())) return false;
        String uri = request.getRequestURI();
        return "/api/auth/logout".equals(uri) || "/api/auth/refresh-token".equals(uri);
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain
    ) throws ServletException, IOException {

        // Bearer truoc, cookie sau
        String token = bearer(request);
        if (token == null) token = authCookies.readAccess(request);
        if (token == null || SecurityContextHolder.getContext().getAuthentication() != null) {
            filterChain.doFilter(request, response);
            return;
        }

        // token rac/het han/phien thu hoi/user khong ton tai -> di tiep an danh, entry point tra 401
        try {
            Claims c = jwtService.parse(token);
            String jti = c.getId();
            if (jti == null) {
                // token cu khong co jti (vd refresh JWT cu)
                filterChain.doFilter(request, response);
                return;
            }
            // tra phien truoc, user sau: phien da thu hoi bi loai ma khong ton lan doc user
            UserAccessTokenEntity s = userAccessTokenRepo.findByTokenId(jti).orElse(null);
            if (s == null || s.getStatus() != AccessTokenStatus.ACTIVE) {
                filterChain.doFilter(request, response);
                return;
            }
            var userDetails = userDetailsService.loadUserByUsername(c.getSubject());
            if (!(userDetails instanceof UserEntity u) || !u.isEnabled()
                    || !Objects.equals(u.getUserId(), s.getUserId()) || isRevoked(c.getIssuedAt(), u)) {
                filterChain.doFilter(request, response);
                return;
            }

            // authorities = ten role + quyen quan tri hieu luc, doc lai DB moi request (khong cache)
            Set<GrantedAuthority> authorities = new HashSet<>(u.getAuthorities());
            adminPermissionResolver.effective(u).forEach(p -> authorities.add(new SimpleGrantedAuthority(p)));
            UsernamePasswordAuthenticationToken authToken =
                    new UsernamePasswordAuthenticationToken(u, null, authorities);
            authToken.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
            SecurityContextHolder.getContext().setAuthentication(authToken);
            // SecurityContext bi xoa truoc khi filter KPI ngoai cung ket thuc nen luu user vao request attribute va MDC
            request.setAttribute(LogContext.ATTR_USER_ID, u.getUserId());
            request.setAttribute(LogContext.ATTR_USER_NAME, u.getEmail());
            MDC.put(LogContext.MDC_USER_ID, u.getUserId());
        } catch (JwtException | IllegalArgumentException | UsernameNotFoundException e) {
            SecurityContextHolder.clearContext();
        } catch (DataAccessException e) {
            // loi ha tang khong phai het phien: 500 de client khong dang xuat (D16)
            log.error("Tra phien loi: {}", e.getClass().getSimpleName());
            SecurityContextHolder.clearContext();
            SecurityResponseWriter.write(request, response, objectMapper, 500, ErrorCode.MONGO_ERROR);
            return;
        }

        filterChain.doFilter(request, response);
    }

    private static String bearer(HttpServletRequest request) {
        String h = request.getHeader("Authorization");
        return (h != null && h.startsWith("Bearer ")) ? h.substring(7) : null;
    }

    // iat cat ve giay nho hon moc thu hoi, thieu iat ma co moc thi tu choi
    private boolean isRevoked(Date iat, UserEntity user) {
        if (user.getSessionsValidAfter() == null) {
            return false;
        }
        if (iat == null) return true;
        Instant issuedAt = Instant.ofEpochSecond(iat.getTime() / 1000);
        return issuedAt.isBefore(user.getSessionsValidAfter().truncatedTo(ChronoUnit.SECONDS));
    }
}
