package com.file.service.filesharing.core.logging;

import org.apache.kafka.clients.CommonClientConfigs;
import org.apache.kafka.clients.producer.ProducerConfig;
import org.apache.kafka.common.config.SaslConfigs;
import org.apache.kafka.common.security.plain.PlainLoginModule;
import org.apache.kafka.common.serialization.StringSerializer;
import org.springframework.boot.autoconfigure.AutoConfiguration;
import org.springframework.boot.autoconfigure.condition.ConditionalOnClass;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.autoconfigure.kafka.KafkaProperties;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.core.env.Environment;
import org.springframework.kafka.core.DefaultKafkaProducerFactory;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.Map;

/**
 * KpiPublisher dung ProducerFactory rieng, KHONG dang ky KafkaTemplate lam bean:
 * neu co, KafkaAutoConfiguration se bo template mac dinh ma JobResultRelay dang dung.
 */
@AutoConfiguration(afterName = "org.springframework.boot.autoconfigure.kafka.KafkaAutoConfiguration")
@ConditionalOnClass(KafkaTemplate.class)
@ConditionalOnProperty(prefix = "filesharing.log-kpi", name = "enabled", havingValue = "true", matchIfMissing = true)
@ConditionalOnProperty("spring.kafka.bootstrap-servers")
@EnableConfigurationProperties({KpiProperties.class, KafkaProperties.class})
public class LoggingAutoConfiguration {

    @Bean(destroyMethod = "close")
    public KpiPublisher kpiPublisher(KpiProperties props, KafkaProperties kafkaProps, Environment env) {
        Map<String, Object> cfg = kafkaProps.buildProducerProperties(null);
        cfg.put(ProducerConfig.KEY_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        cfg.put(ProducerConfig.VALUE_SERIALIZER_CLASS_CONFIG, StringSerializer.class);
        // gui KPI loi thi bo nhanh, khong giu thread gui lau nhu template nghiep vu
        cfg.put(ProducerConfig.MAX_BLOCK_MS_CONFIG, 1000);
        cfg.put(ProducerConfig.REQUEST_TIMEOUT_MS_CONFIG, 5000);
        cfg.put(ProducerConfig.DELIVERY_TIMEOUT_MS_CONFIG, 10000);
        if (env.getProperty("kafka.authen", Boolean.class, false)) {
            cfg.put(CommonClientConfigs.SECURITY_PROTOCOL_CONFIG, "SASL_PLAINTEXT");
            cfg.put(SaslConfigs.SASL_MECHANISM, "PLAIN");
            cfg.put(SaslConfigs.SASL_JAAS_CONFIG, String.format("%s required username=\"%s\" password=\"%s\";",
                    PlainLoginModule.class.getName(), env.getProperty("kafka.username"), env.getProperty("kafka.password")));
        }
        DefaultKafkaProducerFactory<String, String> factory = new DefaultKafkaProducerFactory<>(cfg);
        return new KpiPublisher(new KafkaTemplate<>(factory), props,
                env.getProperty("spring.application.name", "filesharing"), 60_000L, factory::destroy);
    }
}
