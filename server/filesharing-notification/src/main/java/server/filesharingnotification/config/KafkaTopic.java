package server.filesharingnotification.config;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.config.TopicConfig;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

import java.time.Duration;

@Configuration
public class KafkaTopic {

    @Value(value = "${kafka.topics.notification_email_sender}")
    private String notificationEmailSender;

    @Value(value = "${kafka.topics.notification_email_sender_dlq:notification_email_sender.dlq}")
    private String notificationEmailSenderDlq;

    @Bean
    public NewTopic emailSenderDlqTopic() {
        return TopicBuilder.name(notificationEmailSenderDlq)
                .partitions(1)
                .replicas(1)
                .config(TopicConfig.RETENTION_MS_CONFIG, String.valueOf(Duration.ofDays(7).toMillis()))
                .build();
    }

    @Bean
    public NewTopic forbiddenTransportScanTopic() {
        return TopicBuilder.name(notificationEmailSender)
                .partitions(1)    // 8 partition
                .replicas(1)      // 1 bản sao (dev). Production: 3.
                .build();
    }
}
