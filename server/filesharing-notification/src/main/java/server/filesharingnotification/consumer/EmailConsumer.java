package server.filesharingnotification.consumer;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import server.filesharingnotification.entity.dto.EmailSenderRequestDto;
import server.filesharingnotification.service.EmailRequestProcessor;

@Slf4j
@Component
@RequiredArgsConstructor
public class EmailConsumer {

    private final EmailRequestProcessor processor;

    // required = false: message null (tombstone) vao validator -> DLQ ngay thay vi loi convert bi retry.
    // Chi ack khi process tra ve binh thuong; exception di ra cho error handler (retry hoac DLQ).
    @KafkaListener(
            topics = "${kafka.topics.notification_email_sender:notification_email_sender}",
            groupId = "${spring.kafka.consumer.group-id:notification}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consume(@Payload(required = false) EmailSenderRequestDto messages, Acknowledgment acknowledgment) {
        processor.process(messages);
        acknowledgment.acknowledge();
        log.info("Message acknowledged");
    }
}
