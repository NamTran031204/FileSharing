package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.PageRequestDto;
import com.file.service.filesharing.core.entity.models.NotificationEntity;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import com.file.service.filesharing.core.exceptions.specException.UserBusinessException;
import com.mongodb.client.result.UpdateResult;
import org.bson.Document;
import org.example.filesharing.entities.dtos.notification.MyNotificationFilterDTO;
import org.example.filesharing.services.AuditService;
import org.example.filesharing.services.NotificationSignal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.UpdateDefinition;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** Thong bao cua toi: moi truy van gan userId cua nguoi goi, khong lo thong bao cua nguoi khac. */
class NotificationServiceImplTest {

    private static final String ME = "u1";
    private static final String OTHERS = "n-of-u2";

    private MongoTemplate mongoTemplate;
    private NotificationSignal signal;
    private NotificationServiceImpl service;

    @BeforeEach
    void setUp() {
        mongoTemplate = mock(MongoTemplate.class);
        AuditService auditService = mock(AuditService.class);
        signal = mock(NotificationSignal.class);
        when(auditService.getCurrentUserId()).thenReturn(ME);
        service = new NotificationServiceImpl(mongoTemplate, auditService, signal);
    }

    private static PageRequestDto<MyNotificationFilterDTO> page(String sorting) {
        PageRequestDto<MyNotificationFilterDTO> dto = new PageRequestDto<>();
        dto.setSorting(sorting);
        return dto;
    }

    private static Document scope(Query q) {
        return q.getQueryObject();
    }

    @Test
    void getMineOfAnotherUserIsNotFound() {
        // findOne loc theo userId=u1 nen document cua u2 khong bao gio khop
        FileBusinessException e = assertThrows(FileBusinessException.class, () -> service.getMine(OTHERS));

        assertEquals(ErrorCode.NOT_FOUND, e.getErrorCode());
        ArgumentCaptor<Query> q = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).findOne(q.capture(), eq(NotificationEntity.class));
        assertEquals(ME, scope(q.getValue()).get("userId"));
        assertEquals(OTHERS, scope(q.getValue()).get("_id"));
    }

    @Test
    void markReadOfAnotherUserIsNotFoundAndTouchesOnlyOwnScope() {
        when(mongoTemplate.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(NotificationEntity.class)))
                .thenReturn(UpdateResult.acknowledged(0, 0L, null));

        FileBusinessException e = assertThrows(FileBusinessException.class, () -> service.markRead(OTHERS));

        assertEquals(ErrorCode.NOT_FOUND, e.getErrorCode());
        ArgumentCaptor<Query> q = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).updateFirst(q.capture(), any(UpdateDefinition.class), eq(NotificationEntity.class));
        assertEquals(ME, scope(q.getValue()).get("userId"));
        verifyNoInteractions(signal);
    }

    @Test
    void markReadOwnUnreadSignalsSync() {
        when(mongoTemplate.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(NotificationEntity.class)))
                .thenReturn(UpdateResult.acknowledged(1, 1L, null));

        service.markRead("n1");

        verify(signal).sync(ME);
    }

    @Test
    void markReadAlreadyReadIsNoOp() {
        when(mongoTemplate.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(NotificationEntity.class)))
                .thenReturn(UpdateResult.acknowledged(0, 0L, null));
        when(mongoTemplate.exists(any(Query.class), eq(NotificationEntity.class))).thenReturn(true);

        service.markRead("n1");

        verifyNoInteractions(signal);
    }

    @Test
    void unsupportedSortingIsBadRequest() {
        UserBusinessException e = assertThrows(UserBusinessException.class, () -> service.getMyPage(page("title")));

        assertEquals(ErrorCode.BAD_REQUEST, e.getErrorCode());
        verifyNoInteractions(mongoTemplate);
    }

    @Test
    void countAndPageShareVisibilityFilter() {
        when(mongoTemplate.find(any(Query.class), eq(NotificationEntity.class))).thenReturn(List.of());

        service.countMyUnread();
        service.getMyPage(page("createdAt desc"));

        ArgumentCaptor<Query> q = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate, times(2)).count(q.capture(), eq(NotificationEntity.class));
        Document unread = scope(q.getAllValues().get(0));
        Document paged = scope(q.getAllValues().get(1));
        for (Document d : List.of(unread, paged)) {
            assertEquals(ME, d.get("userId"));
            assertEquals(true, d.get("isActive"));
            assertTrue(d.containsKey("$or"), "phai loc expiresAt null hoac > now");
        }
        // cung cau truc dieu kien het han, chi khac thoi diem now
        assertEquals(unread.get("$or").toString().replaceAll("\\$gt=[^}]*", "\\$gt=NOW"),
                paged.get("$or").toString().replaceAll("\\$gt=[^}]*", "\\$gt=NOW"));
        assertEquals(false, unread.get("isRead"));
    }

    @Test
    void markAllReadSignalsOnlyWhenChanged() {
        when(mongoTemplate.updateMulti(any(Query.class), any(UpdateDefinition.class), eq(NotificationEntity.class)))
                .thenReturn(UpdateResult.acknowledged(3, 3L, null))
                .thenReturn(UpdateResult.acknowledged(0, 0L, null));

        assertEquals(3, service.markAllRead());
        assertEquals(0, service.markAllRead());

        verify(signal, times(1)).sync(ME);
        ArgumentCaptor<Query> q = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate, times(2)).updateMulti(q.capture(), any(UpdateDefinition.class), eq(NotificationEntity.class));
        assertEquals(ME, scope(q.getValue()).get("userId"));
    }
}
