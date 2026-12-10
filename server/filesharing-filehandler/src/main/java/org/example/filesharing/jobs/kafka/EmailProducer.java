package org.example.filesharing.jobs.kafka;

import org.example.filesharing.entities.dtos.file.EmailSenderRequestDto;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.i18n.LocaleContextHolder;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.stereotype.Component;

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
        emailSenderKafkaTemplate.send(notificationEmailSender, email.getDedupKey(), email);
    }
}
