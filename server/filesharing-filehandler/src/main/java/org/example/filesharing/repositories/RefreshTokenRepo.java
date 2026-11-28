package org.example.filesharing.repositories;

import org.example.filesharing.entities.models.RefreshTokenEntity;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

@Repository
public interface RefreshTokenRepo extends MongoRepository<RefreshTokenEntity, String> {
    // chi dung cho logout (khong can nguyen tu); rotation dung MongoTemplate.findAndRemove
    void deleteByJti(String jti);
}
