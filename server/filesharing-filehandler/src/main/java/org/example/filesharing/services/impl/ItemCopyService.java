package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.*;
import com.file.service.filesharing.core.entity.models.base.EntityAuditBase;
import com.file.service.filesharing.core.entity.models.folder.FolderStats;
import com.file.service.filesharing.core.entity.models.project.ProjectStats;
import com.file.service.filesharing.core.enums.AssetStatus;
import com.file.service.filesharing.core.enums.AuditAction;
import com.file.service.filesharing.core.enums.AuditTargetType;
import com.file.service.filesharing.core.enums.UploadStatus;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import com.file.service.filesharing.core.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.example.filesharing.entities.dtos.auditlog.AuditLogCreateDTO;
import org.example.filesharing.entities.dtos.transfer.ItemType;
import org.example.filesharing.entities.dtos.transfer.TransferResultDto;
import org.example.filesharing.entities.dtos.transfer.TransferStatus;
import org.example.filesharing.repositories.AssetRepo;
import org.example.filesharing.repositories.FolderRepo;
import org.example.filesharing.repositories.ProjectRepo;
import org.example.filesharing.services.AccessService;
import org.example.filesharing.services.AuditLogService;
import org.example.filesharing.services.AuditService;
import org.example.filesharing.services.StoredObjectService;
import org.example.filesharing.services.baseService.BaseAuditService;
import org.example.filesharing.utils.LiveItems;
import org.example.filesharing.utils.access.Action;
import org.example.filesharing.utils.access.ResourceRef;
import org.springframework.beans.BeanUtils;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Sao chep asset/folder trong cung project. Chi ghi MongoDB: ban sao dung chung objectName (va rendition)
 * voi ban goc, khong tao job xu ly, khong mang theo grant, link, share token, review.
 */
@Service
@RequiredArgsConstructor
public class ItemCopyService extends BaseAuditService<EntityAuditBase> {

    private final AccessService accessService;
    private final ProjectRepo projectRepo;
    private final AssetRepo assetRepo;
    private final FolderRepo folderRepo;
    private final MongoTemplate mongoTemplate;
    private final StoredObjectService storedObjectService;
    private final AuditService auditService;
    private final AuditLogService auditLogService;

    /** Cac document cua mot luot sao chep, ghi sau khi doc xong nguon. */
    private static final class Batch {
        final List<FolderEntity> folders = new ArrayList<>();
        final List<AssetEntity> assets = new ArrayList<>();
        final List<MetadataEntity> versions = new ArrayList<>();
        final List<MediaRenditionEntity> renditions = new ArrayList<>();
    }

    public TransferResultDto copyAsset(String projectId, String assetId, String targetId) {
        AssetEntity source = assetRepo.findById(assetId)
                .filter(a -> projectId.equals(a.getProjectId()) && !Boolean.FALSE.equals(a.getIsActive()))
                .orElseThrow(() -> new FileBusinessException(ErrorCode.NOT_FOUND));
        accessService.require(ResourceRef.asset(assetId), Action.DOWNLOAD);
        requireUpload(projectId, targetId);
        if (Boolean.TRUE.equals(source.getIsTrash())) {
            throw new FileBusinessException(ErrorCode.NOT_FOUND);
        }
        if (mongoTemplate.exists(LiveItems.processingVersions(List.of(assetId)), MetadataEntity.class)) {
            throw new FileBusinessException(ErrorCode.ASSET_PROCESSING);
        }

        Batch batch = new Batch();
        String name = uniqueName(source.getAssetName(), true,
                n -> mongoTemplate.exists(LiveItems.assetNamed(projectId, targetId, n), AssetEntity.class));
        Map<String, String> folderMap = new HashMap<>();
        folderMap.put(source.getFolderId(), targetId);
        if (addAssets(List.of(source), folderMap, Map.of(assetId, name), batch) > 0) {
            return result(ItemType.ASSET, assetId, TransferStatus.SKIPPED).build();
        }

        save(projectId, batch);
        if (targetId != null) {
            increaseFolderStat(targetId, "assetCount");
        }
        AssetEntity copy = batch.assets.get(0);
        audit(AuditTargetType.ASSET, copy.getAssetId(), copy.getAssetName(), copy.getAssetId());
        return result(ItemType.ASSET, assetId, TransferStatus.OK).newId(copy.getAssetId()).build();
    }

