package org.example.filesharing.repositories;

import org.example.filesharing.entities.models.UserAccessTokenEntity;
import org.springframework.data.mongodb.repository.MongoRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;

@Repository
public interface UserAccessTokenRepo extends MongoRepository<UserAccessTokenEntity, String> {
    Optional<UserAccessTokenEntity> findByTokenId(String tokenId);
}
