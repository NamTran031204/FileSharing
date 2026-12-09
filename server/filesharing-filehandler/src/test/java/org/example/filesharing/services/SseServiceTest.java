package org.example.filesharing.services;

import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Kenh SSE theo nguoi dung: tran 5 ket noi, go emitter chet. Executor chay dong bo de kiem duoc ket qua ngay. */
class SseServiceTest {

    private final SseService service = new SseService(Runnable::run);

    @Test
    void sixthConnectionReplacesOldest() {
        List<SseEmitter> emitters = new ArrayList<>();
        for (int i = 0; i < 6; i++) {
            emitters.add(service.subscribeUser("u1"));
        }

        assertEquals(5, service.userConnectionCount("u1"));
        // emitter cu nhat da bi complete sau khi nhan replaced: gui tiep thi loi
        assertThrows(IllegalStateException.class,
                () -> emitters.get(0).send(SseEmitter.event().name("x").data("{}")));
        assertDoesNotThrow(() -> emitters.get(5).send(SseEmitter.event().name("x").data("{}")));
    }

    @Test
    void concurrentSubscribeNeverExceedsCap() throws Exception {
        int threads = 20;
        ExecutorService pool = Executors.newFixedThreadPool(threads);
        CountDownLatch start = new CountDownLatch(1);
        try {
            for (int i = 0; i < threads; i++) {
                pool.execute(() -> {
                    try {
                        start.await();
                        service.subscribeUser("u1");
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                    }
                });
            }
            start.countDown();
            pool.shutdown();
            assertTrue(pool.awaitTermination(10, TimeUnit.SECONDS));
        } finally {
            pool.shutdownNow();
        }

        assertEquals(5, service.userConnectionCount("u1"));
    }

    @Test
    void deadEmitterIsRemovedAndOthersStillReceive() {
        SseEmitter dead = service.subscribeUser("u1");
        SseEmitter alive = service.subscribeUser("u1");
        dead.complete();

        service.sendToUser("u1", "notification", "{}");

        assertEquals(1, service.userConnectionCount("u1"));
        assertDoesNotThrow(() -> alive.send(SseEmitter.event().name("x").data("{}")));
    }

    @Test
    void usersAreIsolated() {
        service.subscribeUser("u1");
        service.subscribeUser("u2");

        service.sendToUser("u1", "notification", "{}");

        assertEquals(1, service.userConnectionCount("u1"));
        assertEquals(1, service.userConnectionCount("u2"));
        assertEquals(0, service.userConnectionCount("u3"));
    }

    @Test
    void heartbeatDropsDeadEmitter() {
        SseEmitter dead = service.subscribeUser("u1");
        dead.complete();

        service.heartbeat();

        assertEquals(0, service.userConnectionCount("u1"));
    }
}
