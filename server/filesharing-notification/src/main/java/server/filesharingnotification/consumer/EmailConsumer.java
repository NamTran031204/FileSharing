package server.filesharingnotification.consumer;

import com.file.service.filesharing.core.enums.EmailDeliveryResult;
import com.file.service.filesharing.core.logging.KpiPublisher;
import com.file.service.filesharing.core.logging.KpiRecord;
import com.file.service.filesharing.core.logging.LogContext;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.kafka.support.Acknowledgment;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.lang.Nullable;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.stereotype.Component;
import server.filesharingnotification.entity.dto.EmailSenderRequestDto;
import server.filesharingnotification.service.EmailRequestProcessor;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@Slf4j
@Component
public class EmailConsumer {

    private final EmailRequestProcessor processor;
    private final KpiPublisher kpiPublisher; // null khi tat KPI

    public EmailConsumer(EmailRequestProcessor processor, @Nullable KpiPublisher kpiPublisher) {
        this.processor = processor;
        this.kpiPublisher = kpiPublisher;
    }

    // required = false: message null (tombstone) vao validator -> DLQ ngay thay vi loi convert bi retry.
    // Chi ack khi process tra ve binh thuong; exception di ra cho error handler (retry hoac DLQ).
    @KafkaListener(
            topics = "${kafka.topics.notification_email_sender:notification_email_sender}",
            groupId = "${spring.kafka.consumer.group-id:notification}",
            containerFactory = "kafkaListenerContainerFactory"
    )
    public void consume(@Payload(required = false) EmailSenderRequestDto messages,
                        Acknowledgment acknowledgment,
                        @Header(name = LogContext.HEADER_REQUEST_ID, required = false) Object requestIdHeader,
                        @Header(name = KafkaHeaders.RECEIVED_KEY, required = false) String key) {
        String requestId = resolveRequestId(requestIdHeader, key);
        if (requestId != null) {
            MDC.put(LogContext.MDC_REQUEST_ID, requestId);
        }
        Instant start = Instant.now();
        EmailDeliveryResult outcome = EmailDeliveryResult.FAILED;
        Throwable failure = null;
        try {
            outcome = processor.process(messages);
            acknowledgment.acknowledge();
            log.info("Message acknowledged");
        } catch (RuntimeException e) {
            failure = e;
            throw e;
        } finally {
            publishKpi(messages, requestId, key, start, outcome, failure);
            MDC.remove(LogContext.MDC_REQUEST_ID);
        }
    }

    // header X-Request-Id den dang byte[] (producer ghi raw); khong hop le thi dung key cua message
    private static String resolveRequestId(Object header, String key) {
        String fromHeader = header instanceof byte[] b ? new String(b, StandardCharsets.UTF_8)
                : header == null ? null : header.toString();
        if (LogContext.isValidRequestId(fromHeader)) {
            return fromHeader;
        }
        return LogContext.isValidRequestId(key) ? key : null;
    }

    private void publishKpi(EmailSenderRequestDto msg, String requestId, String key, Instant start,
                            EmailDeliveryResult outcome, Throwable failure) {
        if (kpiPublisher == null) {
            return;
        }
        try {
            Instant end = Instant.now();
            if (!end.isAfter(start)) {
                end = start.plusMillis(1);
            }
            boolean failed = failure != null || outcome == EmailDeliveryResult.FAILED;
            // chi ghi ten lop exception: message cua JavaMail co the chua dia chi nguoi nhan
            KpiRecord rec = KpiRecord.builder()
                    .transactionType(KpiRecord.TYPE_EMAIL)
                    .requestId(requestId)
                    .transactionId(key)
                    .actionName(msg != null && msg.getType() != null ? msg.getType().name() : "UNKNOWN")
                    .threadName(Thread.currentThread().getName())
                    .startTime(start)
                    .endTime(end)
                    .duration(Duration.between(start, end).toMillis())
                    .transactionStatus(failed ? 1 : 0)
                    .errorCode(failure != null ? failure.getClass().getSimpleName() : null)
                    .errorDescription(failure != null ? failure.getClass().getSimpleName() : null)
                    .dataExtend(Map.of("outcome", failure != null ? EmailDeliveryResult.FAILED.name() : outcome.name()))
                    .build();
            kpiPublisher.publish(rec);
        } catch (Throwable t) {
            log.warn("khong dung duoc ban ghi KPI EMAIL: {}", t.getClass().getSimpleName());
        }
    }
}
