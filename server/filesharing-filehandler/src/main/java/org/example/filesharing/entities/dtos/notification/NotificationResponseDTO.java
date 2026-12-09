package org.example.filesharing.entities.dtos.notification;

import com.file.service.filesharing.core.enums.NotificationType;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class NotificationResponseDTO {
    private String notificationId;
    private NotificationType type;
    private String title;
    private String message;
    private String link;
    private Boolean isRead;
    private Instant readAt;
    private Instant createdAt;
    private String actorName;
}
