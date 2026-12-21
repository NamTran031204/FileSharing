package org.example.filesharing.services.impl;

import org.example.filesharing.entities.models.StorageGcEntity;
import org.example.filesharing.repositories.MetadataRepo;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.UpdateDefinition;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class StoredObjectServiceImplTest {

    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final MetadataRepo metadataRepo = mock(MetadataRepo.class);
    private final StoredObjectServiceImpl service = new StoredObjectServiceImpl(mongo, metadataRepo);

    @Test
    void releaseDoesNotMarkAnObjectStillReferenced() {
        when(metadataRepo.existsByObjectName("shared")).thenReturn(true);

        service.release(List.of("shared"));

        verifyNoInteractions(mongo);
    }

    @Test
    void releaseMarksAnUnreferencedObjectOnce() {
        service.release(List.of("orphan", "orphan"));

        var query = org.mockito.ArgumentCaptor.forClass(Query.class);
        verify(mongo).upsert(query.capture(), any(UpdateDefinition.class), eq(StorageGcEntity.class));
        assertEquals("orphan", query.getValue().getQueryObject().get("_id"));
    }
}
