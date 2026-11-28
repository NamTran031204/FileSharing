package org.example.filesharing.entities.models;

import com.file.service.filesharing.core.enums.auth.AuthProvider;
import lombok.*;
import org.example.filesharing.enums.AccessTokenStatus;
import org.example.filesharing.enums.RevokeReason;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Moi dong la mot access token da phat. Do he thong ghi, TTL tu xoa nen khong extend EntityAuditBase.
 * Index (uk_uat_token_id, idx_uat_ttl) tao o MongoIndexBootstrapConfig.
 */
@Document(collection = "user_access_tokens")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class UserAccessTokenEntity {
    @Id
    private String id;

    private String userId;

    // jti cua access token, unique
    private String tokenId;

    private AuthProvider provider;

    private Instant expiresAt;

    @Builder.Default
    private AccessTokenStatus status = AccessTokenStatus.ACTIVE;

    private RevokeReason revokeReason;

    private Instant revokedAt;

    private String ipAddress;

    private String userAgent;

    private Instant createdAt;
}
