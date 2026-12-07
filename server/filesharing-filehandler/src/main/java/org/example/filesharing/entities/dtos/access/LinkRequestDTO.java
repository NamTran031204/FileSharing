package org.example.filesharing.entities.dtos.access;

import com.file.service.filesharing.core.enums.ShareTokenTime;
import lombok.Data;

/** Cau hinh day du cua link folder (PUT thay toan bo), tru expiry: null = giu han hien tai. */
@Data
public class LinkRequestDTO {
    // false hoac null = tat link
    private Boolean enabled;
    // VIEWER, COMMENTER hoac null (chi dung cho proof)
    private String role;
    // khong con tac dung, quyen tai theo viewersCanDownload; giu de client cu khong loi
    @Deprecated
    private Boolean allowDownload;
    private Boolean allowProofSelection;
    private ShareTokenTime expiry;
    // han rieng cua link chon anh: null = giu han hien tai
    private ShareTokenTime proofExpiry;
    // true = doi token link chon anh, khong dong vao link xem
    private Boolean regenerateProof;
    // true = doi token, nguoi da vao qua link cu mat quyen
    private Boolean regenerate;
}
