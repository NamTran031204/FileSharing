package org.example.filesharing.jobs.scheduled;

import com.file.service.filesharing.core.entity.models.AssetEntity;
import com.file.service.filesharing.core.entity.models.MetadataEntity;
import com.file.service.filesharing.core.entity.models.ProcessingJobEntity;
import com.file.service.filesharing.core.entity.models.ProjectEntity;
import com.file.service.filesharing.core.enums.ProcessingJobStatus;
import com.file.service.filesharing.core.enums.ProjectStatus;
import io.minio.ListObjectsArgs;
import io.minio.MinioClient;
import io.minio.RemoveObjectArgs;
import io.minio.Result;
import io.minio.messages.Item;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Job ban dem cho thung rac project: buoc 1 tu xoa project qua han, buoc 2 don storage project da xoa.
 * <p>
 * Che do project.trash.purge-mode: off (khong lam gi), dry-run (chi dem va log), on (ghi that).
 * Job khong xoa document MongoDB nao, chi set isActive, storagePurgedAt va huy job PENDING.
 */
@Component
@Slf4j
public class ProjectTrashJob {

    public record Summary(String mode, int autoDeleted, int purged, Map<String, Integer> deletedByBucket,
                          int skippedProcessing, int failed) {
    }

    private final MongoTemplate mongo;
    private final MinioClient minio;
    private final String filesBucket;
    private final String thumbnailBucket;
    private final String previewBucket;
    private final String hlsBucket;
    private final String purgeMode;
    private final int retentionDays;

    public ProjectTrashJob(MongoTemplate mongo,
                           MinioClient minio,
                           @Value("${minio.buckets.files}") String filesBucket,
                           @Value("${minio.buckets.thumbnails}") String thumbnailBucket,
                           @Value("${minio.buckets.image-preview}") String previewBucket,
                           @Value("${minio.buckets.hls}") String hlsBucket,
                           @Value("${project.trash.purge-mode}") String purgeMode,
                           @Value("${project.trash.retention-days}") int retentionDays) {
        this.mongo = mongo;
        this.minio = minio;
        this.filesBucket = filesBucket;
        this.thumbnailBucket = thumbnailBucket;
        this.previewBucket = previewBucket;
        this.hlsBucket = hlsBucket;
        this.purgeMode = purgeMode == null ? "off" : purgeMode.trim().toLowerCase();
        this.retentionDays = retentionDays;
    }

    @Scheduled(cron = "${project.trash.cron}")
    public void run() {
        runOnce(Instant.now());
    }

    public Summary runOnce(Instant now) {
        boolean on = "on".equals(purgeMode);
        boolean dry = "dry-run".equals(purgeMode);
        Map<String, Integer> byBucket = new LinkedHashMap<>();
        if (!on && !dry) {
            return new Summary("off", 0, 0, byBucket, 0, 0);
        }
        int autoDeleted = 0, purged = 0, skipped = 0, failed = 0;

        // buoc 1: tu xoa, 1 lenh co dieu kien nen khong de race voi khoi phuc
        Instant cutoff = now.minus(Duration.ofDays(retentionDays));
        Criteria expired = Criteria.where("status").is(ProjectStatus.ARCHIVED).and("isActive").is(true)
                .and("trashedAt").ne(null).lte(cutoff);
        if (dry) {
            autoDeleted = (int) mongo.count(new Query(expired), ProjectEntity.class);
        } else {
            autoDeleted = (int) mongo.updateMulti(new Query(expired),
                    new Update().set("isActive", false).set("updatedAt", now), ProjectEntity.class).getModifiedCount();
        }

        // buoc 2: don storage
        Query pq = Query.query(Criteria.where("isActive").is(false).and("storagePurgedAt").is(null));
        pq.fields().include("_id");
        for (ProjectEntity p : mongo.find(pq, ProjectEntity.class)) {
            String projectId = p.getProjectId();
            try {
                int res = purgeProject(projectId, now, on, byBucket);
                if (res == SKIPPED) skipped++;
                else if (res == PURGED) purged++;
                else if (res > 0) failed += res - FAILED_BASE;
            } catch (Exception e) {
                failed++;
                log.warn("Project trash purge failed for project {}: {}", projectId, e.getMessage());
            }
        }
        log.info("Project trash job: mode={}, autoDeleted={}, purged={}, deletedByBucket={}, skippedProcessing={}, failed={}",
                purgeMode, autoDeleted, purged, byBucket, skipped, failed);
        return new Summary(purgeMode, autoDeleted, purged, byBucket, skipped, failed);
    }

