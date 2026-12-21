package com.file.service.filesharing.core.logging;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

@Data
@ConfigurationProperties("filesharing.log-kpi")
public class KpiProperties {
    private boolean enabled = true;
    private String topic = "log_kpi_topic";
    private String dlqTopic = "log_kpi_topic.dlq";
    private int maxBodyBytes = 8192;
    private int maxExceptionLen = 16000;
    private List<String> maskHeaders = new ArrayList<>(List.of("authorization", "cookie", "set-cookie"));
    private List<String> maskBodyFields = new ArrayList<>(List.of("password", "oldPassword", "newPassword",
            "confirmPassword", "token", "accessToken", "refreshToken", "secret", "smtpPassword", "otp"));
    private List<String> maskQueryParams = new ArrayList<>(List.of("token", "code", "X-Amz-Signature",
            "X-Amz-Credential", "X-Amz-Security-Token"));
    private List<String> excludePaths = new ArrayList<>();
    private int queueSize = 1000;
    private Duration ttl = Duration.ofDays(30);
}
