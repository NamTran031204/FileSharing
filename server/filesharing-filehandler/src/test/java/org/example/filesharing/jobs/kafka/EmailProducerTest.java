package org.example.filesharing.jobs.kafka;

import org.example.filesharing.entities.dtos.file.EmailSenderRequestDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

class EmailProducerTest {

    @SuppressWarnings("unchecked")
    KafkaTemplate<String, EmailSenderRequestDto> template = mock(KafkaTemplate.class);
    EmailProducer producer = new EmailProducer();

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(producer, "emailSenderKafkaTemplate", template);
        ReflectionTestUtils.setField(producer, "notificationEmailSender", "notification_email_sender");
    }

    EmailSenderRequestDto dto(String dedupKey) {
        EmailSenderRequestDto d = new EmailSenderRequestDto();
        d.setToEmail("bob@example.com");
        d.setDedupKey(dedupKey);
        d.setLocale("vi");
        return d;
    }

    @Test
    void dedupKeyClientGuiLenBiBo_serverSinhUuidMoiVaDungLamKafkaKey() {
        EmailSenderRequestDto in = dto("client-supplied");

        producer.sendEmail(in);

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        ArgumentCaptor<EmailSenderRequestDto> value = ArgumentCaptor.forClass(EmailSenderRequestDto.class);
        verify(template).send(eq("notification_email_sender"), key.capture(), value.capture());
        assertNotEquals("client-supplied", value.getValue().getDedupKey());
        assertDoesNotThrow(() -> UUID.fromString(value.getValue().getDedupKey()));
        assertEquals(value.getValue().getDedupKey(), key.getValue());
    }

    @Test
    void haiLanGoi_haiKeyKhacNhau() {
        producer.sendEmail(dto(null));
        producer.sendEmail(dto(null));

        ArgumentCaptor<String> key = ArgumentCaptor.forClass(String.class);
        verify(template, times(2)).send(eq("notification_email_sender"), key.capture(),
                org.mockito.ArgumentMatchers.any(EmailSenderRequestDto.class));
        assertNotEquals(key.getAllValues().get(0), key.getAllValues().get(1));
    }

    @Test
    void localeRongVanDuocGan() {
        EmailSenderRequestDto in = dto(null);
        in.setLocale(null);

        producer.sendEmail(in);

        assertNotNull(in.getLocale());
    }

    @Test
    void coRequestIdTrongMdc_guiRecordKemHeader() {
        org.slf4j.MDC.put("requestId", "req-55");
        try {
            producer.sendEmail(dto(null));
        } finally {
            org.slf4j.MDC.clear();
        }

        @SuppressWarnings("unchecked")
        ArgumentCaptor<org.apache.kafka.clients.producer.ProducerRecord<String, EmailSenderRequestDto>> cap =
                ArgumentCaptor.forClass(org.apache.kafka.clients.producer.ProducerRecord.class);
        verify(template).send(cap.capture());
        var h = cap.getValue().headers().lastHeader("X-Request-Id");
        assertEquals("req-55", new String(h.value(), java.nio.charset.StandardCharsets.UTF_8));
        assertEquals("notification_email_sender", cap.getValue().topic());
        assertEquals(cap.getValue().value().getDedupKey(), cap.getValue().key());
    }
}
