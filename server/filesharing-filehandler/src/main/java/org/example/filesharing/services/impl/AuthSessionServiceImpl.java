package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.enums.auth.AuthProvider;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.UserBusinessException;
import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingKey;
import io.jsonwebtoken.Claims;
import jakarta.servlet.http.HttpServletRequest;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.filesharing.entities.models.RefreshTokenEntity;
import org.example.filesharing.entities.models.UserAccessTokenEntity;
import org.example.filesharing.entities.models.UserEntity;
import org.example.filesharing.enums.AccessTokenStatus;
import org.example.filesharing.enums.RevokeReason;
import org.example.filesharing.repositories.RefreshTokenRepo;
import org.example.filesharing.repositories.UserAccessTokenRepo;
import org.example.filesharing.repositories.UserRepo;
import org.example.filesharing.services.AuthSessionService;
import org.example.filesharing.services.JwtService;
import org.springframework.dao.DataAccessException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class AuthSessionServiceImpl implements AuthSessionService {

    private static final int MAX_UA = 500;
    private static final int MAX_IP = 50;

    private final JwtService jwtService;
    private final UserAccessTokenRepo userAccessTokenRepo;
    private final RefreshTokenRepo refreshTokenRepo;
    private final UserRepo userRepo;
    private final MongoTemplate mongoTemplate;
    private final RuntimeSettings settings;

    @Override
    public IssuedSession issue(UserEntity user, AuthProvider provider, String providerId, HttpServletRequest req) {
        JwtService.AccessToken access = jwtService.issueAccessToken(user, provider, providerId);
        Instant now = Instant.now();
        try {
            userAccessTokenRepo.insert(UserAccessTokenEntity.builder()
                    .userId(user.getUserId())
                    .tokenId(access.jti())
                    .provider(provider)
                    .expiresAt(access.expiresAt())
                    .status(AccessTokenStatus.ACTIVE)
                    .ipAddress(clientIp(req))
                    .userAgent(cut(req == null ? null : req.getHeader("User-Agent"), MAX_UA))
                    .createdAt(now)
                    .build());
        } catch (DataAccessException e) {
            // dang nhap that bai, controller chua dat cookie
            log.error("Ghi user_access_tokens loi, userId={}", user.getUserId());
            throw new UserBusinessException(ErrorCode.MONGO_ERROR);
        }

        String raw = jwtService.newRefreshToken();
        try {
            refreshTokenRepo.insert(RefreshTokenEntity.builder()
                    .id(JwtService.sha256Hex(raw))
                    .userId(user.getUserId())
                    .jti(access.jti())
                    .expiresAt(now.plus(settings.duration(SettingKey.AUTH_JWT_REFRESH_TTL)))
                    .createdAt(now)
                    .build());
        } catch (DataAccessException e) {
            log.warn("Ghi refresh token loi, phien chi co access token, userId={}", user.getUserId());
            raw = null;
        }
        return new IssuedSession(access.value(), raw);
    }

    @Override
    public Optional<IssuedSession> refresh(String accessRaw, String refreshRaw, HttpServletRequest req) {
        if (accessRaw == null || refreshRaw == null) return Optional.empty();
        Claims claims;
        try {
            claims = jwtService.parseIgnoringExpiry(accessRaw);
        } catch (RuntimeException e) {
            return Optional.empty();
        }
        String jti = claims.getId();
        if (jti == null) return Optional.empty();

        // findAndRemove la findOneAndDelete nguyen tu: chi 1 request lay duoc, cap sai thi khong xoa gi
        RefreshTokenEntity rec;
        try {
            rec = mongoTemplate.findAndRemove(
                    Query.query(Criteria.where("_id").is(JwtService.sha256Hex(refreshRaw))
                            .and("jti").is(jti)
                            .and("expiresAt").gt(Instant.now())),
                    RefreshTokenEntity.class);
        } catch (DataAccessException e) {
            // loi ha tang khong phai het phien: 500 de client khong dang xuat oan (D16)
            log.error("Refresh: findAndRemove refresh_tokens loi");
            throw new UserBusinessException(ErrorCode.MONGO_ERROR);
        }
        if (rec == null) return Optional.empty();

        UserAccessTokenEntity session = userAccessTokenRepo.findByTokenId(rec.getJti()).orElse(null);
        if (session == null || session.getStatus() != AccessTokenStatus.ACTIVE) return Optional.empty();

        UserEntity user = userRepo.findById(rec.getUserId()).orElse(null);
        if (user == null || !user.isEnabled()) return Optional.empty();

        Instant validAfter = user.getSessionsValidAfter();
        if (validAfter != null && rec.getCreatedAt() != null
                && rec.getCreatedAt().truncatedTo(ChronoUnit.SECONDS).isBefore(validAfter.truncatedTo(ChronoUnit.SECONDS))) {
            return Optional.empty();
        }

        AuthProvider provider = parseProvider(claims.get("provider", String.class));
        String providerId = claims.get("providerId", String.class);
        return Optional.of(issue(user, provider, providerId, req));
    }

    @Override
    public void logout(String accessRaw, String refreshRaw) {
        try {
            String jtiA = null;
            if (accessRaw != null) {
                try {
                    jtiA = jwtService.parseIgnoringExpiry(accessRaw).getId();
                } catch (RuntimeException e) {
                    // chu ky sai hoac token rac: bo qua, khong thu hoi
                }
            }
            String jtiR = null;
            if (refreshRaw != null) {
                RefreshTokenEntity rec = mongoTemplate.findAndRemove(
                        Query.query(Criteria.where("_id").is(JwtService.sha256Hex(refreshRaw))),
                        RefreshTokenEntity.class);
                if (rec != null) jtiR = rec.getJti();
            }
            // thu hoi access truoc, xoa refresh sau
            revokeAndDrop(jtiA);
            if (jtiR != null && !jtiR.equals(jtiA)) revokeAndDrop(jtiR);
        } catch (RuntimeException e) {
            log.error("Logout loi: {}", e.getClass().getSimpleName());
        }
    }

    private void revokeAndDrop(String jti) {
        if (jti == null) return;
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("tokenId").is(jti).and("status").is(AccessTokenStatus.ACTIVE)),
                new Update().set("status", AccessTokenStatus.REVOKED)
                        .set("revokeReason", RevokeReason.USER_SIGN_OUT)
                        .set("revokedAt", Instant.now()),
                UserAccessTokenEntity.class);
        refreshTokenRepo.deleteByJti(jti);
    }

    private static AuthProvider parseProvider(String s) {
        try {
            return s == null ? AuthProvider.LOCAL : AuthProvider.valueOf(s);
        } catch (IllegalArgumentException e) {
            return AuthProvider.LOCAL;
        }
    }

    // phan tu dau cua X-Forwarded-For, khong co thi remoteAddr; chi de tra cuu
    private static String clientIp(HttpServletRequest req) {
        if (req == null) return null;
        String xff = req.getHeader("X-Forwarded-For");
        String ip = (xff != null && !xff.isBlank()) ? xff.split(",")[0].trim() : req.getRemoteAddr();
        return cut(ip, MAX_IP);
    }

    private static String cut(String s, int max) {
        return s == null || s.length() <= max ? s : s.substring(0, max);
    }
}