    public TransferResultDto copyFolder(String projectId, String folderId, String targetId) {
        FolderEntity source = folderRepo.findById(folderId)
                .filter(f -> projectId.equals(f.getProjectId())
                        && !Boolean.FALSE.equals(f.getIsActive()) && !Boolean.TRUE.equals(f.getIsTrash()))
                .orElseThrow(() -> new FileBusinessException(ErrorCode.FOLDER_NOT_FOUND));
        accessService.require(ResourceRef.folder(folderId), Action.DOWNLOAD);
        requireUpload(projectId, targetId);

        FolderEntity target = targetId == null ? null : folderRepo.findById(targetId)
                .orElseThrow(() -> new FileBusinessException(ErrorCode.FOLDER_NOT_FOUND));
        List<String> targetAncestors = target == null || target.getAncestorIds() == null
                ? List.of() : target.getAncestorIds();
        if (folderId.equals(targetId) || targetAncestors.contains(folderId)) {
            throw new FileBusinessException(ErrorCode.FOLDER_CIRCULAR_REFERENCE);
        }
        ProjectEntity project = projectRepo.findById(projectId)
                .orElseThrow(() -> new FileBusinessException(ErrorCode.PROJECT_NOT_FOUND));

        // doc het cay nguon truoc khi ghi nen sao chep vao chinh nhanh cha khong tu lap
        List<FolderEntity> descendants = mongoTemplate.find(
                Query.query(Criteria.where("ancestorIds").is(folderId)
                        .and("isActive").ne(false).and("isTrash").ne(true)),
                FolderEntity.class);
        Batch batch = new Batch();
        Map<String, String> newIds = copyFolders(project, source, descendants, targetId, targetAncestors, batch);

        List<AssetEntity> assets = mongoTemplate.find(
                Query.query(liveAssetsIn(newIds.keySet(), projectId)), AssetEntity.class);
        int skipped = addAssets(assets, newIds, Map.of(), batch);

        Set<String> excluded = descendants.stream().map(FolderEntity::getFolderId)
                .filter(id -> !newIds.containsKey(id)).collect(Collectors.toSet());
        if (!excluded.isEmpty()) {
            skipped += excluded.size()
                    + (int) mongoTemplate.count(Query.query(liveAssetsIn(excluded, projectId)), AssetEntity.class);
        }

        countChildren(batch);
        save(projectId, batch);
        if (targetId != null) {
            increaseFolderStat(targetId, "subfoldersCount");
        }
        String copyId = newIds.get(folderId);
        audit(AuditTargetType.FOLDER, copyId, batch.folders.get(0).getFolderName(), null);
        return result(ItemType.FOLDER, folderId, TransferStatus.OK).newId(copyId).skippedCount(skipped).build();
    }

    // chi lay nhanh nguoi goi nhin thay va duoc tai; con cua folder bi loai cung bi loai
    private Map<String, String> copyFolders(ProjectEntity project, FolderEntity source, List<FolderEntity> descendants,
                                            String targetId, List<String> targetAncestors, Batch batch) {
        List<FolderEntity> all = new ArrayList<>(descendants);
        all.add(source);
        Set<String> visible = accessService.filterVisible(project, all).stream()
                .map(FolderEntity::getFolderId).collect(Collectors.toSet());

        Map<String, String> newIds = new LinkedHashMap<>();
        Map<String, List<String>> ancestors = new HashMap<>();
        String rootName = uniqueName(source.getFolderName(), false, n -> mongoTemplate.exists(
                LiveItems.folderNamed(project.getProjectId(), targetId, n), FolderEntity.class));
        add(batch, source, targetId, targetAncestors, rootName, newIds, ancestors);

        descendants.stream()
                .sorted(Comparator.comparingInt(f -> f.getAncestorIds() == null ? 0 : f.getAncestorIds().size()))
                .filter(f -> visible.contains(f.getFolderId()))
                .filter(f -> accessService.can(ResourceRef.folder(f.getFolderId()), Action.DOWNLOAD))
                .forEach(f -> {
                    String parent = newIds.get(f.getParentFolderId());
                    if (parent != null) {
                        add(batch, f, parent, ancestors.get(parent), f.getFolderName(), newIds, ancestors);
                    }
                });
        return newIds;
    }

