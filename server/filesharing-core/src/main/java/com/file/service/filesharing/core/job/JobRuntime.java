package com.file.service.filesharing.core.job;

import com.file.service.filesharing.core.entity.models.ProcessingJobEntity;
import com.file.service.filesharing.core.entity.models.processing.JobErrorEntry;
import com.file.service.filesharing.core.enums.ProcessingJobType;
import com.file.service.filesharing.core.job.exception.PermanentJobException;
import com.file.service.filesharing.core.job.exception.TransientJobException;
import com.file.service.filesharing.core.entity.models.processing.JobResourceUsage;
import com.file.service.filesharing.core.logging.KpiRecord;
import com.file.service.filesharing.core.logging.LogContext;
import org.slf4j.MDC;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.LinkedHashMap;
import java.util.function.Consumer;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Stream;

/** Chay 1 lan thu cua 1 job da claim: workspace, input, process, upload, finalize co fence. */
@Slf4j
public class JobRuntime {
    private final JobStore store;
    private final JobStorage storage;
    private final JobRuntimeProperties props;
    private final WorkerIdentity identity;
    // nhan ban ghi KPI cua moi attempt; no-op khi tat KPI
    private final Consumer<KpiRecord> kpiSink;
    private final Map<ProcessingJobType, JobExecutor> executors = new EnumMap<>(ProcessingJobType.class);

    private static class LeaseLostException extends Exception {
    }

    public JobRuntime(JobStore store, JobStorage storage, JobRuntimeProperties props,
                      WorkerIdentity identity, List<JobExecutor> all) {
        this(store, storage, props, identity, all, r -> {
        });
    }

    public JobRuntime(JobStore store, JobStorage storage, JobRuntimeProperties props,
                      WorkerIdentity identity, List<JobExecutor> all, Consumer<KpiRecord> kpiSink) {
        this.kpiSink = kpiSink;
        this.store = store;
        this.storage = storage;
        this.props = props;
        this.identity = identity;
        for (ProcessingJobType t : props.getJobTypes()) {
            JobExecutor ex = all.stream().filter(e -> e.supportedTypes().contains(t)).findFirst()
                    .orElseThrow(() -> new IllegalStateException("job-runtime.job-types co " + t + " nhung khong co JobExecutor ho tro"));
            executors.put(t, ex);
        }
        if (executors.isEmpty()) {
            throw new IllegalStateException("job-runtime.job-types rong");
        }
    }

