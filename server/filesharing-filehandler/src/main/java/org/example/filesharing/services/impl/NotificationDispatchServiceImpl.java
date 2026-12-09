package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.NotificationEntity;
import com.file.service.filesharing.core.entity.models.ProjectEntity;
import com.file.service.filesharing.core.entity.models.notification.NotificationContext;
import com.file.service.filesharing.core.entity.models.notification.NotificationDelivery;
import com.file.service.filesharing.core.enums.DeliveryStatus;
import com.file.service.filesharing.core.enums.EmailDeliveryResult;
import com.file.service.filesharing.core.enums.InAppDeliveryReason;
import com.file.service.filesharing.core.enums.NotificationType;
import com.file.service.filesharing.core.enums.access.AccessRole;
import lombok.extern.slf4j.Slf4j;
import org.example.filesharing.entities.models.UserEntity;
import org.example.filesharing.repositories.ProjectRepo;
import org.example.filesharing.repositories.UserRepo;
import org.example.filesharing.services.NotificationDispatchService;
import org.example.filesharing.services.NotificationSignal;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;
import java.util.function.LongConsumer;

@Slf4j
@Service
public class NotificationDispatchServiceImpl implements NotificationDispatchService {

    static final Duration RETENTION = Duration.ofDays(90);
    private static final Locale NOTIFY_LOCALE = Locale.forLanguageTag("vi");
    // 3 lan luu: lan dau + 2 lan thu lai cach 100 ms, 300 ms
    private static final long[] RETRY_BACKOFF_MS = {100L, 300L};

    private final MongoTemplate mongoTemplate;
    private final UserRepo userRepo;
    private final ProjectRepo projectRepo;
    private final MessageSource messageSource;
    private final InAppDeliveryRecorder recorder;
    private final NotificationSignal signal;
    private final Executor executor;
    private final LongConsumer sleeper;

    @Autowired
    public NotificationDispatchServiceImpl(MongoTemplate mongoTemplate, UserRepo userRepo, ProjectRepo projectRepo,
                                           MessageSource messageSource, InAppDeliveryRecorder recorder,
                                           NotificationSignal signal) {
        // luu + bao chay tren virtual thread: retry khong keo dai request cua nguoi goi
        this(mongoTemplate, userRepo, projectRepo, messageSource, recorder, signal,
                Executors.newVirtualThreadPerTaskExecutor(), NotificationDispatchServiceImpl::sleep);
    }

    NotificationDispatchServiceImpl(MongoTemplate mongoTemplate, UserRepo userRepo, ProjectRepo projectRepo,
                                    MessageSource messageSource, InAppDeliveryRecorder recorder,
                                    NotificationSignal signal, Executor executor, LongConsumer sleeper) {
        this.mongoTemplate = mongoTemplate;
        this.userRepo = userRepo;
        this.projectRepo = projectRepo;
        this.messageSource = messageSource;
        this.recorder = recorder;
        this.signal = signal;
        this.executor = executor;
        this.sleeper = sleeper;
    }

    /** khoa su kien: go roi them lai co addedAt moi nen van thong bao lai */
    public static String projectMemberNotificationId(String projectId, String targetUserId, Instant addedAt) {
        return "project-member:" + projectId + ":" + targetUserId + ":" + addedAt.toEpochMilli();
    }

    @Override
    public void notifyProjectMemberAdded(String projectId, String targetUserId, String actorUserId,
                                         AccessRole role, Instant addedAt) {
        try {
            // dung entity o thread goi (doc ten nguoi them, ten du an); luu va bao chay o executor
            String actorName = userRepo.findById(actorUserId)
                    .map(NotificationDispatchServiceImpl::displayName)
                    .orElse(actorUserId);
            String projectName = projectRepo.findById(projectId)
                    .map(ProjectEntity::getProjectName)
                    .orElse(projectId);
            Instant now = Instant.now();
            NotificationEntity entity = NotificationEntity.builder()
                    .notificationId(projectMemberNotificationId(projectId, targetUserId, addedAt))
                    .userId(targetUserId)
                    .type(NotificationType.PROJECT_MEMBER_ADDED)
                    .title(messageSource.getMessage("notification.projectMemberAdded.title", null, NOTIFY_LOCALE))
                    .message(messageSource.getMessage("notification.projectMemberAdded.message",
                            new Object[]{actorName, projectName, role.name()}, NOTIFY_LOCALE))
                    .link("/projects/" + projectId)
                    .context(NotificationContext.builder().actorId(actorUserId).actorName(actorName).build())
                    .isRead(false)
                    .deliveryStatus(NotificationDelivery.builder()
                            .inApp(DeliveryStatus.SENT)
                            .email(DeliveryStatus.SKIPPED)
                            .build())
                    .expiresAt(now.plus(RETENTION))
                    .build();
            entity.setIsActive(true);
            entity.setIsTrash(false);
            entity.setCreatedBy(actorUserId);
            entity.setCreatedAt(now);
            entity.setUpdatedAt(now);
            dispatch(entity);
        } catch (RuntimeException e) {
            log.warn("notification build failed type={} projectId={} userId={} errorType={}",
                    NotificationType.PROJECT_MEMBER_ADDED, projectId, targetUserId, e.getClass().getSimpleName());
        }
    }

    @Override
    public void dispatch(NotificationEntity entity) {
        try {
            executor.execute(() -> persistAndSignal(entity));
        } catch (RuntimeException e) {
            log.warn("notification dispatch rejected notificationId={} errorType={}",
                    entity.getNotificationId(), e.getClass().getSimpleName());
        }
    }

    private void persistAndSignal(NotificationEntity entity) {
        String id = entity.getNotificationId();
        String userId = entity.getUserId();
        NotificationType type = entity.getType();
        for (int attempt = 0; ; attempt++) {
            try {
                mongoTemplate.insert(entity);
                break;
            } catch (DuplicateKeyException e) {
                // su kien lap: da luu va da bao o lan truoc
                return;
            } catch (RuntimeException e) {
                if (attempt >= RETRY_BACKOFF_MS.length) {
                    log.warn("notification save failed notificationId={} errorType={}", id, e.getClass().getSimpleName());
                    recorder.record(id, userId, type, EmailDeliveryResult.FAILED, InAppDeliveryReason.SAVE_FAILED);
                    return;
                }
                sleeper.accept(RETRY_BACKOFF_MS[attempt]);
            }
        }
        recorder.record(id, userId, type, EmailDeliveryResult.SUCCESS, null);
        try {
            signal.publish(userId, id, type);
        } catch (RuntimeException e) {
            log.warn("notification signal failed notificationId={} errorType={}", id, e.getClass().getSimpleName());
        }
    }

    private static String displayName(UserEntity user) {
        if (user.getPublicUserName() != null && !user.getPublicUserName().isBlank()) return user.getPublicUserName();
        return user.getEmail();
    }

    private static void sleep(long ms) {
        try {
            Thread.sleep(ms);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
