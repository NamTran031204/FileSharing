package org.example.filesharing.entities.dtos.admin;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

// password chi ghi: rong hoac null = giu nguyen mat khau dang co
@Data
@NoArgsConstructor
@AllArgsConstructor
public class AdminSmtpUpdateDto {
    private Boolean enabled;
    private String host;
    private Integer port;
    private String security;
    private String username;
    private String password;
    private String fromAddress;
    private String fromDisplayName;
    private Integer rateLimitPerSecond;
}
