package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.example.filesharing.entities.models.StorageGcEntity;
import org.example.filesharing.repositories.MetadataRepo;
import org.example.filesharing.services.StoredObjectService;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.Collection;

@Service
@RequiredArgsConstructor
public class StoredObjectServiceImpl implements StoredObjectService {

    private final MongoTemplate mongoTemplate;
    private final MetadataRepo metadataRepo;

    @Override
    public void release(Collection<String> objectNames) {
        objectNames.stream()
                .filter(StringUtils::isNotNullOrBlank)
                .distinct()
                .filter(name -> !metadataRepo.existsByObjectName(name))
                .forEach(name -> mongoTemplate.upsert(
                        Query.query(Criteria.where("_id").is(name)),
                        new Update().set("markedAt", Instant.now()),
                        StorageGcEntity.class));
    }

    @Override
    public void retain(Collection<String> objectNames) {
        if (objectNames.isEmpty()) {
            return;
        }
        mongoTemplate.remove(Query.query(Criteria.where("_id").in(objectNames)), StorageGcEntity.class);
    }
}