    private static final int PURGED = 0;
    private static final int SKIPPED = -1;
    private static final int FAILED_BASE = 1000;

    /** Tra ve PURGED, SKIPPED, hoac FAILED_BASE + so key loi. */
    private int purgeProject(String projectId, Instant now, boolean on, Map<String, Integer> byBucket) throws Exception {
        Query aq = Query.query(Criteria.where("projectId").is(projectId));
        aq.fields().include("_id");
        List<String> assetIds = mongo.find(aq, AssetEntity.class).stream().map(AssetEntity::getAssetId).toList();

        Criteria c = Criteria.where("projectId").is(projectId);
        if (!assetIds.isEmpty()) {
            c = new Criteria().orOperator(Criteria.where("projectId").is(projectId), Criteria.where("assetId").in(assetIds));
        }
        Query vq = new Query(c);
        vq.fields().include("fileId", "objectName");
        List<MetadataEntity> versions = mongo.find(vq, MetadataEntity.class);
        List<String> versionIds = versions.stream().map(MetadataEntity::getFileId).toList();

        if (!versionIds.isEmpty()) {
            if (on) {
                mongo.updateMulti(Query.query(Criteria.where("metadataId").in(versionIds)
                                .and("status").is(ProcessingJobStatus.PENDING)),
                        new Update().set("status", ProcessingJobStatus.CANCELLED).set("completedAt", now)
                                .set("result.success", false).set("result.errorMessage", "CANCELLED"),
                        ProcessingJobEntity.class);
            }
            long processing = mongo.count(Query.query(Criteria.where("metadataId").in(versionIds)
                    .and("status").is(ProcessingJobStatus.PROCESSING)), ProcessingJobEntity.class);
            if (processing > 0) return SKIPPED;
        }

        Set<String> names = new LinkedHashSet<>();
        for (MetadataEntity m : versions) {
            if (m.getObjectName() != null && !m.getObjectName().isBlank()) names.add(m.getObjectName());
        }
        // objectName con duoc version ngoai project tham chieu thi khong xoa
        if (!names.isEmpty()) {
            Query sq = Query.query(Criteria.where("objectName").in(names).and("fileId").nin(versionIds));
            sq.fields().include("objectName");
            Set<String> shared = new HashSet<>();
            for (MetadataEntity m : mongo.find(sq, MetadataEntity.class)) shared.add(m.getObjectName());
            if (!shared.isEmpty()) {
                log.warn("Project {} co {} objectName dung chung voi project khac, bo qua", projectId, shared.size());
                names.removeAll(shared);
            }
        }

        int failedKeys = 0;
        for (String name : names) {
            List<String[]> keys = new ArrayList<>();
            keys.add(new String[]{filesBucket, name});
            keys.add(new String[]{thumbnailBucket, name});
            keys.add(new String[]{previewBucket, name});
            keys.add(new String[]{previewBucket, name + ".exif.json"});
            for (Result<Item> r : minio.listObjects(ListObjectsArgs.builder()
                    .bucket(hlsBucket).prefix(name + "/").recursive(true).build())) {
                keys.add(new String[]{hlsBucket, r.get().objectName()});
            }
            for (String[] k : keys) {
                if (!on) {
                    byBucket.merge(k[0], 1, Integer::sum);
                    continue;
                }
                try {
                    minio.removeObject(RemoveObjectArgs.builder().bucket(k[0]).object(k[1]).build());
                    byBucket.merge(k[0], 1, Integer::sum);
                } catch (Exception e) {
                    failedKeys++;
                    log.warn("Remove object failed: project={}, bucket={}: {}", projectId, k[0], e.getMessage());
                }
            }
        }
        if (!on) return PURGED;
        if (failedKeys > 0) return FAILED_BASE + failedKeys;
        mongo.updateFirst(Query.query(Criteria.where("_id").is(projectId).and("isActive").is(false)
                        .and("storagePurgedAt").is(null)),
                new Update().set("storagePurgedAt", now), ProjectEntity.class);
        return PURGED;
    }
}
