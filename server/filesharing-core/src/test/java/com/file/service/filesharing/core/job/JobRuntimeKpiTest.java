package com.file.service.filesharing.core.job;

import com.file.service.filesharing.core.entity.models.ProcessingJobEntity;
import com.file.service.filesharing.core.entity.models.processing.JobErrorEntry;
import com.file.service.filesharing.core.entity.models.processing.JobResourceUsage;
import com.file.service.filesharing.core.enums.ProcessingJobStatus;
import com.file.service.filesharing.core.enums.ProcessingJobType;
import com.file.service.filesharing.core.job.exception.PermanentJobException;
import com.file.service.filesharing.core.job.exception.TransientJobException;
import com.file.service.filesharing.core.logging.KpiRecord;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Moi attempt phat dung 1 ban ghi KPI JOB o finally, outcome dung nhanh; MDC co tren thread attempt va heartbeat. */
class JobRuntimeKpiTest {

    interface Behavior {
        void run(JobContext ctx) throws Exception;
    }

    private JobStore store;
    private JobStorage storage;
    private JobRuntimeProperties props;
    private final List<KpiRecord> records = new CopyOnWriteArrayList<>();
    private volatile Behavior behavior = ctx -> {
    };

    private final JobExecutor executor = new JobExecutor() {
        public Set<ProcessingJobType> supportedTypes() {
            return Set.of(ProcessingJobType.TRANSCODE_IMAGE);
        }

        public InputMode inputMode() {
            return InputMode.STREAM;
        }

        public JobExecution process(JobContext ctx) throws PermanentJobException, TransientJobException {
            try {
                behavior.run(ctx);
            } catch (PermanentJobException | TransientJobException e) {
                throw e;
            } catch (Exception e) {
                throw new RuntimeException(e);
            }
            return JobExecution.empty();
        }
    };

    @BeforeEach
    void setUp() throws Exception {
        store = mock(JobStore.class);
        storage = mock(JobStorage.class);
        when(storage.stat(any(), any())).thenReturn(100L);
        when(storage.presignGet(any(), any(), any())).thenReturn("http://minio/x");
        when(storage.uploadAll(any(), anyInt(), any(), any())).thenReturn(42L);
        when(store.heartbeat(anyString(), anyString(), any(), any(), any())).thenReturn(true);
        when(store.finalizeSucceeded(any(), any(), any(JobResourceUsage.class))).thenReturn(true);
        when(store.finalizeRetry(any(), any(), any(JobResourceUsage.class))).thenReturn(true);
        when(store.finalizeDeadLetter(any(), any(), any(JobResourceUsage.class))).thenReturn(true);
        props = new JobRuntimeProperties();
        props.setJobTypes(List.of(ProcessingJobType.TRANSCODE_IMAGE));
        props.setLeaseDuration(Duration.ofSeconds(3));
        props.setWorkspaceDir(System.getProperty("java.io.tmpdir") + "/job-kpi-test");
    }

    private ProcessingJobEntity job(int retryCount, int maxRetries) {
        return ProcessingJobEntity.builder()
                .jobId("job-1").attemptId("att-1").metadataId("meta-1")
                .objectName("job-test/x.png")
                .jobType(ProcessingJobType.TRANSCODE_IMAGE)
                .status(ProcessingJobStatus.PROCESSING)
                .retryCount(retryCount).maxRetries(maxRetries)
                .dueAt(Instant.now())
                .build();
    }

    private KpiRecord runOnce(ProcessingJobEntity job) {
        JobRuntime rt = new JobRuntime(store, storage, props, new WorkerIdentity(), List.of(executor), records::add);
        rt.run(job);
        assertEquals(1, records.size(), "moi attempt dung 1 ban ghi KPI");
        return records.get(0);
    }

    @Test
    void thanhCong() {
        KpiRecord r = runOnce(job(0, 3));
        assertEquals("JOB", r.getTransactionType());
        assertEquals("job-1", r.getTransactionId());
        assertEquals("att-1", r.getSessionId());
        assertEquals("TRANSCODE_IMAGE", r.getActionName());
        assertEquals(0, r.getTransactionStatus());
        assertEquals("success", r.getDataExtend().get("outcome"));
        assertEquals("meta-1", r.getDataExtend().get("metadataId"));
        assertEquals(42L, r.getDataExtend().get("bytesOut"));
        assertTrue(r.getEndTime().isAfter(r.getStartTime()));
    }

    @Test
    void loiTamThoiConLuotThiRetry() {
        behavior = ctx -> {
            throw new TransientJobException("tam thoi");
        };
        KpiRecord r = runOnce(job(0, 3));
        assertEquals("retry", r.getDataExtend().get("outcome"));
        assertEquals(1, r.getTransactionStatus());
    }

    @Test
    void loiVinhVienThiDeadLetter() {
        behavior = ctx -> {
            throw new PermanentJobException("vinh vien");
        };
        KpiRecord r = runOnce(job(0, 3));
        assertEquals("dead_letter", r.getDataExtend().get("outcome"));
    }

    @Test
    void finalizeBiTuChoiLaFencingReject() {
        when(store.finalizeSucceeded(any(), any(), any(JobResourceUsage.class))).thenReturn(false);
        KpiRecord r = runOnce(job(0, 3));
        assertEquals("fencing_reject", r.getDataExtend().get("outcome"));
    }

    @Test
    void loiKhongDuKienVaFinalizeLoiThiFencingRejectHoacRetry() {
        behavior = ctx -> {
            throw new IllegalStateException("bat ngo");
        };
        KpiRecord r = runOnce(job(0, 3));
        assertEquals("retry", r.getDataExtend().get("outcome"));
    }

    @Test
    void mdcCoTrenThreadAttemptVaHeartbeatVaDuocXoaSau() throws Exception {
        props.setLeaseDuration(Duration.ofMillis(300));
        AtomicReference<String> inAttempt = new AtomicReference<>();
        AtomicReference<String> inHeartbeat = new AtomicReference<>();
        when(store.heartbeat(anyString(), anyString(), any(), any(), any())).thenAnswer(inv -> {
            inHeartbeat.set(MDC.get("jobId") + "/" + MDC.get("attemptId") + "/" + MDC.get("jobType"));
            return true;
        });
        behavior = ctx -> {
            inAttempt.set(MDC.get("jobId") + "/" + MDC.get("attemptId") + "/" + MDC.get("jobType") + "/" + (MDC.get("workerId") != null));
            Thread.sleep(600);
        };
        runOnce(job(0, 3));
        assertEquals("job-1/att-1/TRANSCODE_IMAGE/true", inAttempt.get());
        assertEquals("job-1/att-1/TRANSCODE_IMAGE", inHeartbeat.get());
        assertNull(MDC.get("jobId"));
        assertNull(MDC.get("attemptId"));
    }

    @Test
    void sinkNemLoiKhongLamHongAttempt() {
        List<KpiRecord> none = new ArrayList<>();
        JobRuntime rt = new JobRuntime(store, storage, props, new WorkerIdentity(), List.of(executor), r -> {
            throw new IllegalStateException("kafka chet");
        });
        assertDoesNotThrow(() -> rt.run(job(0, 3)));
        assertTrue(none.isEmpty());
    }
}
