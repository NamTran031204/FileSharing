package org.example.filesharing.jobs.scheduled;

import com.file.service.filesharing.core.entity.models.AssetEntity;
import com.file.service.filesharing.core.entity.models.MetadataEntity;
import com.file.service.filesharing.core.entity.models.ProcessingJobEntity;
import com.file.service.filesharing.core.entity.models.ProjectEntity;
import com.file.service.filesharing.core.enums.ProcessingJobStatus;
import com.file.service.filesharing.core.enums.ProjectStatus;
import com.mongodb.ConnectionString;
import com.mongodb.client.MongoClient;
import com.mongodb.client.MongoClients;
import io.minio.ListObjectsArgs;
import io.minio.MinioClient;
import io.minio.RemoveObjectArgs;
import io.minio.Result;
import io.minio.messages.Item;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.Mockito;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** Chi chay tren database filesharing_it. Thieu IT_MONGO_URI thi fail, khong skip. MinIO la mock. */
class ProjectTrashJobIT {
    private static final String F = "files-b", T = "thumb-b", P = "preview-b", H = "hls-b";
    private static MongoClient client;
    private static MongoTemplate mongo;
    private MinioClient minio;
    private final List<String> removed = new ArrayList<>();
    private String failKey;
    private final Instant now = Instant.parse("2026-11-28T01:00:00Z");

    @BeforeAll
    static void connect() {
        String uri = System.getenv("IT_MONGO_URI");
        assertNotNull(uri, "thieu bien moi truong IT_MONGO_URI");
        ConnectionString cs = new ConnectionString(uri);
        assertEquals("filesharing_it", cs.getDatabase(), "IT chi duoc chay tren database filesharing_it");
        client = MongoClients.create(cs);
        mongo = new MongoTemplate(client, cs.getDatabase());
    }

    @AfterAll
    static void close() {
        client.close();
    }

    @BeforeEach
    void setUp() throws Exception {
        for (String c : List.of("projects", "asset", "metadata", "processing_jobs")) mongo.dropCollection(c);
        removed.clear();
        failKey = null;
        minio = mock(MinioClient.class);
        Mockito.doAnswer(inv -> {
            RemoveObjectArgs a = inv.getArgument(0);
            String k = a.bucket() + ":" + a.object();
            if (k.equals(failKey)) throw new RuntimeException("boom");
            removed.add(k);
            return null;
        }).when(minio).removeObject(any(RemoveObjectArgs.class));
        when(minio.listObjects(any(ListObjectsArgs.class))).thenAnswer(inv -> {
            ListObjectsArgs a = inv.getArgument(0);
            List<Result<Item>> out = new ArrayList<>();
            if (H.equals(a.bucket())) {
                for (String n : List.of("master.m3u8", "seg0.ts")) {
                    Item it = mock(Item.class);
                    when(it.objectName()).thenReturn(a.prefix() + n);
                    out.add(new Result<>(it));
                }
            }
            return out;
        });
    }

    private ProjectTrashJob job(String mode) {
        return new ProjectTrashJob(mongo, minio, F, T, P, H, mode, 30);
    }

    private void project(String id, ProjectStatus st, boolean active, Instant trashedAt) {
        ProjectEntity p = new ProjectEntity();
        p.setProjectId(id);
        p.setStatus(st);
        p.setIsActive(active);
        p.setTrashedAt(trashedAt);
        mongo.insert(p);
    }

    private ProjectEntity get(String id) {
        return mongo.findById(id, ProjectEntity.class);
    }

    private void meta(String fileId, String objectName, String projectId, String assetId) {
        mongo.insert(MetadataEntity.builder().fileId(fileId).objectName(objectName)
                .projectId(projectId).assetId(assetId).build());
    }

    private void asset(String id, String projectId) {
        mongo.insert(AssetEntity.builder().assetId(id).projectId(projectId).build());
    }

