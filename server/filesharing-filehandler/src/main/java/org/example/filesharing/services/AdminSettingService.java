package org.example.filesharing.services;

import org.example.filesharing.entities.dtos.admin.AdminMailTestResultDto;
import org.example.filesharing.entities.dtos.admin.AdminSettingGroupDto;
import org.example.filesharing.entities.dtos.admin.AdminSettingItemDto;
import org.example.filesharing.entities.dtos.admin.AdminSettingUpdateRequestDto;
import org.example.filesharing.entities.dtos.admin.AdminSmtpConfigDto;
import org.example.filesharing.entities.dtos.admin.AdminSmtpTestDto;
import org.example.filesharing.entities.dtos.admin.AdminSmtpUpdateDto;

import java.util.List;

public interface AdminSettingService {

    List<AdminSettingGroupDto> getAll();

    /** requestOrigin: header Origin cua chinh request, dung cho guard CORS */
    List<AdminSettingItemDto> updateGroup(String group, AdminSettingUpdateRequestDto request, String requestOrigin);

    AdminSettingItemDto reset(String key, String requestOrigin);

    /** cau hinh SMTP hieu luc, khong chua mat khau */
    AdminSmtpConfigDto getSmtp();

    /** kiem tra toan bo roi moi ghi 9 khoa; loi thi khong ghi khoa nao */
    AdminSmtpConfigDto updateSmtp(AdminSmtpUpdateDto request);

    /** gui thu bang gia tri dang nhap, khong ghi DB; loi SMTP tra ok=false chu khong nem */
    AdminMailTestResultDto testSmtp(AdminSmtpTestDto request);
}
