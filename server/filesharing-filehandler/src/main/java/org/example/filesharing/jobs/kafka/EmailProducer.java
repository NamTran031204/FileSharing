package org.example.filesharing.jobs.kafka;

import com.file.service.filesharing.core.logging.LogContext;
import org.apache.kafka.clients.producer.ProducerRecord;
import org.example.filesharing.entities.dtos.file.EmailSenderRequestDto;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

@Component
public class EmailProducer {

    @Autowired
    private KafkaTemplate<String, EmailSenderRequestDto> emailSenderKafkaTemplate;

    @Value(value = "${kafka.topics.notification_email_sender}")
    private String notificationEmailSender;

    public void sendEmail(EmailSenderRequestDto email) {
        if (email.getLocale() == null) {
            email.setLocale(LocaleContextHolder.getLocale().getLanguage());
        }
        // luon ghi de: DTO la body cua /send-email nen client khong duoc tu dat khoa de chan email cua nguoi khac
        email.setDedupKey(UUID.randomUUID().toString());
        // gan request id hien tai de log cua notification noi lai duoc voi request da gui email
        String requestId = MDC.get(LogContext.MDC_REQUEST_ID);
        if (requestId == null) {
            emailSenderKafkaTemplate.send(notificationEmailSender, email.getDedupKey(), email);
            return;
        }
        ProducerRecord<String, EmailSenderRequestDto> record =
                new ProducerRecord<>(notificationEmailSender, email.getDedupKey(), email);
        record.headers().add(LogContext.HEADER_REQUEST_ID, requestId.getBytes(StandardCharsets.UTF_8));
        emailSenderKafkaTemplate.send(record);
    }
}
