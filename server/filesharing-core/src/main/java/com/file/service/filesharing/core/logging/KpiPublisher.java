package com.file.service.filesharing.core.logging;

import lombok.extern.slf4j.Slf4j;
import org.springframework.kafka.core.KafkaTemplate;

import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Gui KPI len Kafka bat dong bo. Khong bao gio nem exception hay cho Kafka tren thread cua nguoi goi:
 * hang doi day hoac gui loi thi bo ban ghi, cong bo dem va WARN toi da 1 dong moi warnIntervalMs.
 */
@Slf4j
public class KpiPublisher {

    private final KafkaTemplate<String, String> template;
    private final KpiProperties props;
    private final String serviceCode;
    private final long warnIntervalMs;
    private final Runnable onClose;
    private final ThreadPoolExecutor executor;

    private final AtomicLong dropped = new AtomicLong();
    private final AtomicLong droppedAtLastWarn = new AtomicLong();
    private volatile long lastWarnAt = System.nanoTime() - TimeUnit.DAYS.toNanos(1);

    public KpiPublisher(KafkaTemplate<String, String> template, KpiProperties props, String serviceCode) {
        this(template, props, serviceCode, 60_000L, null);
    }

    KpiPublisher(KafkaTemplate<String, String> template, KpiProperties props, String serviceCode,
                 long warnIntervalMs, Runnable onClose) {
        this.template = template;
        this.props = props;
        this.serviceCode = serviceCode;
        this.warnIntervalMs = warnIntervalMs;
        this.onClose = onClose;
        this.executor = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(Math.max(1, props.getQueueSize())), r -> {
            Thread t = new Thread(r, "kpi-publisher");
            t.setDaemon(true);
            return t;
        });
    }

    public KpiProperties properties() {
        return props;
    }

    /** Template rieng cua KPI (khong la bean); consumer dung de gui DLQ. */
    public KafkaTemplate<String, String> template() {
        return template;
    }

    public long droppedCount() {
        return dropped.get();
    }

    public void publish(KpiRecord record) {
        try {
            if (record.getEventId() == null) {
                record.setEventId(UUID.randomUUID().toString());
            }
            record.setApplicationCode("filesharing");
            record.setServiceCode(serviceCode);
            executor.execute(() -> send(record));
        } catch (Throwable t) {
            drop();
        }
    }

    private void send(KpiRecord record) {
        try {
            String json = KpiCodec.toJson(record);
            template.send(props.getTopic(), key(record), json).whenComplete((res, err) -> {
                if (err != null) {
                    drop();
                }
            });
        } catch (Throwable t) {
            drop();
        }
    }

    private static String key(KpiRecord r) {
        String k = KpiRecord.TYPE_JOB.equals(r.getTransactionType()) ? r.getTransactionId() : r.getRequestId();
        return k != null ? k : r.getEventId();
    }

    private void drop() {
        dropped.incrementAndGet();
        long now = System.nanoTime();
        long last = lastWarnAt;
        if (now - last >= TimeUnit.MILLISECONDS.toNanos(warnIntervalMs)) {
            synchronized (this) {
                if (now - lastWarnAt >= TimeUnit.MILLISECONDS.toNanos(warnIntervalMs)) {
                    lastWarnAt = now;
                    long total = dropped.get();
                    long since = total - droppedAtLastWarn.getAndSet(total);
                    log.warn("bo ban ghi KPI (kafka loi hoac hang doi day): {} ban ghi tu lan canh bao truoc, tong {}", since, total);
                }
            }
        }
    }

    public void close() {
        executor.shutdownNow();
        if (onClose != null) {
            onClose.run();
        }
    }
}
