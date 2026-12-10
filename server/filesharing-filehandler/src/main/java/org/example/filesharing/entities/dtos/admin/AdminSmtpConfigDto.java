package org.example.filesharing.entities.dtos.admin;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

// cau hinh SMTP hieu luc cho man quan tri; khong bao gio co truong mat khau
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AdminSmtpConfigDto {
    private Boolean enabled;
    private String host;
    private Integer port;
    private String security;
    private String username;
    private boolean hasPassword;
    private boolean passwordUnreadable;
    private String fromAddress;
    private String fromDisplayName;
    private Integer rateLimitPerSecond;
}
