package org.example.filesharing.entities.dtos.access;

import com.file.service.filesharing.core.enums.access.AccessRole;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** Duong duy nhat tra token link, chi cho nguoi co MANAGE_ACCESS. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class LinkSettingsDTO {
    private boolean enabled;
    private String token;
    private AccessRole role;
    // khong con tac dung, tra gia tri da luu de tuong thich
    @Deprecated
    private Boolean allowDownload;
    private Boolean allowProofSelection;
    private Instant expiresAt;
    // link chon anh: token chi tra cho nguoi co MANAGE_ACCESS, han rieng
    private String proofToken;
    private Instant proofExpiresAt;
}
