package com.file.service.filesharing.core.entity.models;

import com.file.service.filesharing.core.enums.EmailDeliveryResult;
import lombok.*;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * Lich su gui email, mot document moi dedupKey. Ten truong theo bang wifi system_notification_deliveries.
 * notificationId, userId de null (message email chua co hai gia tri nay). Ket qua SUCCESS khong bi ghi de.
 * toEmail la du lieu ca nhan: chi nam o day, TTL 30 ngay tren sentAt, khong duoc dua vao log hay errorMessage.
 */
@Document(collection = "notification_deliveries")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class NotificationDeliveryEntity {
    @Id
    private String id;

    private String notificationId;
    private String userId;
    private String eventType;
    private String channel;
    private EmailDeliveryResult result;
    /** name() cua EmailDeliveryReason, null khi SUCCESS */
    private String errorMessage;
    private String dedupKey;
    private Instant sentAt;
    private String toEmail;
}
