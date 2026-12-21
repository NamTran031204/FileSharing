package org.example.filesharing.jobs.scheduled;

import lombok.extern.slf4j.Slf4j;
import org.example.filesharing.entities.models.StorageGcEntity;
import org.example.filesharing.repositories.MetadataRepo;
import org.example.filesharing.services.impl.StorageObjectCleaner;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;

/** Xoa object MinIO da bi danh dau qua thoi gian cho, sau khi kiem tra lai khong con metadata nao dung. */
@Slf4j
@Component
public class StorageGcJob {

    private final MongoTemplate mongo;
    private final MetadataRepo metadataRepo;
    private final StorageObjectCleaner cleaner;
    private final boolean enabled;
    private final Duration grace;

    public StorageGcJob(MongoTemplate mongo,
                        MetadataRepo metadataRepo,
                        StorageObjectCleaner cleaner,
                        @Value("${storage.gc.enabled:true}") boolean enabled,
                        @Value("${storage.gc.grace:3600s}") Duration grace) {
        this.mongo = mongo;
        this.metadataRepo = metadataRepo;
        this.cleaner = cleaner;
        this.enabled = enabled;
        this.grace = grace;
    }

    @Scheduled(fixedDelayString = "${storage.gc.interval:600s}")
    public void run() {
        runOnce(Instant.now());
    }

    public void runOnce(Instant now) {
        if (!enabled) {
            return;
        }
        Query expired = Query.query(Criteria.where("markedAt").lt(now.minus(grace)));
        for (StorageGcEntity candidate : mongo.find(expired, StorageGcEntity.class)) {
            try {
                collect(candidate.getObjectName());
            } catch (Exception e) {
                // mot object loi khong duoc lam dung ca vong quet
                log.warn("Storage GC failed for object {}: {}", candidate.getObjectName(), e.getMessage());
            }
        }
    }

    private void collect(String objectName) throws Exception {
        // kiem tra lai ngay truoc khi xoa: copy co the vua tham chieu lai
        if (!metadataRepo.existsByObjectName(objectName)) {
            boolean clean = true;
            for (StorageObjectCleaner.Key key : cleaner.keysOf(objectName)) {
                clean &= cleaner.remove(key);
            }
            if (!clean) {
                return;
            }
        }
        mongo.remove(Query.query(Criteria.where("_id").is(objectName)), StorageGcEntity.class);
    }
}