    private void add(Batch batch, FolderEntity source, String parentId, List<String> parentAncestors, String name,
                     Map<String, String> newIds, Map<String, List<String>> ancestors) {
        List<String> chain = new ArrayList<>(parentAncestors);
        if (parentId != null) {
            chain.add(parentId);
        }
        String id = newId();
        FolderEntity copy = FolderEntity.builder()
                .folderId(id)
                .projectId(source.getProjectId())
                .parentFolderId(parentId)
                .folderName(name)
                .description(source.getDescription())
                .ancestorIds(chain)
                .level(chain.size() + 1)
                .stats(new FolderStats(0, 0, 0))
                .build();
        buildAudit(copy, true);
        batch.folders.add(copy);
        newIds.put(source.getFolderId(), id);
        ancestors.put(id, chain);
    }

    /**
     * Them ban sao cua cac asset vao batch. folderMap: folder nguon sang folder dich.
     * Tra so asset bi bo qua vi dang xu ly hoac chua co version nao upload xong.
     */
    private int addAssets(List<AssetEntity> sources, Map<String, String> folderMap, Map<String, String> names,
                          Batch batch) {
        if (sources.isEmpty()) {
            return 0;
        }
        List<String> assetIds = sources.stream().map(AssetEntity::getAssetId).toList();
        Map<String, List<MetadataEntity>> versions = mongoTemplate.find(
                        Query.query(Criteria.where("assetId").in(assetIds)
                                .and("status").is(UploadStatus.COMPLETED)
                                .and("isActive").ne(false).and("isTrash").ne(true)),
                        MetadataEntity.class).stream()
                .collect(Collectors.groupingBy(MetadataEntity::getAssetId));

        // ket qua xu ly chi ghi vao ban goc nen ban sao cua file dang xu ly se ket mai
        Set<String> processing = new HashSet<>(mongoTemplate.findDistinct(
                LiveItems.processingVersions(assetIds), "assetId", MetadataEntity.class, String.class));

        String userId = auditService.getCurrentUserId();
        String email = auditService.getCurrentUserEmail();
        Map<String, MetadataEntity> copiedVersions = new HashMap<>();
        int skipped = 0;
        for (AssetEntity source : sources) {
            List<MetadataEntity> own = versions.get(source.getAssetId());
            if (own == null || processing.contains(source.getAssetId())) {
                skipped++;
                continue;
            }
            String id = newId();
            AssetEntity copy = new AssetEntity();
            BeanUtils.copyProperties(source, copy);
            copy.setAssetId(id);
            copy.setAssetName(names.getOrDefault(source.getAssetId(), source.getAssetName()));
            copy.setFolderId(folderMap.get(source.getFolderId()));
            copy.setOwnerId(userId);
            copy.setOwnerEmail(email);
            copy.setAssetStatus(AssetStatus.DRAFT);
            copy.setLatestReviewSessionId(null);
            copy.setShareToken(null);
            copy.setShareExpiry(null);
            // versionCount giu nguyen de version upload sau nay khong trung so
            buildAudit(copy, true);
            batch.assets.add(copy);

            for (MetadataEntity version : own) {
                MetadataEntity clone = new MetadataEntity();
                BeanUtils.copyProperties(version, clone);
                clone.setFileId(newId());
                clone.setAssetId(id);
                clone.setOwnerId(userId);
                clone.setOwnerEmail(email);
                clone.setShareToken(null);
                clone.setUploadId(null);
                clone.setCurrentJobId(null);
                clone.setProcessingAttemptId(null);
                clone.setCreationTimestamp(Instant.now());
                batch.versions.add(clone);
                copiedVersions.put(version.getFileId(), clone);
            }
        }

        if (!copiedVersions.isEmpty()) {
            for (MediaRenditionEntity rendition : mongoTemplate.find(
                    Query.query(Criteria.where("metadataId").in(copiedVersions.keySet())), MediaRenditionEntity.class)) {
                MetadataEntity version = copiedVersions.get(rendition.getMetadataId());
                MediaRenditionEntity clone = new MediaRenditionEntity();
                BeanUtils.copyProperties(rendition, clone);
                clone.setRenditionId(newId());
                clone.setMetadataId(version.getFileId());
                clone.setAssetId(version.getAssetId());
                batch.renditions.add(clone);
            }
        }
        return skipped;
    }

