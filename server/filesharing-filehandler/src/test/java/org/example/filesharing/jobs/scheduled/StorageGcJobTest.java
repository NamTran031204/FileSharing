package org.example.filesharing.jobs.scheduled;

import org.example.filesharing.entities.models.StorageGcEntity;
import org.example.filesharing.repositories.MetadataRepo;
import org.example.filesharing.services.impl.StorageObjectCleaner;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class StorageGcJobTest {

    private static final Instant NOW = Instant.parse("2026-12-21T10:00:00Z");
    private static final StorageObjectCleaner.Key A = new StorageObjectCleaner.Key("files", "obj");
    private static final StorageObjectCleaner.Key B = new StorageObjectCleaner.Key("hls", "obj/seg");

    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final MetadataRepo metadataRepo = mock(MetadataRepo.class);
    private final StorageObjectCleaner cleaner = mock(StorageObjectCleaner.class);
    private final StorageGcJob job = new StorageGcJob(mongo, metadataRepo, cleaner, true, Duration.ofHours(1));

    @BeforeEach
    void setUp() throws Exception {
        when(mongo.find(any(Query.class), eq(StorageGcEntity.class)))
                .thenReturn(List.of(new StorageGcEntity("obj", NOW.minus(Duration.ofHours(2)))));
        when(cleaner.keysOf("obj")).thenReturn(List.of(A, B));
        when(cleaner.remove(any())).thenReturn(true);
    }

    @Test
    void onlyCandidatesOlderThanGraceAreLoaded() {
        job.runOnce(NOW);

        ArgumentCaptor<Query> query = ArgumentCaptor.forClass(Query.class);
        verify(mongo).find(query.capture(), eq(StorageGcEntity.class));
        org.bson.Document markedAt = (org.bson.Document) query.getValue().getQueryObject().get("markedAt");
        assertEquals(NOW.minus(Duration.ofHours(1)), markedAt.get("$lt"));
    }

    @Test
    void unreferencedObjectIsRemovedEverywhereThenForgotten() {
        job.runOnce(NOW);

        verify(cleaner).remove(A);
        verify(cleaner).remove(B);
        verify(mongo).remove(any(Query.class), eq(StorageGcEntity.class));
    }

    @Test
    void referencedAgainObjectIsKept() {
        when(metadataRepo.existsByObjectName("obj")).thenReturn(true);

        job.runOnce(NOW);

        verify(cleaner, never()).remove(any());
        verify(mongo).remove(any(Query.class), eq(StorageGcEntity.class));
    }

    @Test
    void candidateStaysWhenOneKeyFails() {
        when(cleaner.remove(B)).thenReturn(false);

        job.runOnce(NOW);

        verify(mongo, never()).remove(any(Query.class), eq(StorageGcEntity.class));
    }

    @Test
    void disabledJobDoesNothing() {
        new StorageGcJob(mongo, metadataRepo, cleaner, false, Duration.ofHours(1)).runOnce(NOW);

        verifyNoInteractions(mongo, cleaner);
    }
}
