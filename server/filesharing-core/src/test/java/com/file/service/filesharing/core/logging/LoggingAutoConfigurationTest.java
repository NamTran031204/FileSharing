package com.file.service.filesharing.core.logging;

import org.junit.jupiter.api.Test;
import org.springframework.boot.autoconfigure.AutoConfigurations;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.kafka.core.KafkaTemplate;

import static org.junit.jupiter.api.Assertions.*;

class LoggingAutoConfigurationTest {

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withConfiguration(AutoConfigurations.of(LoggingAutoConfiguration.class));

    @Test
    void tatBangCoThiKhongCoBean() {
        runner.withPropertyValues("spring.kafka.bootstrap-servers=localhost:9092", "filesharing.log-kpi.enabled=false")
                .run(ctx -> assertFalse(ctx.containsBean("kpiPublisher")));
    }

    @Test
    void thieuBootstrapServersThiKhongCoBeanVaContextVanKhoiDong() {
        runner.run(ctx -> {
            assertNull(ctx.getStartupFailure());
            assertFalse(ctx.containsBean("kpiPublisher"));
        });
    }

    @Test
    void duCauHinhThiCoBeanVaKhongDangKyKafkaTemplate() {
        runner.withPropertyValues("spring.kafka.bootstrap-servers=localhost:9092", "spring.application.name=svc-test")
                .run(ctx -> {
                    assertNull(ctx.getStartupFailure());
                    assertTrue(ctx.containsBean("kpiPublisher"));
                    assertEquals(0, ctx.getBeansOfType(KafkaTemplate.class).size());
                });
    }
}
