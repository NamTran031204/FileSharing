package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.AnnotationsEntity;
import com.file.service.filesharing.core.entity.models.AssetEntity;
import com.file.service.filesharing.core.entity.models.FolderEntity;
import com.file.service.filesharing.core.entity.models.NotificationEntity;
import com.file.service.filesharing.core.entity.models.ProjectEntity;
import com.file.service.filesharing.core.entity.models.access.AccessGrant;
import com.file.service.filesharing.core.entity.models.notification.NotificationContext;
import com.file.service.filesharing.core.entity.models.notification.NotificationDelivery;
import com.file.service.filesharing.core.entity.models.project.ProjectCollaborator;
import com.file.service.filesharing.core.enums.DeliveryStatus;
import com.file.service.filesharing.core.enums.MediaType;
import com.file.service.filesharing.core.enums.NotificationType;
import com.file.service.filesharing.core.enums.access.AccessRole;
import com.file.service.filesharing.core.utils.StringUtils;
import lombok.extern.slf4j.Slf4j;
import org.example.filesharing.entities.models.UserEntity;
import org.example.filesharing.repositories.AssetRepo;
import org.example.filesharing.repositories.FolderRepo;
import org.example.filesharing.repositories.ProjectRepo;
import org.example.filesharing.repositories.UserRepo;
import org.example.filesharing.services.AccessService;
import org.example.filesharing.services.NotificationDispatchService;
import org.example.filesharing.utils.access.AccessResolver;
import org.example.filesharing.utils.access.Action;
import org.example.filesharing.utils.access.ResourceRef;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.MessageSource;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.Executor;
import java.util.concurrent.Executors;

/**
 * Thong bao cho comment, reply, resolve va doi vai tro: chon nguoi nhan, dung noi dung, gui qua cong phat.
 * Chay ngoai request (khong co SecurityContext) va khong bao gio nem loi ra nghiep vu goc.
 */
@Slf4j
@Service
public class ActivityNotificationService {

    private static final Locale NOTIFY_LOCALE = Locale.forLanguageTag("vi");

    private final AssetRepo assetRepo;
    private final ProjectRepo projectRepo;
    private final FolderRepo folderRepo;
    private final UserRepo userRepo;
    private final AccessService accessService;
    private final MessageSource messageSource;
    private final NotificationDispatchService dispatchService;
    private final Executor executor;

    @Autowired
    public ActivityNotificationService(AssetRepo assetRepo, ProjectRepo projectRepo, FolderRepo folderRepo,
                                       UserRepo userRepo, AccessService accessService, MessageSource messageSource,
                                       NotificationDispatchService dispatchService) {
        this(assetRepo, projectRepo, folderRepo, userRepo, accessService, messageSource, dispatchService,
                Executors.newVirtualThreadPerTaskExecutor());
    }

    ActivityNotificationService(AssetRepo assetRepo, ProjectRepo projectRepo, FolderRepo folderRepo,
                                UserRepo userRepo, AccessService accessService, MessageSource messageSource,
                                NotificationDispatchService dispatchService, Executor executor) {
        this.assetRepo = assetRepo;
        this.projectRepo = projectRepo;
        this.folderRepo = folderRepo;
        this.userRepo = userRepo;
        this.accessService = accessService;
        this.messageSource = messageSource;
        this.dispatchService = dispatchService;
        this.executor = executor;
    }

    /** comment goc moi: moi nguoi xem duoc asset, tru nguoi comment */
    public void commentCreated(AnnotationsEntity root) {
        comment(NotificationType.NEW_COMMENT, "newComment", "comment:" + root.getAnnotationId(),
                root, root.getAuthorId(), null);
    }

    public void commentReplied(AnnotationsEntity reply, String parentAuthorId) {
        if (parentAuthorId == null) return;
        comment(NotificationType.COMMENT_REPLY, "commentReply", "reply:" + reply.getAnnotationId(),
                reply, reply.getAuthorId(), parentAuthorId);
    }

    public void commentResolved(AnnotationsEntity root, String actorId) {
        if (root.getAuthorId() == null || root.getResolvedAt() == null) return;
        comment(NotificationType.ANNOTATION_RESOLVED, "annotationResolved",
                "resolved:" + root.getAnnotationId() + ":" + root.getResolvedAt().toEpochMilli(),
                root, actorId, root.getAuthorId());
    }

    public void roleChanged(ResourceRef ref, String targetUserId, String actorId, AccessRole role, Instant at) {
        run(NotificationType.ROLE_CHANGED, () -> {
            if (targetUserId.equals(actorId) || activeUsers(List.of(targetUserId)).isEmpty()) return;
            boolean project = ref.type() == ResourceRef.Type.PROJECT;
            String kind = project ? "projectRoleChanged" : "folderRoleChanged";
            String name;
            String link;
            if (project) {
                name = projectRepo.findById(ref.id()).map(ProjectEntity::getProjectName).orElse(ref.id());
                link = "/projects/" + ref.id();
            } else {
                FolderEntity folder = folderRepo.findById(ref.id()).orElse(null);
                if (folder == null) return;
                name = folder.getFolderName();
                link = "/projects/" + folder.getProjectId() + "?folderId=" + ref.id();
            }
            String actorName = displayName(actorId);
            String id = "role:" + ref.type().name().toLowerCase(Locale.ROOT) + ":" + ref.id() + ":" + targetUserId
                    + ":" + at.toEpochMilli();
            send(id, targetUserId, NotificationType.ROLE_CHANGED, kind,
                    new Object[]{actorName, name, role.name()}, link,
                    NotificationContext.builder().actorId(actorId).actorName(actorName).build());
        });
    }

