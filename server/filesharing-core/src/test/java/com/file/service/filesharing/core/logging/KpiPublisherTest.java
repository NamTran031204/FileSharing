package com.file.service.filesharing.core.logging;

import org.junit.jupiter.api.Test;
import org.springframework.kafka.core.KafkaTemplate;

import java.time.Instant;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class KpiPublisherTest {

    @SuppressWarnings("unchecked")
    private final KafkaTemplate<String, String> template = mock(KafkaTemplate.class);

    private static KpiRecord rec() {
        return KpiRecord.builder().transactionType("HTTP").requestId("r1").startTime(Instant.now()).build();
    }

    private static KpiProperties props(int queue) {
        KpiProperties p = new KpiProperties();
        p.setQueueSize(queue);
        return p;
    }

    @Test
    void guiLenTopicVoiKeyRequestIdVaDienEventId() throws Exception {
        when(template.send(any(String.class), any(String.class), any(String.class))).thenReturn(CompletableFuture.completedFuture(null));
        KpiPublisher pub = new KpiPublisher(template, props(10), "svc");
        KpiRecord r = rec();
        pub.publish(r);
        verify(template, timeout(2000)).send(eq("log_kpi_topic"), eq("r1"), any(String.class));
        assertNotNull(r.getEventId());
        assertEquals("svc", r.getServiceCode());
        assertEquals("filesharing", r.getApplicationCode());
        pub.close();
    }

    @Test
    void jobDungJobIdLamKey() {
        when(template.send(any(String.class), any(String.class), any(String.class))).thenReturn(CompletableFuture.completedFuture(null));
        KpiPublisher pub = new KpiPublisher(template, props(10), "svc");
        pub.publish(KpiRecord.builder().transactionType("JOB").transactionId("job-9").requestId("x").startTime(Instant.now()).build());
        verify(template, timeout(2000)).send(eq("log_kpi_topic"), eq("job-9"), any(String.class));
        pub.close();
    }

    @Test
    void kafkaNemLoiThiKhongNemRaVaTangBoDem() {
        when(template.send(any(String.class), any(String.class), any(String.class))).thenThrow(new IllegalStateException("kafka chet"));
        KpiPublisher pub = new KpiPublisher(template, props(10), "svc");
        assertDoesNotThrow(() -> pub.publish(rec()));
        long end = System.currentTimeMillis() + 2000;
        while (pub.droppedCount() == 0 && System.currentTimeMillis() < end) {
            Thread.onSpinWait();
        }
        assertEquals(1, pub.droppedCount());
        pub.close();
    }

    @Test
    void kafkaTreoThiPublishTraVeNhanhVaHangDoiDayThiBo() throws Exception {
        CountDownLatch block = new CountDownLatch(1);
        when(template.send(any(String.class), any(String.class), any(String.class))).thenAnswer(inv -> {
            block.await(5, TimeUnit.SECONDS);
            return CompletableFuture.completedFuture(null);
        });
        KpiPublisher pub = new KpiPublisher(template, props(2), "svc");
        long t0 = System.nanoTime();
        for (int i = 0; i < 20; i++) {
            pub.publish(rec());
        }
        long ms = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - t0);
        assertTrue(ms < 50, "publish phai tra ve nhanh, mat " + ms + "ms");
        // 1 dang gui + 2 trong hang doi, con lai bi bo
        assertTrue(pub.droppedCount() >= 15, "dropped=" + pub.droppedCount());
        block.countDown();
        pub.close();
    }
}
