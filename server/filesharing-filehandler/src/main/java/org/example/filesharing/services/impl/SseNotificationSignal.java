package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import org.example.filesharing.services.NotificationSignal;
import org.example.filesharing.services.SseService;
import org.springframework.stereotype.Service;

import java.util.Map;

@Service
@RequiredArgsConstructor
public class SseNotificationSignal implements NotificationSignal {

    private final SseService sseService;

    @Override
    public void publish(String userId, String notificationId, NotificationType type) {
        // chi id + loai; noi dung lay qua API co kiem chu so huu
        sseService.sendToUser(userId, "notification", Map.of("notificationId", notificationId, "type", type.name()));
    }

    @Override
    public void sync(String userId) {
        sseService.sendToUser(userId, "sync", "{}");
    }
}
