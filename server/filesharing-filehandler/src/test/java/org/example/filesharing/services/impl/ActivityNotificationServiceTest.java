package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.AnnotationsEntity;
import com.file.service.filesharing.core.entity.models.AssetEntity;
import com.file.service.filesharing.core.entity.models.FolderEntity;
import com.file.service.filesharing.core.entity.models.NotificationEntity;
import com.file.service.filesharing.core.entity.models.ProjectEntity;
import com.file.service.filesharing.core.entity.models.access.AccessGrant;
import com.file.service.filesharing.core.entity.models.access.LinkAccess;
import com.file.service.filesharing.core.entity.models.project.ProjectCollaborator;
import com.file.service.filesharing.core.enums.MediaType;
import com.file.service.filesharing.core.enums.NotificationType;
import com.file.service.filesharing.core.enums.ProjectStatus;
import com.file.service.filesharing.core.enums.access.AccessRole;
import org.example.filesharing.entities.models.UserEntity;
import org.example.filesharing.repositories.AssetRepo;
import org.example.filesharing.repositories.FolderRepo;
import org.example.filesharing.repositories.ProjectRepo;
import org.example.filesharing.repositories.UserRepo;
import org.example.filesharing.services.AccessService;
import org.example.filesharing.services.NotificationDispatchService;
import org.example.filesharing.utils.access.ResourceRef;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.MessageSource;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Chon nguoi nhan thong bao comment va doi vai tro. */
class ActivityNotificationServiceTest {

    private AssetRepo assetRepo;
    private ProjectRepo projectRepo;
    private FolderRepo folderRepo;
    private UserRepo userRepo;
    private AccessService accessService;
    private NotificationDispatchService dispatch;
    private ActivityNotificationService service;

    @BeforeEach
    void setUp() {
        assetRepo = mock(AssetRepo.class);
        projectRepo = mock(ProjectRepo.class);
        folderRepo = mock(FolderRepo.class);
        userRepo = mock(UserRepo.class);
        accessService = mock(AccessService.class);
        dispatch = mock(NotificationDispatchService.class);
        service = new ActivityNotificationService(assetRepo, projectRepo, folderRepo, userRepo, accessService,
                mock(MessageSource.class), dispatch, Runnable::run);

        ProjectEntity project = ProjectEntity.builder().projectId("p").ownerId("owner").status(ProjectStatus.ACTIVE)
                .collaborators(new ArrayList<>(List.of(
                        ProjectCollaborator.builder().userId("member").role(AccessRole.EDITOR).build(),
                        ProjectCollaborator.builder().userId("locked").role(AccessRole.EDITOR).build())))
                .build();
        FolderEntity parent = FolderEntity.builder().folderId("f0").projectId("p")
                .grants(new ArrayList<>(List.of(grant("parentGuest", false)))).build();
        FolderEntity folder = FolderEntity.builder().folderId("f1").projectId("p")
                .link(LinkAccess.builder().role(AccessRole.VIEWER).build())
                .grants(new ArrayList<>(List.of(grant("linkGuest", true)))).build();
        FolderEntity expired = FolderEntity.builder().folderId("f2").projectId("p")
                .link(LinkAccess.builder().role(AccessRole.VIEWER).expiresAt(Instant.EPOCH).build())
                .grants(new ArrayList<>(List.of(grant("expiredGuest", true)))).build();
        when(projectRepo.findById("p")).thenReturn(Optional.of(project));
        when(assetRepo.findById("a")).thenReturn(Optional.of(AssetEntity.builder().assetId("a").projectId("p")
                .folderId("f1").assetName("clip").mediaType(MediaType.VIDEO).build()));
        when(accessService.chain("f1")).thenReturn(List.of(parent, expired, folder));
        when(userRepo.findAllById(any())).thenAnswer(inv -> {
            List<UserEntity> users = new ArrayList<>();
            for (Object id : (Iterable<?>) inv.getArgument(0)) {
                UserEntity user = UserEntity.builder().userId((String) id).build();
                user.setIsActive(!"locked".equals(id));
                users.add(user);
            }
            return users;
        });
    }

    private static AccessGrant grant(String userId, boolean viaLink) {
        return AccessGrant.builder().userId(userId).viaLink(viaLink).role(viaLink ? null : AccessRole.VIEWER).build();
    }

    private static AnnotationsEntity annotation(String authorId) {
        return AnnotationsEntity.builder().annotationId("c1").assetId("a").versionNumber(2).authorId(authorId)
                .resolvedAt(Instant.ofEpochMilli(5)).build();
    }

    private List<NotificationEntity> sent() {
        ArgumentCaptor<NotificationEntity> captor = ArgumentCaptor.forClass(NotificationEntity.class);
        verify(dispatch, atLeast(0)).dispatch(captor.capture());
        return captor.getAllValues();
    }

    private Set<String> receivers() {
        return sent().stream().map(NotificationEntity::getUserId).collect(Collectors.toSet());
    }

    @Test
    void newCommentGoesToEveryoneWhoCanViewExceptAuthor() {
        service.commentCreated(annotation("member"));

        assertEquals(Set.of("owner", "parentGuest", "linkGuest"), receivers());
        NotificationEntity first = sent().get(0);
        assertEquals(NotificationType.NEW_COMMENT, first.getType());
        assertEquals("/review/video?assetId=a&version=2", first.getLink());
        assertEquals("comment:c1:" + first.getUserId(), first.getNotificationId());
    }

    @Test
    void replyGoesOnlyToParentAuthor() {
        service.commentReplied(annotation("owner"), "member");

        assertEquals(Set.of("member"), receivers());
    }

    @Test
    void resolveGoesToCommentAuthor() {
        service.commentResolved(annotation("member"), "owner");

        assertEquals("resolved:c1:5:member", sent().get(0).getNotificationId());
    }

    @Test
    void selfActionAndLostAccessAreSkipped() {
        service.commentReplied(annotation("member"), "member");
        service.commentResolved(annotation("member"), "member");
        service.commentReplied(annotation("owner"), "expiredGuest");
        service.commentResolved(annotation("stranger"), "owner");
        service.roleChanged(ResourceRef.project("p"), "owner", "owner", AccessRole.VIEWER, Instant.EPOCH);

        verifyNoInteractions(dispatch);
    }

    @Test
    void folderRoleChangeLinksToFolder() {
        when(folderRepo.findById("f1")).thenReturn(Optional.of(
                FolderEntity.builder().folderId("f1").projectId("p").folderName("Anh").build()));

        service.roleChanged(ResourceRef.folder("f1"), "member", "owner", AccessRole.VIEWER, Instant.EPOCH);

        assertEquals("/projects/p?folderId=f1", sent().get(0).getLink());
        assertEquals(NotificationType.ROLE_CHANGED, sent().get(0).getType());
    }

    @Test
    void repositoryFailureNeverReachesCaller() {
        when(assetRepo.findById("a")).thenThrow(new IllegalStateException("down"));

        assertDoesNotThrow(() -> service.commentCreated(annotation("member")));
        verifyNoInteractions(dispatch);
    }
}