    private void countChildren(Batch batch) {
        Map<String, FolderEntity> byId = batch.folders.stream()
                .collect(Collectors.toMap(FolderEntity::getFolderId, f -> f));
        batch.folders.forEach(f -> {
            FolderEntity parent = f.getParentFolderId() == null ? null : byId.get(f.getParentFolderId());
            if (parent != null) {
                parent.getStats().setSubfoldersCount(parent.getStats().getSubfoldersCount() + 1);
            }
        });
        batch.assets.forEach(a -> {
            FolderEntity folder = byId.get(a.getFolderId());
            if (folder != null) {
                folder.getStats().setAssetCount(folder.getStats().getAssetCount() + 1);
            }
        });
    }

    // con truoc cha sau (rendition, metadata, asset, folder): loi giua chung khong de lai item hien thi thieu file
    private void save(String projectId, Batch batch) {
        insert(batch.renditions, MediaRenditionEntity.class);
        insert(batch.versions, MetadataEntity.class);
        storedObjectService.retain(batch.versions.stream()
                .map(MetadataEntity::getObjectName).filter(StringUtils::isNotNullOrBlank).distinct().toList());
        insert(batch.assets, AssetEntity.class);
        insert(batch.folders, FolderEntity.class);

        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(projectId).and("stats").is(null)),
                new Update().set("stats", new ProjectStats(0, 0, 0, 0)), ProjectEntity.class);
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(projectId)),
                new Update().inc("stats.folderCount", batch.folders.size())
                        .inc("stats.assetCount", batch.assets.size())
                        .inc("stats.totalVersions", batch.versions.size()),
                ProjectEntity.class);
    }

    private <E> void insert(List<E> documents, Class<E> type) {
        if (!documents.isEmpty()) {
            mongoTemplate.insert(documents, type);
        }
    }

    private void increaseFolderStat(String folderId, String field) {
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(folderId).and("stats").is(null)),
                new Update().set("stats", new FolderStats(0, 0, 0)), FolderEntity.class);
        mongoTemplate.updateFirst(Query.query(Criteria.where("_id").is(folderId)),
                new Update().inc("stats." + field, 1), FolderEntity.class);
    }

    private void requireUpload(String projectId, String targetId) {
        accessService.require(targetId != null ? ResourceRef.folder(targetId) : ResourceRef.project(projectId),
                Action.UPLOAD);
    }

    private static Criteria liveAssetsIn(Collection<String> folderIds, String projectId) {
        return Criteria.where("folderId").in(folderIds).and("projectId").is(projectId)
                .and("isActive").ne(false).and("isTrash").ne(true);
    }

    // "anh.jpg" thanh "anh (1).jpg"; folder khong tach phan mo rong
    static String uniqueName(String name, boolean keepExtension, Predicate<String> taken) {
        if (!taken.test(name)) {
            return name;
        }
        int dot = keepExtension ? name.lastIndexOf('.') : -1;
        String base = dot > 0 ? name.substring(0, dot) : name;
        String extension = dot > 0 ? name.substring(dot) : "";
        int n = 1;
        String candidate;
        do {
            candidate = base + " (" + n++ + ")" + extension;
        } while (taken.test(candidate));
        return candidate;
    }

    private static String newId() {
        return new ObjectId().toHexString();
    }

    private void audit(AuditTargetType type, String id, String name, String assetId) {
        AuditLogCreateDTO dto = new AuditLogCreateDTO();
        dto.setAction(AuditAction.CREATE);
        dto.setTargetType(type);
        dto.setTargetId(id);
        dto.setTargetName(name);
        dto.setAssetId(assetId);
        auditLogService.createAuditLog(dto);
    }

    private static TransferResultDto.TransferResultDtoBuilder result(ItemType type, String id, TransferStatus status) {
        return TransferResultDto.builder().type(type).id(id).status(status);
    }
}
