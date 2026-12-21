package org.example.filesharing.repositories;

import com.file.service.filesharing.core.entity.models.AssetEntity;
import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface AssetRepo extends MongoRepository<AssetEntity, String> {
	long countByFolderIdAndIsActiveTrue(String folderId);

	List<AssetEntity> findByFolderIdInAndIsActiveTrue(List<String> folderIds);

	List<AssetEntity> findByProjectIdAndIsActiveTrueAndIsTrashFalse(String projectId);

}
