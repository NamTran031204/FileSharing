package server.filesharingnotification.service;

import com.file.service.filesharing.core.entity.models.NotificationDeliveryEntity;
import com.file.service.filesharing.core.enums.EmailDeliveryReason;
import com.file.service.filesharing.core.enums.EmailDeliveryResult;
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
 * Ghi lich su gui email vao notification_deliveries: mot document moi dedupKey, ket qua moi nhat thang nhung
 * document da SUCCESS khong bao gio bi ghi de. Loi ghi chi duoc log, khong lam hong luong gui.
 * Loi doc coi nhu chua gui (uu tien khong bo sot).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class EmailDeliveryRecorder {

    public static final String CHANNEL_EMAIL = "EMAIL";

    private final MongoTemplate mongo;

    public void record(String dedupKey, String eventType, String toEmail, EmailDeliveryResult result,
                       EmailDeliveryReason reason) {
        try {
            write(dedupKey, eventType, toEmail, result, reason);
        } catch (DuplicateKeyException e) {
            // hai tien trinh cung chen: chay lai mot lan, lan nay document da co nen vao nhanh cap nhat
            try {
                write(dedupKey, eventType, toEmail, result, reason);
            } catch (RuntimeException retryError) {
                logWriteFailed(dedupKey, retryError);
            }
        } catch (RuntimeException e) {
            logWriteFailed(dedupKey, e);
        }
    }

    public boolean isSuccess(String dedupKey) {
        try {
            return mongo.exists(Query.query(Criteria.where("dedupKey").is(dedupKey)
                    .and("result").is(EmailDeliveryResult.SUCCESS)), NotificationDeliveryEntity.class);
        } catch (RuntimeException e) {
            log.warn("email delivery history read failed dedupKey={} errorType={}", dedupKey,
                    e.getClass().getSimpleName());
            return false;
        }
    }

    private void write(String dedupKey, String eventType, String toEmail, EmailDeliveryResult result,
                       EmailDeliveryReason reason) {
        Query byKey = Query.query(Criteria.where("dedupKey").is(dedupKey));
        NotificationDeliveryEntity existing = mongo.findOne(byKey, NotificationDeliveryEntity.class);
        String errorMessage = reason == null ? null : reason.name();
        if (existing == null) {
            mongo.insert(NotificationDeliveryEntity.builder()
                    .id(UUID.randomUUID().toString())
                    .eventType(eventType)
                    .channel(CHANNEL_EMAIL)
                    .result(result)
                    .errorMessage(errorMessage)
                    .dedupKey(dedupKey)
                    .sentAt(Instant.now())
                    .toEmail(toEmail)
                    .build());
            return;
        }
        if (existing.getResult() == EmailDeliveryResult.SUCCESS) {
            return;
        }
        mongo.updateFirst(byKey, new Update()
                .set("result", result)
                .set("errorMessage", errorMessage)
                .set("toEmail", toEmail)
                .set("sentAt", Instant.now()), NotificationDeliveryEntity.class);
    }

    private void logWriteFailed(String dedupKey, RuntimeException e) {
        log.warn("email delivery history write failed dedupKey={} errorType={}", dedupKey,
                e.getClass().getSimpleName());
    }
}
