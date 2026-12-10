package org.example.filesharing.entities.dtos.admin;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

// gia tri dang nhap trong form (chua luu); password rong = dung mat khau hieu luc da luu
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminSmtpTestDto {
    private String host;
    private Integer port;
    private String security;
    private String username;
    private String password;
    private String fromAddress;
    private String fromDisplayName;
    private String toEmail;
}