    private void jobDoc(String id, String metadataId, ProcessingJobStatus st) {
        mongo.insert(ProcessingJobEntity.builder().jobId(id).metadataId(metadataId).status(st).build());
    }

    private Set<String> expectedFor(String name) {
        return Set.of(F + ":" + name, T + ":" + name, P + ":" + name, P + ":" + name + ".exif.json",
                H + ":" + name + "/master.m3u8", H + ":" + name + "/seg0.ts");
    }

    private Query restoreQuery(String id) {
        return Query.query(Criteria.where("_id").is(id).and("status").is(ProjectStatus.ARCHIVED).and("isActive").is(true));
    }

    private Update restoreUpdate() {
        return new Update().set("status", ProjectStatus.ACTIVE).set("isTrash", false)
                .unset("trashedAt").unset("statusBeforeTrash");
    }

    @Test
    void autoDeleteOnlyOldTrashedProjects() {
        project("old", ProjectStatus.ARCHIVED, true, now.minus(Duration.ofDays(31)));
        project("recent", ProjectStatus.ARCHIVED, true, now.minus(Duration.ofDays(29)));
        project("notime", ProjectStatus.ARCHIVED, true, null);
        var s = job("on").runOnce(now);
        assertEquals(1, s.autoDeleted());
        assertFalse(get("old").getIsActive());
        assertTrue(get("recent").getIsActive());
        assertTrue(get("notime").getIsActive());
    }

    @Test
    void raceRestoreBeforeJobKeepsProjectAlive() {
        project("p", ProjectStatus.ARCHIVED, true, now.minus(Duration.ofDays(31)));
        assertEquals(1, mongo.updateFirst(restoreQuery("p"), restoreUpdate(), ProjectEntity.class).getMatchedCount());
        job("on").runOnce(now);
        assertTrue(get("p").getIsActive());
        assertEquals(ProjectStatus.ACTIVE, get("p").getStatus());
    }

    @Test
    void raceJobBeforeRestoreMakesRestoreMatchNothing() {
        project("p", ProjectStatus.ARCHIVED, true, now.minus(Duration.ofDays(31)));
        job("on").runOnce(now);
        assertEquals(0, mongo.updateFirst(restoreQuery("p"), restoreUpdate(), ProjectEntity.class).getMatchedCount());
        assertFalse(get("p").getIsActive());
    }

    @Test
    void purgeRemovesAllBucketsForBothVersionLinks() {
        project("p1", ProjectStatus.ARCHIVED, false, now.minus(Duration.ofDays(40)));
        asset("a1", "p1");
        meta("v1", "o1.mp4", "p1", null);
        meta("v2", "o2.mp4", null, "a1");
        var s = job("on").runOnce(now);
        Set<String> exp = new HashSet<>(expectedFor("o1.mp4"));
        exp.addAll(expectedFor("o2.mp4"));
        assertEquals(exp, Set.copyOf(removed));
        assertEquals(12, removed.size());
        assertEquals(1, s.purged());
        assertNotNull(get("p1").getStoragePurgedAt());
        assertEquals(2, s.deletedByBucket().get(F));
        assertEquals(4, s.deletedByBucket().get(H));
    }

    @Test
    void sharedObjectNameWithOtherProjectIsKept() {
        project("p1", ProjectStatus.ARCHIVED, false, null);
        project("p2", ProjectStatus.ACTIVE, true, null);
        meta("v1", "shared.png", "p1", null);
        meta("v2", "own.png", "p1", null);
        meta("v3", "shared.png", "p2", null);
        job("on").runOnce(now);
        assertEquals(expectedFor("own.png"), Set.copyOf(removed));
        assertNotNull(get("p1").getStoragePurgedAt());
    }

