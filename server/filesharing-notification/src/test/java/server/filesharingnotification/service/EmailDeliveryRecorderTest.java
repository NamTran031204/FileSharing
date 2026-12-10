package server.filesharingnotification.service;

import com.file.service.filesharing.core.entity.models.NotificationDeliveryEntity;
import com.file.service.filesharing.core.enums.EmailDeliveryReason;
import com.file.service.filesharing.core.enums.EmailDeliveryResult;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class EmailDeliveryRecorderTest {

    MongoTemplate mongo = mock(MongoTemplate.class);
    EmailDeliveryRecorder recorder = new EmailDeliveryRecorder(mongo);

    NotificationDeliveryEntity existing(EmailDeliveryResult result) {
        return NotificationDeliveryEntity.builder().id("id1").dedupKey("k1").result(result).build();
    }

    @Test
    void chuaCo_chenDocumentVoiToEmailVaChannel() {
        when(mongo.findOne(any(Query.class), eq(NotificationDeliveryEntity.class))).thenReturn(null);

        recorder.record("k1", "DOWNLOAD_LINK", "bob@example.com", EmailDeliveryResult.SUCCESS, null);

        ArgumentCaptor<NotificationDeliveryEntity> c = ArgumentCaptor.forClass(NotificationDeliveryEntity.class);
        verify(mongo).insert(c.capture());
        NotificationDeliveryEntity e = c.getValue();
        assertEquals("bob@example.com", e.getToEmail());
        assertEquals("EMAIL", e.getChannel());
        assertEquals("DOWNLOAD_LINK", e.getEventType());
        assertEquals(EmailDeliveryResult.SUCCESS, e.getResult());
        assertEquals("k1", e.getDedupKey());
        assertNull(e.getErrorMessage());
        assertNotNull(e.getId());
        assertNotNull(e.getSentAt());
    }

    @Test
    void lyDoGhiThanhTenEnum() {
        when(mongo.findOne(any(Query.class), eq(NotificationDeliveryEntity.class))).thenReturn(null);

        recorder.record("k1", "DOWNLOAD_LINK", "bob@example.com", EmailDeliveryResult.FAILED,
                EmailDeliveryReason.AUTH_FAILED);

        ArgumentCaptor<NotificationDeliveryEntity> c = ArgumentCaptor.forClass(NotificationDeliveryEntity.class);
        verify(mongo).insert(c.capture());
        assertEquals("AUTH_FAILED", c.getValue().getErrorMessage());
    }

    @Test
    void daSuccess_khongBiGhiDe() {
        when(mongo.findOne(any(Query.class), eq(NotificationDeliveryEntity.class)))
                .thenReturn(existing(EmailDeliveryResult.SUCCESS));

        recorder.record("k1", "DOWNLOAD_LINK", "other@example.com", EmailDeliveryResult.FAILED,
                EmailDeliveryReason.CONNECTION);

        verify(mongo, never()).insert(any(NotificationDeliveryEntity.class));
        verify(mongo, never()).updateFirst(any(Query.class), any(Update.class), eq(NotificationDeliveryEntity.class));
    }

    @Test
    void daFailed_capNhatKetQuaMoi() {
        when(mongo.findOne(any(Query.class), eq(NotificationDeliveryEntity.class)))
                .thenReturn(existing(EmailDeliveryResult.FAILED));

        recorder.record("k1", "DOWNLOAD_LINK", "bob@example.com", EmailDeliveryResult.SUCCESS, null);

        verify(mongo).updateFirst(any(Query.class), any(Update.class), eq(NotificationDeliveryEntity.class));
        verify(mongo, never()).insert(any(NotificationDeliveryEntity.class));
    }

    @Test
    void duplicateKeyKhiChen_chuyenSangCapNhat() {
        when(mongo.findOne(any(Query.class), eq(NotificationDeliveryEntity.class)))
                .thenReturn(null, existing(EmailDeliveryResult.FAILED));
        when(mongo.insert(any(NotificationDeliveryEntity.class))).thenThrow(new DuplicateKeyException("dup"));

        assertDoesNotThrow(() -> recorder.record("k1", "DOWNLOAD_LINK", "bob@example.com",
                EmailDeliveryResult.SUCCESS, null));

        verify(mongo).updateFirst(any(Query.class), any(Update.class), eq(NotificationDeliveryEntity.class));
    }

    @Test
    void loiGhi_khongNemRaNgoai() {
        when(mongo.findOne(any(Query.class), eq(NotificationDeliveryEntity.class)))
                .thenThrow(new IllegalStateException("db down"));

        assertDoesNotThrow(() -> recorder.record("k1", "DOWNLOAD_LINK", "bob@example.com",
                EmailDeliveryResult.SUCCESS, null));
    }

    @Test
    void isSuccess_loiDocThiCoiLaChuaGui() {
        when(mongo.exists(any(Query.class), eq(NotificationDeliveryEntity.class)))
                .thenThrow(new IllegalStateException("db down"));

        assertFalse(recorder.isSuccess("k1"));
    }

    @Test
    void isSuccess_theoKetQuaTruyVan() {
        when(mongo.exists(any(Query.class), eq(NotificationDeliveryEntity.class))).thenReturn(true);

        assertTrue(recorder.isSuccess("k1"));
    }
}
