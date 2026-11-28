package org.example.filesharing.services;

import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingKey;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.ExpiredJwtException;
import org.example.filesharing.entities.models.UserEntity;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.HexFormat;
import java.util.UUID;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.io.Decoders;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import com.file.service.filesharing.core.enums.auth.AuthProvider;

import javax.crypto.SecretKey;
import java.util.Date;

@Service
public class JwtService {

    @Value("${application.security.jwt.secret-key}")
    private String secretKey;

    // ttl doc luc cap token (LIVE), khong cache trong field
    private final RuntimeSettings settings;

    public JwtService(RuntimeSettings settings) {
        this.settings = settings;
    }

    private static final SecureRandom RANDOM = new SecureRandom();

    public record AccessToken(String value, String jti, Instant expiresAt) {}

    /** Cap access token co jti; sub = email, provider/providerId trong claim. */
    public AccessToken issueAccessToken(UserEntity user, AuthProvider provider, String providerId) {
        Instant now = Instant.now();
        Instant exp = now.plus(settings.duration(SettingKey.AUTH_JWT_ACCESS_TTL));
        String jti = UUID.randomUUID().toString();
        var b = Jwts.builder()
                .id(jti)
                .subject(user.getUsername())
                .claim("provider", provider.name())
                .issuedAt(Date.from(now))
                .expiration(Date.from(exp));
        if (providerId != null) b.claim("providerId", providerId);
        String value = b.signWith(getSignInKey(), Jwts.SIG.HS256).compact();
        return new AccessToken(value, jti, exp);
    }

    /** Kiem chu ky va han, sai thi nem JwtException. */
    public Claims parse(String token) {
        return extractAllClaims(token);
    }

    /** Nhu parse nhung token het han van tra claims; JJWT kiem chu ky truoc han nen claims da dung chu ky. */
    public Claims parseIgnoringExpiry(String token) {
        try {
            return extractAllClaims(token);
        } catch (ExpiredJwtException e) {
            return e.getClaims();
        }
    }

    /** Refresh token duc: 32 byte ngau nhien, base64url khong padding. */
    public String newRefreshToken() {
        byte[] b = new byte[32];
        RANDOM.nextBytes(b);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(b);
    }

    public static String sha256Hex(String s) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(s.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSignInKey()) // Xác minh chữ ký
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    private SecretKey getSignInKey() {
        byte[] keyBytes = Decoders.BASE64.decode(secretKey);
        return Keys.hmacShaKeyFor(keyBytes);
    }
}
