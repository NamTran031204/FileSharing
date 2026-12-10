package server.filesharingnotification.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.util.backoff.BackOffExecution;
import server.filesharingnotification.service.EmailRejectedException;
import server.filesharingnotification.service.InvalidEmailException;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;

class KafkaConsumerConfigTest {

    @Test
    void backOff_haiBonTamGiayRoiDungSauBaLanThuLai() {
        BackOffExecution execution = KafkaConsumerConfig.backOff().start();
        List<Long> waits = new ArrayList<>();
        long next;
        while ((next = execution.nextBackOff()) != BackOffExecution.STOP) {
            waits.add(next);
        }

        assertEquals(List.of(2_000L, 4_000L, 8_000L), waits);
    }

    @Test
    void loiVinhVienVaoDlqNgay_loiKetNoiDuocThuLai() {
        DefaultErrorHandler handler = KafkaConsumerConfig.errorHandler((record, error) -> { });

        // removeClassification tra FALSE cho lop da khai "khong thu lai", null cho lop chua khai (mac dinh thu lai)
        assertEquals(Boolean.FALSE, handler.removeClassification(EmailRejectedException.class));
        assertEquals(Boolean.FALSE, handler.removeClassification(InvalidEmailException.class));
        assertEquals(Boolean.FALSE, handler.removeClassification(DeserializationException.class));
        assertNull(handler.removeClassification(IllegalStateException.class));
    }

    @Test
    void offsetDuocCommitSauKhiVaoDlq() {
        DefaultErrorHandler handler = KafkaConsumerConfig.errorHandler((record, error) -> { });

        assertEquals(Boolean.TRUE, ReflectionTestUtils.getField(handler, "commitRecovered"));
    }

    @Test
    void dlqTopic_giuBayNgay_motPartition() {
        NewTopic dlq = ((KafkaTopic) newTopicConfig()).emailSenderDlqTopic();

        assertEquals("notification_email_sender.dlq", dlq.name());
        assertEquals(1, dlq.numPartitions());
        assertEquals(String.valueOf(7L * 24 * 60 * 60 * 1000), dlq.configs().get("retention.ms"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void containerFactory_giuAckManualVaDatErrorHandler() {
        KafkaConsumerConfig config = new KafkaConsumerConfig();
        ReflectionTestUtils.setField(config, "bootstrapAddress", "localhost:9092");
        ReflectionTestUtils.setField(config, "kafkaGroupId", "notification");
        ReflectionTestUtils.setField(config, "autoOffsetReset", "latest");
        ReflectionTestUtils.setField(config, "concurrency", 1);

        var factory = config.kafkaListenerContainerFactory(mock(KafkaTemplate.class), mock(KafkaTemplate.class),
                "notification_email_sender.dlq");

        assertEquals("MANUAL", factory.getContainerProperties().getAckMode().name());
        assertInstanceOf(DefaultErrorHandler.class, ReflectionTestUtils.getField(factory, "commonErrorHandler"));
    }

    private Object newTopicConfig() {
        KafkaTopic topic = new KafkaTopic();
        ReflectionTestUtils.setField(topic, "notificationEmailSenderDlq", "notification_email_sender.dlq");
        return topic;
    }
}
