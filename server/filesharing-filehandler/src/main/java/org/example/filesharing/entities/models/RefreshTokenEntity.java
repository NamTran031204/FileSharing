package org.example.filesharing.entities.models;

import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Moi dong la mot refresh token con hieu luc. _id la SHA-256 hex cua token, khong luu token goc.
 * Dung roi (rotation) hoac thu hoi thi xoa dong.
 */
@Document(collection = "refresh_tokens")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class RefreshTokenEntity {
    @Id
    private String id;

    private String userId;

    // jti cua access token cung cap
    private String jti;

    private Instant expiresAt;

    private Instant createdAt;

    @Override
    public String toString() {
        // khong in id (hash) ra log
        return "RefreshTokenEntity(userId=" + userId + ")";
    }
}
