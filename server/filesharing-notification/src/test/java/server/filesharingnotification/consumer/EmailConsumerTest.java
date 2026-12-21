package server.filesharingnotification.consumer;

import com.file.service.filesharing.core.enums.EmailDeliveryResult;
import com.file.service.filesharing.core.logging.KpiPublisher;
import com.file.service.filesharing.core.logging.KpiRecord;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;
import org.springframework.kafka.support.Acknowledgment;
import server.filesharingnotification.entity.dto.EmailSenderRequestDto;
import server.filesharingnotification.entity.dto.EmailType;
import server.filesharingnotification.service.EmailRejectedException;
import server.filesharingnotification.service.EmailRequestProcessor;
import server.filesharingnotification.service.InvalidEmailException;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class EmailConsumerTest {

    EmailRequestProcessor processor = mock(EmailRequestProcessor.class);
    KpiPublisher kpi = mock(KpiPublisher.class);
    Acknowledgment ack = mock(Acknowledgment.class);
    EmailConsumer consumer = new EmailConsumer(processor, kpi);

    @AfterEach
    void clean() {
        MDC.clear();
    }

    EmailSenderRequestDto msg() {
        EmailSenderRequestDto d = new EmailSenderRequestDto();
        d.setToEmail("bob@example.com");
        d.setType(EmailType.DOWNLOAD_LINK);
        return d;
    }

    KpiRecord captured() {
        ArgumentCaptor<KpiRecord> cap = ArgumentCaptor.forClass(KpiRecord.class);
        verify(kpi).publish(cap.capture());
        return cap.getValue();
    }

    @Test
    void xuLyXong_ack() {
        EmailSenderRequestDto m = msg();
        when(processor.process(m)).thenReturn(EmailDeliveryResult.SUCCESS);

        consumer.consume(m, ack, null, "k1");

        verify(processor).process(m);
        verify(ack).acknowledge();
    }

    @Test
    void processTraVeBinhThuong_nhungBoQua_vanAck() {
        // SKIPPED/DISABLED hoac loi cipher: process khong nem, message van duoc ack, khong vao DLQ
        when(processor.process(any())).thenReturn(EmailDeliveryResult.SKIPPED);

        consumer.consume(msg(), ack, null, "k1");

        verify(ack, times(1)).acknowledge();
    }

    @Test
    void loiTamThoi_nemRaChoErrorHandler_khongAck() {
        doThrow(new IllegalStateException("CONNECTION")).when(processor).process(any());

        assertThrows(IllegalStateException.class, () -> consumer.consume(msg(), ack, null, "k1"));

        verify(ack, never()).acknowledge();
    }

    @Test
    void biTuChoiVinhVien_nemRa_khongAck() {
        doThrow(new EmailRejectedException("AUTH_FAILED")).when(processor).process(any());

        assertThrows(EmailRejectedException.class, () -> consumer.consume(msg(), ack, null, "k1"));

        verify(ack, never()).acknowledge();
    }

    @Test
    void messageHong_nemRa_khongAck() {
        doThrow(new InvalidEmailException("toEmail is invalid")).when(processor).process(any());

        assertThrows(InvalidEmailException.class, () -> consumer.consume(null, ack, null, "k1"));

        verify(processor).process(null);
        verify(ack, never()).acknowledge();
    }

    @Test
    void coHeaderRequestId_kpiVaMdcMangRequestIdDo() {
        AtomicReference<String> mdcInProcess = new AtomicReference<>();
        when(processor.process(any())).thenAnswer(inv -> {
            mdcInProcess.set(MDC.get("requestId"));
            return EmailDeliveryResult.SUCCESS;
        });

        consumer.consume(msg(), ack, "r-1".getBytes(StandardCharsets.UTF_8), "dedup-9");

        assertEquals("r-1", mdcInProcess.get());
        KpiRecord rec = captured();
        assertEquals("EMAIL", rec.getTransactionType());
        assertEquals("r-1", rec.getRequestId());
        assertEquals("dedup-9", rec.getTransactionId());
        assertEquals(0, rec.getTransactionStatus());
        assertEquals("SUCCESS", rec.getDataExtend().get("outcome"));
        assertNull(MDC.get("requestId"));
    }

    @Test
    void khongCoHeader_dungKeyLamRequestId() {
        when(processor.process(any())).thenReturn(EmailDeliveryResult.SKIPPED);

        consumer.consume(msg(), ack, null, "dedup-9");

        KpiRecord rec = captured();
        assertEquals("dedup-9", rec.getRequestId());
        assertEquals("SKIPPED", rec.getDataExtend().get("outcome"));
    }

    @Test
    void processNemLoi_kpiFailedVaKhongChuaEmailNguoiNhan() {
        doThrow(new IllegalStateException("khong gui duoc cho bob@example.com")).when(processor).process(any());

        assertThrows(IllegalStateException.class, () -> consumer.consume(msg(), ack, "r-2".getBytes(StandardCharsets.UTF_8), "k"));

        KpiRecord rec = captured();
        assertEquals(1, rec.getTransactionStatus());
        assertEquals("FAILED", rec.getDataExtend().get("outcome"));
        assertEquals("IllegalStateException", rec.getErrorDescription());
        assertFalse(rec.toString().contains("@"));
        assertNull(MDC.get("requestId"));
    }

    @Test
    void khongCoKpiPublisher_vanXuLyBinhThuong() {
        EmailConsumer noKpi = new EmailConsumer(processor, null);
        when(processor.process(any())).thenReturn(EmailDeliveryResult.SUCCESS);

        noKpi.consume(msg(), ack, null, "k");

        verify(ack).acknowledge();
    }
}
