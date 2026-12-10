package server.filesharingnotification.config;

import lombok.extern.slf4j.Slf4j;
import org.apache.kafka.clients.CommonClientConfigs;
import org.apache.kafka.clients.consumer.ConsumerConfig;
import org.apache.kafka.common.config.SaslConfigs;
import org.apache.kafka.common.security.plain.PlainLoginModule;
import org.apache.kafka.common.serialization.StringDeserializer;
import org.apache.kafka.common.TopicPartition;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.ConcurrentKafkaListenerContainerFactory;
import org.springframework.kafka.core.ConsumerFactory;
import org.springframework.kafka.core.DefaultKafkaConsumerFactory;
import org.springframework.kafka.core.KafkaOperations;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.listener.ConsumerRecordRecoverer;
import org.springframework.kafka.listener.ContainerProperties;
import org.springframework.kafka.listener.DeadLetterPublishingRecoverer;
import org.springframework.kafka.listener.DefaultErrorHandler;
import org.springframework.kafka.support.serializer.DeserializationException;
import org.springframework.kafka.support.serializer.ErrorHandlingDeserializer;
import org.springframework.kafka.support.serializer.JsonDeserializer;
import org.springframework.util.backoff.ExponentialBackOff;
import server.filesharingnotification.entity.dto.EmailSenderRequestDto;
import server.filesharingnotification.service.EmailRejectedException;
import server.filesharingnotification.service.InvalidEmailException;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Configuration
public class KafkaConsumerConfig {

    @Value(value = "${spring.kafka.bootstrap-servers}")
    private String bootstrapAddress;

    @Value(value = "${kafka.username}")
    private String kafkaUserName;

    @Value(value = "${kafka.password}")
    private String kafkaPassword;

    @Value(value = "${kafka.authen:true}")
    private boolean kafkaAuthen;

    @Value(value = "${spring.kafka.consumer.group-id}")
    private String kafkaGroupId;

    @Value(value = "${spring.kafka.consumer.enable-auto-commit:false}")
    private boolean enableAutoCommit;

    @Value(value = "${spring.kafka.consumer.auto-offset-reset:latest}")
    private String autoOffsetReset;

    @Value(value = "${spring.kafka.listener.concurrency:1}")
    private Integer concurrency;

    @Bean
    public ConsumerFactory<String, EmailSenderRequestDto> consumerFactory() {
        Map<String, Object> props = configProps();
        return new DefaultKafkaConsumerFactory<>(props);
    }

    // lan thu lai: 2s, 4s, 8s (3 lan) roi vao DLQ, giong wifi EmailKafkaConfig
    static final long BACKOFF_INITIAL_MS = 2_000L;
    static final double BACKOFF_MULTIPLIER = 2.0;
    static final int BACKOFF_MAX_ATTEMPTS = 3;

    @Bean
    public ConcurrentKafkaListenerContainerFactory<String, EmailSenderRequestDto> kafkaListenerContainerFactory(
            @Qualifier("emailDlqJsonKafkaTemplate") KafkaTemplate<Object, Object> dlqJsonTemplate,
            @Qualifier("emailDlqBytesKafkaTemplate") KafkaTemplate<String, byte[]> dlqBytesTemplate,
            @Value("${kafka.topics.notification_email_sender_dlq:notification_email_sender.dlq}") String dlqTopic) {
        ConcurrentKafkaListenerContainerFactory<String, EmailSenderRequestDto> factory = new ConcurrentKafkaListenerContainerFactory<>();
        factory.setConsumerFactory(consumerFactory());
        factory.getContainerProperties().setAckMode(ContainerProperties.AckMode.MANUAL);
        factory.setConcurrency(concurrency);

        // ban ghi khong parse duoc: recoverer gui lai byte[] goc nen can template byte[], khong phai JSON
        Map<Class<?>, KafkaOperations<?, ?>> templates = new LinkedHashMap<>();
        templates.put(byte[].class, dlqBytesTemplate);
        templates.put(Object.class, dlqJsonTemplate);
        // partition -1: de producer tu chon, khong phu thuoc so partition cua topic goc
        DeadLetterPublishingRecoverer recoverer = new DeadLetterPublishingRecoverer(templates,
                (record, ex) -> new TopicPartition(dlqTopic, -1));
        factory.setCommonErrorHandler(errorHandler(recoverer));
        return factory;
    }

