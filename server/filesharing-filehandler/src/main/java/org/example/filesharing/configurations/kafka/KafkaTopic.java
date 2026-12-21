package org.example.filesharing.configurations.kafka;

import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.internals.Topic;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.kafka.config.TopicBuilder;

@Configuration
public class KafkaTopic {

    @Value(value = "${kafka.topics.notification_email_sender}")
    private String notificationEmailSender;

    @Value(value = "${kafka.topics.job_result_topic}")
    private String jobResultTopic;

    @Bean
    public NewTopic emailSenderTopic() {
        return TopicBuilder.name(notificationEmailSender)
                .partitions(1)
                .replicas(1)      // 1 bản sao (dev). Production: 3.
                .build();
    }

    @Bean
    public NewTopic jobResultTopic() {
        return TopicBuilder.name(jobResultTopic)
                .partitions(1)
                .replicas(1)
                .build();
    }

    @Bean
    @ConditionalOnProperty(prefix = "filesharing.log-kpi", name = "enabled", matchIfMissing = true)
    public NewTopic logKpiTopic(@Value("${filesharing.log-kpi.topic:log_kpi_topic}") String topic) {
        return TopicBuilder.name(topic).partitions(1).replicas(1).build();
    }

    @Bean
    @ConditionalOnProperty(prefix = "filesharing.log-kpi", name = "enabled", matchIfMissing = true)
    public NewTopic logKpiDlqTopic(@Value("${filesharing.log-kpi.dlq-topic:log_kpi_topic.dlq}") String topic) {
        return TopicBuilder.name(topic).partitions(1).replicas(1).build();
    }
}
