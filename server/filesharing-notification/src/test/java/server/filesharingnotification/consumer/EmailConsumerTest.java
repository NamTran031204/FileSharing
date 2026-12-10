package server.filesharingnotification.consumer;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.support.Acknowledgment;
import server.filesharingnotification.entity.dto.EmailSenderRequestDto;
import server.filesharingnotification.entity.dto.EmailType;
import server.filesharingnotification.service.EmailRejectedException;
import server.filesharingnotification.service.EmailRequestProcessor;
import server.filesharingnotification.service.InvalidEmailException;

import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.*;

class EmailConsumerTest {

    EmailRequestProcessor processor = mock(EmailRequestProcessor.class);
    Acknowledgment ack = mock(Acknowledgment.class);
    EmailConsumer consumer = new EmailConsumer(processor);

    EmailSenderRequestDto msg() {
        EmailSenderRequestDto d = new EmailSenderRequestDto();
        d.setToEmail("bob@example.com");
        d.setType(EmailType.DOWNLOAD_LINK);
        return d;
    }

    @Test
    void xuLyXong_ack() {
        EmailSenderRequestDto m = msg();

        consumer.consume(m, ack);

        verify(processor).process(m);
        verify(ack).acknowledge();
    }

    @Test
    void processTraVeBinhThuong_nhungBoQua_vanAck() {
        // SKIPPED/DISABLED hoac loi cipher: process khong nem, message van duoc ack, khong vao DLQ
        consumer.consume(msg(), ack);

        verify(ack, times(1)).acknowledge();
    }

    @Test
    void loiTamThoi_nemRaChoErrorHandler_khongAck() {
        doThrow(new IllegalStateException("CONNECTION")).when(processor).process(any());

        assertThrows(IllegalStateException.class, () -> consumer.consume(msg(), ack));

        verify(ack, never()).acknowledge();
    }

    @Test
    void biTuChoiVinhVien_nemRa_khongAck() {
        doThrow(new EmailRejectedException("AUTH_FAILED")).when(processor).process(any());

        assertThrows(EmailRejectedException.class, () -> consumer.consume(msg(), ack));

        verify(ack, never()).acknowledge();
    }

    @Test
    void messageHong_nemRa_khongAck() {
        doThrow(new InvalidEmailException("toEmail is invalid")).when(processor).process(any());

        assertThrows(InvalidEmailException.class, () -> consumer.consume(null, ack));

        verify(processor).process(null);
        verify(ack, never()).acknowledge();
    }
}