    static DefaultErrorHandler errorHandler(ConsumerRecordRecoverer recoverer) {
        DefaultErrorHandler handler = new DefaultErrorHandler(recoverer, backOff());
        handler.addNotRetryableExceptions(DeserializationException.class, InvalidEmailException.class,
                EmailRejectedException.class);
        // ack mode MANUAL: sau khi recoverer day vao DLQ thi container phai tu commit offset, neu khong se bi doc lai
        handler.setCommitRecovered(true);
        return handler;
    }

    static ExponentialBackOff backOff() {
        ExponentialBackOff backOff = new ExponentialBackOff(BACKOFF_INITIAL_MS, BACKOFF_MULTIPLIER);
        backOff.setMaxAttempts(BACKOFF_MAX_ATTEMPTS);
        return backOff;
    }

    private Map<String, Object> configProps() {
        Map<String, Object> props = new HashMap<>();
        props.put(ConsumerConfig.BOOTSTRAP_SERVERS_CONFIG, bootstrapAddress);

        props.put(ConsumerConfig.GROUP_ID_CONFIG, kafkaGroupId);

        props.put(ConsumerConfig.KEY_DESERIALIZER_CLASS_CONFIG, StringDeserializer.class);
        // Use ErrorHandlingDeserializer to surface serialization errors as recoverable
        props.put(ConsumerConfig.VALUE_DESERIALIZER_CLASS_CONFIG, ErrorHandlingDeserializer.class);
        props.put(ErrorHandlingDeserializer.VALUE_DESERIALIZER_CLASS, JsonDeserializer.class);
        props.put(JsonDeserializer.VALUE_DEFAULT_TYPE, EmailSenderRequestDto.class);
        props.put(JsonDeserializer.TRUSTED_PACKAGES, "server.filesharingnotification.entity.dto,org.example.filesharing.entities.dtos.file");
        props.put(JsonDeserializer.USE_TYPE_INFO_HEADERS, false);
        props.put(JsonDeserializer.REMOVE_TYPE_INFO_HEADERS, false);

        props.put(ConsumerConfig.ENABLE_AUTO_COMMIT_CONFIG, enableAutoCommit);
        props.put(ConsumerConfig.AUTO_OFFSET_RESET_CONFIG, autoOffsetReset);

        if (kafkaAuthen) {
            props.put(CommonClientConfigs.SECURITY_PROTOCOL_CONFIG, "SASL_PLAINTEXT");
            props.put(SaslConfigs.SASL_MECHANISM, "PLAIN");
            props.put(SaslConfigs.SASL_JAAS_CONFIG, String.format(
                    "%s required username=\"%s\" password=\"%s\";",
                    PlainLoginModule.class.getName(), kafkaUserName, kafkaPassword
            ));
        }

        // === TIMEOUT CONFIGS cho gửi email ===
        // Session timeout: thời gian tối đa không nhận heartbeat trước khi consumer bị kick
        props.put(ConsumerConfig.SESSION_TIMEOUT_MS_CONFIG, "120000"); // 2 phút (tăng từ 30s)

        // Heartbeat interval: gửi heartbeat mỗi 10s để Kafka biết consumer vẫn sống
        props.put(ConsumerConfig.HEARTBEAT_INTERVAL_MS_CONFIG, "10000"); // 10 giây

        // Max poll interval: thời gian tối đa giữa 2 lần poll (xử lý message)
        props.put(ConsumerConfig.MAX_POLL_INTERVAL_MS_CONFIG, "600000"); // 10 phút cho email chậm

        // Poll 1 message mỗi lần để tránh xử lý đồng thời nhiều email
        props.put(ConsumerConfig.MAX_POLL_RECORDS_CONFIG, 1);

        return props;
    }
}
