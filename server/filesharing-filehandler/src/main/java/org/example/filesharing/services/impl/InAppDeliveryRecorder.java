package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.NotificationDeliveryEntity;
import com.file.service.filesharing.core.enums.EmailDeliveryResult;
import com.file.service.filesharing.core.enums.InAppDeliveryReason;
import com.file.service.filesharing.core.enums.NotificationType;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.UUID;

/**
 * Ghi lich su kenh IN_APP vao notification_deliveries (dung chung voi kenh EMAIL cua filesharing-notification).
 * Cung quy tac voi EmailDeliveryRecorder: mot document moi dedupKey, SUCCESS khong bi ghi de, loi ghi chi log.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class InAppDeliveryRecorder {

    public static final String CHANNEL_IN_APP = "IN_APP";

    private final MongoTemplate mongo;

    public void record(String notificationId, String userId, NotificationType type, EmailDeliveryResult result,
                       InAppDeliveryReason reason) {
        String dedupKey = CHANNEL_IN_APP + ":" + notificationId + ":" + userId;
        try {
            write(dedupKey, notificationId, userId, type, result, reason);
        } catch (DuplicateKeyException e) {
            // hai tien trinh cung chen: chay lai mot lan, lan nay document da co nen vao nhanh cap nhat
            try {
                write(dedupKey, notificationId, userId, type, result, reason);
            } catch (RuntimeException retryError) {
                logWriteFailed(dedupKey, retryError);
            }
        } catch (RuntimeException e) {
            logWriteFailed(dedupKey, e);
        }
    }

    private void write(String dedupKey, String notificationId, String userId, NotificationType type,
                       EmailDeliveryResult result, InAppDeliveryReason reason) {
        Query byKey = Query.query(Criteria.where("dedupKey").is(dedupKey));
        NotificationDeliveryEntity existing = mongo.findOne(byKey, NotificationDeliveryEntity.class);
        String errorMessage = reason == null ? null : reason.name();
        if (existing == null) {
            mongo.insert(NotificationDeliveryEntity.builder()
                    .id(UUID.randomUUID().toString())
                    .notificationId(notificationId)
                    .userId(userId)
                    .eventType(type == null ? null : type.name())
                    .channel(CHANNEL_IN_APP)
                    .result(result)
                    .errorMessage(errorMessage)
                    .dedupKey(dedupKey)
                    .sentAt(Instant.now())
                    .build());
            return;
        }
        if (existing.getResult() == EmailDeliveryResult.SUCCESS) {
            return;
        }
        mongo.updateFirst(byKey, new Update()
                .set("result", result)
                .set("errorMessage", errorMessage)
                .set("sentAt", Instant.now()), NotificationDeliveryEntity.class);
    }

    private void logWriteFailed(String dedupKey, RuntimeException e) {
        log.warn("in-app delivery history write failed dedupKey={} errorType={}", dedupKey,
                e.getClass().getSimpleName());
    }
}