    public void run(ProcessingJobEntity job) {
        String attemptId = job.getAttemptId();
        String jobId = job.getJobId();
        // chup setting LIVE mot lan, ca job dung chung gia tri nay
        JobRuntimeProperties.Snapshot snap = props.snapshot();
        Path ws = Path.of(props.getWorkspaceDir()).resolve(attemptId);
        JobExecutor executor = executors.get(job.getJobType());
        LeaseHeartbeat hb = new LeaseHeartbeat(store, job, identity.workerId(),
                props.getLeaseDuration().toMillis()).start();
        AttemptScope scope = null;
        AttemptMetrics metrics = new AttemptMetrics();
        Instant startedAt = Instant.now();
        // outcome gan o tung nhanh; giu error neu Error/Throwable thoat ra truoc khi nhanh nao kip gan
        String outcome = "error";
        MDC.put(LogContext.MDC_JOB_ID, jobId);
        MDC.put(LogContext.MDC_ATTEMPT_ID, attemptId);
        MDC.put(LogContext.MDC_JOB_TYPE, String.valueOf(job.getJobType()));
        MDC.put(LogContext.MDC_WORKER_ID, identity.workerId());
        log.info("bat dau job={} attempt={} worker={} type={}", jobId, attemptId, identity.workerId(), job.getJobType());
        try {
            Files.createDirectories(ws);
            String bucket = props.getInputBucket();
            // Quy tac 1: input khong ton tai hoac 0 byte -> permanent, chung cho moi worker
            long size = storage.stat(bucket, job.getObjectName());
            if (size == 0) throw new PermanentJobException("file input 0 byte");
            boolean stream = executor.inputMode() == InputMode.STREAM;
            String url = stream ? storage.presignGet(bucket, job.getObjectName(), snap.presignTtl()) : null;
            Path file = stream ? null : ws.resolve("input").resolve(localInputName(job.getObjectName()));
            JobContext ctx = new JobContext(job, ws, url, file, hb, metrics);
            if (!stream) {
                try (JobContext.Stage st = ctx.stage("fetch", 0, 30)) {
                    long n = storage.download(bucket, job.getObjectName(), file, size,
                            b -> ctx.progress((double) b / size, "FETCH " + mb(b) + "/" + mb(size) + " MB"), hb::isLost);
                    metrics.bytesIn(n);
                }
            }
            JobExecution result = executor.process(ctx);
            checkLease(hb);
            scope = result.attemptScope();
            int total = result.outputs().size();
            try (JobContext.Stage st = ctx.stage("upload", ctx.percent(), JobContext.MAX_PERCENT)) {
                long out = storage.uploadAll(result.outputs(), snap.uploadBatchSize(), hb::isLost,
                        done -> ctx.progress((double) done / total, "UPLOAD " + done + "/" + total));
                metrics.bytesOut(out);
            }
            checkLease(hb);
            if (store.finalizeSucceeded(job, result, metrics.toUsage(attemptId))) {
                if (scope != null) storage.removeLosingAttempts(scope, attemptId);
                log.info("hoan tat job={} attempt={}", jobId, attemptId);
                log.info(metrics.logLine(job, "success"));
                outcome = "success";
            } else {
                throw new LeaseLostException();
            }
        } catch (LeaseLostException e) {
            log.warn("fencing reject: job={} attempt={} mat lease, bo ket qua", jobId, attemptId);
            cleanupScope(scope, attemptId);
            outcome = "fencing_reject";
        } catch (PermanentJobException e) {
            if (hb.isLost()) {
                lostLease(job, scope);
                outcome = "fencing_reject";
            } else {
                outcome = fail(job, JobErrorEntry.Kind.PERMANENT, e.getMessage(), e.getDetail(), true, scope, metrics, snap);
            }
        } catch (TransientJobException e) {
            if (hb.isLost()) {
                lostLease(job, scope);
                outcome = "fencing_reject";
            } else {
                outcome = fail(job, JobErrorEntry.Kind.TRANSIENT, e.getMessage(), e.getDetail(), false, scope, metrics, snap);
            }
        } catch (Exception e) {
            if (hb.isLost()) {
                lostLease(job, scope);
                outcome = "fencing_reject";
            } else {
                log.error("job={} attempt={} loi khong du kien", jobId, attemptId, e);
                outcome = fail(job, JobErrorEntry.Kind.TRANSIENT, String.valueOf(e.getMessage()), null, false, scope, metrics, snap);
            }
        } finally {
            hb.stop();
            deleteRecursively(ws);
            // diem phat KPI duy nhat cua attempt
            emitKpi(job, metrics, startedAt, outcome);
            MDC.remove(LogContext.MDC_JOB_ID);
            MDC.remove(LogContext.MDC_ATTEMPT_ID);
            MDC.remove(LogContext.MDC_JOB_TYPE);
            MDC.remove(LogContext.MDC_WORKER_ID);
        }
    }

    private void emitKpi(ProcessingJobEntity job, AttemptMetrics metrics, Instant startedAt, String outcome) {
        try {
            Instant end = Instant.now();
            if (!end.isAfter(startedAt)) end = startedAt.plusMillis(1);
            JobResourceUsage u = metrics.toUsage(job.getAttemptId());
            Map<String, Object> extra = new LinkedHashMap<>();
            extra.put("outcome", outcome);
            extra.put("metadataId", job.getMetadataId());
            extra.put("workerId", identity.workerId());
            extra.put("wallSeconds", u.getWallSeconds());
            extra.put("stages", u.getStages());
            extra.put("bytesIn", u.getBytesIn());
            extra.put("bytesOut", u.getBytesOut());
            extra.put("mediaSeconds", u.getMediaSeconds());
            extra.put("pixels", u.getPixels());
            extra.put("toolRuns", u.getToolRuns());
            boolean ok = "success".equals(outcome);
            kpiSink.accept(KpiRecord.builder()
                    .transactionType(KpiRecord.TYPE_JOB)
                    .transactionId(job.getJobId())
                    .sessionId(job.getAttemptId())
                    .actionName(String.valueOf(job.getJobType()))
                    .threadName(Thread.currentThread().getName())
                    .startTime(startedAt)
                    .endTime(end)
                    .duration(Duration.between(startedAt, end).toMillis())
                    .transactionStatus(ok ? 0 : 1)
                    .errorCode(ok ? null : outcome)
                    .dataExtend(extra)
                    .build());
        } catch (Throwable t) {
            log.warn("khong dung duoc ban ghi KPI JOB: {}", t.getClass().getSimpleName());
        }
    }