    @Test
    void otherProjectObjectsAreNeverRemoved() {
        project("p1", ProjectStatus.ARCHIVED, false, null);
        project("p2", ProjectStatus.ACTIVE, true, null);
        project("p3", ProjectStatus.ARCHIVED, true, now.minus(Duration.ofDays(1)));
        meta("v1", "mine.png", "p1", null);
        meta("v2", "other.png", "p2", null);
        meta("v3", "trashed.png", "p3", null);
        job("on").runOnce(now);
        assertTrue(removed.stream().noneMatch(k -> k.contains("other.png") || k.contains("trashed.png")));
        assertFalse(removed.isEmpty());
    }

    @Test
    void pendingJobsCancelledAndPurgeProceeds() {
        project("p1", ProjectStatus.ARCHIVED, false, null);
        meta("v1", "o.png", "p1", null);
        jobDoc("j1", "v1", ProcessingJobStatus.PENDING);
        job("on").runOnce(now);
        ProcessingJobEntity j = mongo.findById("j1", ProcessingJobEntity.class);
        assertEquals(ProcessingJobStatus.CANCELLED, j.getStatus());
        assertNotNull(j.getCompletedAt());
        assertFalse(j.getResult().getSuccess());
        assertEquals("CANCELLED", j.getResult().getErrorMessage());
        assertEquals(6, removed.size());
        assertNotNull(get("p1").getStoragePurgedAt());
    }

    @Test
    void processingJobBlocksPurge() {
        project("p1", ProjectStatus.ARCHIVED, false, null);
        meta("v1", "o.png", "p1", null);
        meta("v2", "o2.png", "p1", null);
        jobDoc("j1", "v1", ProcessingJobStatus.PENDING);
        jobDoc("j2", "v2", ProcessingJobStatus.PROCESSING);
        var s = job("on").runOnce(now);
        assertTrue(removed.isEmpty());
        assertNull(get("p1").getStoragePurgedAt());
        assertEquals(1, s.skippedProcessing());
        assertEquals(ProcessingJobStatus.PROCESSING, mongo.findById("j2", ProcessingJobEntity.class).getStatus());
    }

    @Test
    void removeFailureLeavesNoPurgedFlag() {
        project("p1", ProjectStatus.ARCHIVED, false, null);
        meta("v1", "o.png", "p1", null);
        failKey = T + ":o.png";
        var s = job("on").runOnce(now);
        assertNull(get("p1").getStoragePurgedAt());
        assertEquals(1, s.failed());
        assertEquals(0, s.purged());
    }

    @Test
    void dryRunTouchesNothing() throws Exception {
        project("old", ProjectStatus.ARCHIVED, true, now.minus(Duration.ofDays(31)));
        project("p1", ProjectStatus.ARCHIVED, false, null);
        meta("v1", "o.png", "p1", null);
        jobDoc("j1", "v1", ProcessingJobStatus.PENDING);
        var s = job("dry-run").runOnce(now);
        Mockito.verify(minio, Mockito.never()).removeObject(any(RemoveObjectArgs.class));
        assertTrue(get("old").getIsActive());
        assertNull(get("p1").getStoragePurgedAt());
        assertEquals(ProcessingJobStatus.PENDING, mongo.findById("j1", ProcessingJobEntity.class).getStatus());
        assertEquals(1, s.autoDeleted());
        assertEquals(1, s.deletedByBucket().get(F));
        assertEquals(2, s.deletedByBucket().get(P));
        assertEquals(2, s.deletedByBucket().get(H));
    }

    @Test
    void offReadsNothing() {
        MongoTemplate spy = mock(MongoTemplate.class);
        new ProjectTrashJob(spy, minio, F, T, P, H, "off", 30).runOnce(now);
        Mockito.verifyNoInteractions(spy);
        Mockito.verifyNoInteractions(minio);
    }

    @Test
    void rerunAfterPurgeDoesNotRescan() {
        project("p1", ProjectStatus.ARCHIVED, false, null);
        meta("v1", "o.png", "p1", null);
        job("on").runOnce(now);
        int first = removed.size();
        assertTrue(first > 0);
        var s = job("on").runOnce(now.plusSeconds(60));
        assertEquals(first, removed.size());
        assertEquals(0, s.purged());
    }
}
