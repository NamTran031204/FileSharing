package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.NotificationEntity;
import com.file.service.filesharing.core.entity.models.ProjectEntity;
import com.file.service.filesharing.core.enums.DeliveryStatus;
import com.file.service.filesharing.core.enums.EmailDeliveryResult;
import com.file.service.filesharing.core.enums.InAppDeliveryReason;
import com.file.service.filesharing.core.enums.NotificationType;
import com.file.service.filesharing.core.enums.access.AccessRole;
import org.example.filesharing.entities.models.UserEntity;
import org.example.filesharing.repositories.ProjectRepo;
import org.example.filesharing.repositories.UserRepo;
import org.example.filesharing.services.NotificationSignal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.MessageSource;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.*;

/** Cong phat thong bao: chong trung theo _id, retry khi luu loi, khong bao gio nem loi ra nguoi goi. */
class NotificationDispatchServiceImplTest {

    private static final String PX = "p1";
    private static final String TARGET = "u3";
    private static final String ACTOR = "u2";
    private static final Instant ADDED_AT = Instant.parse("2026-12-09T03:04:05.678Z");
    private static final String ID = "project-member:p1:u3:" + ADDED_AT.toEpochMilli();

    private MongoTemplate mongoTemplate;
    private UserRepo userRepo;
    private ProjectRepo projectRepo;
    private MessageSource messageSource;
    private InAppDeliveryRecorder recorder;
    private NotificationSignal signal;
    private final List<Long> sleeps = new ArrayList<>();
    private NotificationDispatchServiceImpl service;

    @BeforeEach
    void setUp() {
        mongoTemplate = mock(MongoTemplate.class);
        userRepo = mock(UserRepo.class);
        projectRepo = mock(ProjectRepo.class);
        messageSource = mock(MessageSource.class);
        recorder = mock(InAppDeliveryRecorder.class);
        signal = mock(NotificationSignal.class);
        service = new NotificationDispatchServiceImpl(mongoTemplate, userRepo, projectRepo, messageSource,
                recorder, signal, Runnable::run, sleeps::add);

        when(userRepo.findById(ACTOR)).thenReturn(Optional.of(
                UserEntity.builder().userId(ACTOR).publicUserName("Chu du an").email("a@test.local").build()));
        when(projectRepo.findById(PX)).thenReturn(Optional.of(ProjectEntity.builder().projectId(PX).projectName("Du an A").build()));
        when(messageSource.getMessage(eq("notification.projectMemberAdded.title"), any(), any())).thenReturn("T");
        when(messageSource.getMessage(eq("notification.projectMemberAdded.message"), any(), any())).thenReturn("M");
    }

    private NotificationEntity notification() {
        NotificationEntity n = NotificationEntity.builder().notificationId(ID).userId(TARGET)
                .type(NotificationType.PROJECT_MEMBER_ADDED).build();
        return n;
    }

    @Test
    void savedNotificationIsRecordedThenSignalled() {
        service.dispatch(notification());

        verify(mongoTemplate).insert(any(NotificationEntity.class));
        verify(recorder).record(ID, TARGET, NotificationType.PROJECT_MEMBER_ADDED, EmailDeliveryResult.SUCCESS, null);
        verify(signal).publish(TARGET, ID, NotificationType.PROJECT_MEMBER_ADDED);
    }

    @Test
    void duplicateEventIsNotSignalledAgain() {
        when(mongoTemplate.insert(any(NotificationEntity.class))).thenThrow(new DuplicateKeyException("dup"));

        service.dispatch(notification());

        verifyNoInteractions(signal, recorder);
    }

    @Test
    void transientSaveFailureIsRetried() {
        when(mongoTemplate.insert(any(NotificationEntity.class)))
                .thenThrow(new DataAccessResourceFailureException("down"))
                .thenThrow(new DataAccessResourceFailureException("down"))
                .thenAnswer(inv -> inv.getArgument(0));

        service.dispatch(notification());

        verify(mongoTemplate, times(3)).insert(any(NotificationEntity.class));
        assertEquals(List.of(100L, 300L), sleeps);
        verify(signal).publish(TARGET, ID, NotificationType.PROJECT_MEMBER_ADDED);
    }

    @Test
    void exhaustedRetriesRecordFailureWithoutThrowing() {
        when(mongoTemplate.insert(any(NotificationEntity.class))).thenThrow(new DataAccessResourceFailureException("down"));

        assertDoesNotThrow(() -> service.dispatch(notification()));

        verify(mongoTemplate, times(3)).insert(any(NotificationEntity.class));
        verify(recorder).record(ID, TARGET, NotificationType.PROJECT_MEMBER_ADDED, EmailDeliveryResult.FAILED,
                InAppDeliveryReason.SAVE_FAILED);
        verifyNoInteractions(signal);
    }

    @Test
    void signalFailureIsSwallowed() {
        doThrow(new IllegalStateException("sse")).when(signal).publish(any(), any(), any());

        assertDoesNotThrow(() -> service.dispatch(notification()));

        verify(recorder).record(eq(ID), eq(TARGET), any(), eq(EmailDeliveryResult.SUCCESS), isNull());
    }

    @Test
    void projectMemberAddedBuildsDeterministicNotification() {
        Instant before = Instant.now();

        service.notifyProjectMemberAdded(PX, TARGET, ACTOR, AccessRole.EDITOR, ADDED_AT);

        ArgumentCaptor<NotificationEntity> saved = ArgumentCaptor.forClass(NotificationEntity.class);
        verify(mongoTemplate).insert(saved.capture());
        NotificationEntity n = saved.getValue();
        assertEquals(ID, n.getNotificationId());
        assertEquals(NotificationDispatchServiceImpl.projectMemberNotificationId(PX, TARGET, ADDED_AT), n.getNotificationId());
        assertEquals(TARGET, n.getUserId());
        assertEquals(NotificationType.PROJECT_MEMBER_ADDED, n.getType());
        assertEquals("T", n.getTitle());
        assertEquals("M", n.getMessage());
        assertEquals("/projects/" + PX, n.getLink());
        assertEquals(ACTOR, n.getContext().getActorId());
        assertEquals("Chu du an", n.getContext().getActorName());
        assertFalse(n.getIsRead());
        assertTrue(n.getIsActive());
        assertFalse(n.getIsTrash());
        assertEquals(DeliveryStatus.SENT, n.getDeliveryStatus().getInApp());
        assertTrue(!n.getExpiresAt().isBefore(before.plus(Duration.ofDays(90))));
        verify(messageSource).getMessage(eq("notification.projectMemberAdded.message"),
                eq(new Object[]{"Chu du an", "Du an A", "EDITOR"}), any());
    }

    @Test
    void lookupFailureDoesNotThrow() {
        when(userRepo.findById(ACTOR)).thenThrow(new DataAccessResourceFailureException("down"));

        assertDoesNotThrow(() -> service.notifyProjectMemberAdded(PX, TARGET, ACTOR, AccessRole.EDITOR, ADDED_AT));

        verifyNoInteractions(signal);
    }
}