    // Ten file input trong workspace: source.<ext>. Ten nguoi dung dat (xuong dong, '[', '-if'...) khong bao gio
    // di vao dong lenh cong cu. ext chi nhan [a-z0-9]{1,8}, khong khop thi bo duoi.
    static String localInputName(String objectName) {
        String n = objectName == null ? "" : objectName;
        String base = n.substring(Math.max(n.lastIndexOf('/'), n.lastIndexOf('\\')) + 1);
        int dot = base.lastIndexOf('.');
        String ext = dot < 0 ? "" : base.substring(dot + 1).toLowerCase(Locale.ROOT);
        return ext.matches("[a-z0-9]{1,8}") ? "source." + ext : "source";
    }

    private void lostLease(ProcessingJobEntity job, AttemptScope scope) {
        log.warn("fencing reject: job={} attempt={} mat lease giua chung, bo ket qua", job.getJobId(), job.getAttemptId());
        cleanupScope(scope, job.getAttemptId());
    }

    private void checkLease(LeaseHeartbeat hb) throws LeaseLostException {
        if (hb.isLost()) throw new LeaseLostException();
    }

    private static long mb(long bytes) {
        return bytes / (1024 * 1024);
    }

    private String fail(ProcessingJobEntity job, JobErrorEntry.Kind kind, String message, String detail,
                      boolean permanent, AttemptScope scope, AttemptMetrics metrics,
                      JobRuntimeProperties.Snapshot snap) {
        cleanupScope(scope, job.getAttemptId());
        int rc = job.getRetryCount() == null ? 0 : job.getRetryCount();
        int max = job.getMaxRetries() == null ? snap.maxRetries() : job.getMaxRetries();
        JobErrorEntry err = JobErrorEntry.builder().attemptId(job.getAttemptId()).workerId(identity.workerId())
                .at(Instant.now()).kind(kind).message(JobStore.trim(message)).detail(detail).build();
        boolean ok;
        boolean dead = permanent || rc + 1 >= max;
        if (dead) {
            ok = store.finalizeDeadLetter(job, err, metrics.toUsage(job.getAttemptId()));
            log.error("DEAD_LETTER job={} attempt={} kind={} loi={}", job.getJobId(), job.getAttemptId(), kind, message);
        } else {
            ok = store.finalizeRetry(job, err, metrics.toUsage(job.getAttemptId()));
            log.warn("retry job={} attempt={} lan={} loi={}", job.getJobId(), job.getAttemptId(), rc + 1, message);
        }
        if (!ok) {
            log.warn("fencing reject khi finalize loi: job={} attempt={}", job.getJobId(), job.getAttemptId());
            return "fencing_reject";
        }
        log.info(metrics.logLine(job, dead ? "dead_letter" : "retry"));
        return dead ? "dead_letter" : "retry";
    }

    private void cleanupScope(AttemptScope scope, String attemptId) {
        if (scope != null) storage.removeAttempt(scope, attemptId);
    }

    private static void deleteRecursively(Path dir) {
        if (!Files.exists(dir)) return;
        try (Stream<Path> s = Files.walk(dir)) {
            s.sorted(Comparator.reverseOrder()).forEach(p -> p.toFile().delete());
        } catch (IOException e) {
            log.warn("xoa workspace {} that bai: {}", dir, e.getMessage());
        }
    }

    // Don workspace mo coi cu hon job.workspace-cleanup-age (JVM chet giua chung)
    @Scheduled(cron = "0 0 3 * * *")
    public void cleanupStaleWorkspaces() {
        Path root = Path.of(props.getWorkspaceDir());
        if (!Files.isDirectory(root)) return;
        Instant limit = Instant.now().minus(props.getWorkspaceCleanupAge());
        try (Stream<Path> s = Files.list(root)) {
            s.filter(p -> {
                try {
                    return Files.getLastModifiedTime(p).toInstant().isBefore(limit);
                } catch (IOException e) {
                    return false;
                }
            }).forEach(JobRuntime::deleteRecursively);
        } catch (IOException e) {
            log.warn("don workspace cu loi: {}", e.getMessage());
        }
    }
}