    // onlyUserId null: gui moi nguoi xem duoc asset; khac null: chi nguoi do, van phai con quyen xem
    private void comment(NotificationType type, String kind, String eventKey, AnnotationsEntity annotation,
                         String actorId, String onlyUserId) {
        run(type, () -> {
            if (onlyUserId != null && onlyUserId.equals(actorId)) return;
            AssetEntity asset = assetRepo.findById(annotation.getAssetId()).orElse(null);
            if (asset == null || Boolean.FALSE.equals(asset.getIsActive())) return;
            ProjectEntity project = projectRepo.findById(asset.getProjectId()).orElse(null);
            if (project == null || Boolean.FALSE.equals(project.getIsActive())) return;
            // doc project va chuoi folder 1 lan, tinh quyen tung nguoi trong bo nho
            List<FolderEntity> chain = StringUtils.isNullOrBlank(asset.getFolderId())
                    ? List.of() : accessService.chain(asset.getFolderId());

            Set<String> candidates = new LinkedHashSet<>();
            if (onlyUserId != null) {
                candidates.add(onlyUserId);
            } else {
                addCandidates(candidates, project, chain);
            }
            candidates.remove(actorId);
            Instant now = Instant.now();
            boolean trashed = Boolean.TRUE.equals(asset.getIsTrash());
            candidates.removeIf(userId -> AccessResolver.hiddenInTrash(project, userId)
                    || !AccessResolver.can(AccessResolver.resolve(project, chain, userId, now, trashed), Action.VIEW));
            if (candidates.isEmpty()) return;

            String actorName = displayName(actorId);
            String page = asset.getMediaType() == MediaType.VIDEO ? "/review/video" : "/review/image-v2";
            String link = page + "?assetId=" + asset.getAssetId() + "&version=" + annotation.getVersionNumber();
            NotificationContext context = NotificationContext.builder()
                    .assetId(asset.getAssetId())
                    .assetName(asset.getAssetName())
                    .versionNumber(annotation.getVersionNumber())
                    .annotationId(annotation.getAnnotationId())
                    .actorId(actorId)
                    .actorName(actorName)
                    .build();
            for (String userId : activeUsers(candidates)) {
                send(eventKey + ":" + userId, userId, type, kind,
                        new Object[]{actorName, asset.getAssetName()}, link, context);
            }
        });
    }

    private static void addCandidates(Set<String> out, ProjectEntity project, List<FolderEntity> chain) {
        if (project.getOwnerId() != null) out.add(project.getOwnerId());
        if (project.getCollaborators() != null) {
            project.getCollaborators().stream().map(ProjectCollaborator::getUserId)
                    .filter(id -> id != null).forEach(out::add);
        }
        for (FolderEntity f : chain) {
            if (f.getGrants() != null) {
                f.getGrants().stream().map(AccessGrant::getUserId).filter(id -> id != null).forEach(out::add);
            }
        }
    }

    private List<String> activeUsers(Collection<String> ids) {
        return userRepo.findAllById(ids).stream()
                .filter(u -> !Boolean.FALSE.equals(u.getIsActive()))
                .map(UserEntity::getUserId)
                .toList();
    }

    private String displayName(String userId) {
        return userRepo.findById(userId)
                .map(u -> u.getPublicUserName() != null && !u.getPublicUserName().isBlank()
                        ? u.getPublicUserName() : u.getEmail())
                .orElse(userId);
    }

    private void send(String id, String userId, NotificationType type, String kind, Object[] args, String link,
                      NotificationContext context) {
        Instant now = Instant.now();
        NotificationEntity entity = NotificationEntity.builder()
                .notificationId(id)
                .userId(userId)
                .type(type)
                .title(messageSource.getMessage("notification." + kind + ".title", null, NOTIFY_LOCALE))
                .message(messageSource.getMessage("notification." + kind + ".message", args, NOTIFY_LOCALE))
                .link(link)
                .context(context)
                .isRead(false)
                .deliveryStatus(NotificationDelivery.builder()
                        .inApp(DeliveryStatus.SENT)
                        .email(DeliveryStatus.SKIPPED)
                        .build())
                .expiresAt(now.plus(NotificationDispatchServiceImpl.RETENTION))
                .build();
        entity.setIsActive(true);
        entity.setIsTrash(false);
        entity.setCreatedBy(context.getActorId());
        entity.setCreatedAt(now);
        entity.setUpdatedAt(now);
        dispatchService.dispatch(entity);
    }

    private void run(NotificationType type, Runnable task) {
        try {
            executor.execute(() -> {
                try {
                    task.run();
                } catch (RuntimeException e) {
                    log.warn("activity notification failed type={} errorType={}", type, e.getClass().getSimpleName());
                }
            });
        } catch (RuntimeException e) {
            log.warn("activity notification rejected type={} errorType={}", type, e.getClass().getSimpleName());
        }
    }
}
