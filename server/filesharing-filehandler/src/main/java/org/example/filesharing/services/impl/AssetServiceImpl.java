package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingKey;
import lombok.RequiredArgsConstructor;
import com.file.service.filesharing.core.entity.PageRequestDto;
import com.file.service.filesharing.core.entity.PageResult;
import org.example.filesharing.entities.dtos.asset.*;
import org.example.filesharing.entities.dtos.auditlog.AuditLogCreateDTO;
import org.example.filesharing.entities.dtos.upload.UploadSessionInitResponseDto;
import com.file.service.filesharing.core.entity.models.*;
import com.file.service.filesharing.core.entity.models.folder.FolderStats;
import com.file.service.filesharing.core.entity.models.project.ProjectStats;
import com.file.service.filesharing.core.enums.*;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import com.file.service.filesharing.core.exceptions.specException.UserBusinessException;
import org.example.filesharing.repositories.AssetRepo;
import org.example.filesharing.repositories.FolderRepo;
import org.example.filesharing.repositories.MetadataRepo;
import org.example.filesharing.repositories.ProjectRepo;
import org.example.filesharing.services.AccessService;
import org.example.filesharing.services.AssetAccessService;
import org.example.filesharing.services.AssetService;
import org.example.filesharing.services.AuditLogService;
import org.example.filesharing.services.AuditService;
import org.example.filesharing.services.StorageService;
import org.example.filesharing.services.UploadSessionService;
import org.example.filesharing.services.baseService.BaseAuditService;
import org.example.filesharing.utils.access.Action;
import org.example.filesharing.utils.access.ResourceRef;
import com.file.service.filesharing.core.utils.StringUtils;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.*;

import static com.file.service.filesharing.core.utils.StringUtils.requireNormalized;
import static com.file.service.filesharing.core.utils.StringUtils.trimToNull;

@Service
@RequiredArgsConstructor
public class AssetServiceImpl extends BaseAuditService<AssetEntity> implements AssetService {

    private final AssetRepo assetRepo;
    private final MetadataRepo metadataRepo;
    private final ProjectRepo projectRepo;
    private final FolderRepo folderRepo;
    private final MongoTemplate mongoTemplate;
    private final AuditService auditService;
    private final AuditLogService auditLogService;
    private final UploadSessionService uploadSessionService;
    private final StorageService storageService;
    private final PasswordEncoder passwordEncoder;
    private final AssetAccessService assetAccessService;
    private final AccessService accessService;

    private static final long SMALL_FILE_THRESHOLD = 8_388_608L; // 8 MiB — 01_api_contract.md §0.5

    private final RuntimeSettings settings;

    @Override
    @Transactional
    public AssetCreateResponseDto createAsset(AssetCreateRequestDto request) {
        validateCreateAssetRequest(request);

        String projectId = request.getProjectId().trim();
        ProjectEntity project = getProjectOrThrow(projectId);

        FolderEntity folder = null;
        String folderId = trimToNull(request.getFolderId());
        if (folderId != null) {
            folder = getActiveFolderOrThrow(folderId);
            ensureFolderInProject(folder, project);
            ensureFolderAccess(folder, Action.UPLOAD);
        } else {
            ensureProjectPermission(project, Action.UPLOAD);
        }

        String fileName = requireNormalized(request.getFileName(), "fileName is required");
        Optional<AssetEntity> asset;

        if (folderId != null) {
            asset = assetRepo.findByAssetNameAndFolderIdAndProjectIdAndIsActiveTrue(fileName, folderId, projectId);
        } else {
            Query query = new Query();
            query.addCriteria(Criteria.where("assetName").is(fileName));
            query.addCriteria(Criteria.where("projectId").is(projectId));
            query.addCriteria(Criteria.where("isActive").is(true));
            query.addCriteria(Criteria.where("folderId").is(null));
            asset = Optional.ofNullable(mongoTemplate.findOne(query, AssetEntity.class));
        }
        if (asset.isPresent()) {
            return createNewVersion(request, asset.get());
        }

        // tao asset moi neu chua co, asset moi version 1
        String currentUserId = auditService.getCurrentUserId();
        String currentUserEmail = auditService.getCurrentUserEmail();

        AssetEntity newAsset = AssetEntity.builder()
                .assetName(fileName)
                .description(trimToNull(request.getDescription()))
                .projectId(projectId)
                .folderId(folderId)
                .ownerId(currentUserId)
                .ownerEmail(currentUserEmail)
                .versionCount(1)
                .mediaType(MediaType.fromMime(request.getMimeType()))
                .assetStatus(AssetStatus.DRAFT)
                .build();

        buildAudit(newAsset, true);
        AssetEntity savedAsset = assetRepo.save(newAsset);

        String objectName = generateObjectName(fileName);
        MetadataEntity version = buildMetadataVersion(
            request,
            savedAsset.getAssetId(),
            savedAsset.getProjectId(),
            1,
            objectName,
            null
        );
        metadataRepo.save(version);

        UploadSessionInitResponseDto upload = initiateUploadSession(savedAsset.getAssetId(), version, request.getFileSize());

        incrementProjectAssetCount(project, 1);
        incrementProjectTotalVersions(project, 1);
        if (folder != null) {
            incrementFolderAssetCount(folder, 1);
        }

        writeAssetAuditLog(savedAsset, AuditAction.CREATE);
        writeVersionAuditLog(savedAsset.getAssetId(), 1, AuditAction.UPLOAD_NEW_VERSION);

        return AssetCreateResponseDto.builder()
                .asset(savedAsset)
                .version(version)
                .upload(upload)
                .build();
    }

    @Override
    public AssetDetailResponseDto getAssetById(String assetId) {
        AssetEntity asset = getAssetOrThrow(assetId);
        ensureAssetPermission(asset, Action.VIEW);

        MetadataEntity latestVersion = findLatestCompletedVersion(asset.getAssetId());

        return AssetDetailResponseDto.builder()
                .asset(asset)
                .latestVersion(latestVersion)
                .build();
    }

    @Override
    public PageResult<AssetSummaryDto> getAssetPage(PageRequestDto<AssetFilterRequestDto> dto) {
        PageRequestDto<AssetFilterRequestDto> pageRequest = dto != null ? dto : new PageRequestDto<>();
        AssetFilterRequestDto filter = pageRequest.getFilter();

        if (filter == null || StringUtils.isNullOrBlank(filter.getProjectId())) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "projectId is required");
        }

        ProjectEntity project = getProjectOrThrow(filter.getProjectId().trim());

        Query query = new Query();
        query.addCriteria(Criteria.where("projectId").is(project.getProjectId()));

        if (StringUtils.isNotNullOrBlank(filter.getFolderId())) {
            assetAccessService.ensureFolderAccessById(filter.getFolderId().trim(), Action.VIEW);
            query.addCriteria(Criteria.where("folderId").is(filter.getFolderId().trim()));
        } else {
            // asset o goc project chi danh cho thanh vien; nguoi chi co grant folder nhan trang rong
            if (accessService.resolve(ResourceRef.project(project.getProjectId())).role() == null) {
                return PageResult.<AssetSummaryDto>builder()
                        .totalCount(0)
                        .data(Collections.emptyList())
                        .build();
            }
            query.addCriteria(new Criteria().orOperator(
                    Criteria.where("folderId").is(null),
                    Criteria.where("folderId").exists(false)
            ));
        }

        if (filter.getMediaType() != null) {
            List<String> assetIds = findAssetIdsByMediaType(project.getProjectId(), filter.getMediaType());
            if (assetIds.isEmpty()) {
                return PageResult.<AssetSummaryDto>builder()
                        .totalCount(0)
                        .data(Collections.emptyList())
                        .build();
            }
            query.addCriteria(Criteria.where("assetId").in(assetIds));
        }

        if (filter.getAssetStatus() != null) {
            query.addCriteria(Criteria.where("assetStatus").is(filter.getAssetStatus()));
        }

        if (StringUtils.isNotNullOrBlank(filter.getOwnerId())) {
            query.addCriteria(Criteria.where("ownerId").is(filter.getOwnerId().trim()));
        }

        if (StringUtils.isNotNullOrBlank(filter.getKeyword())) {
            query.addCriteria(Criteria.where("assetName").regex(filter.getKeyword().trim(), "i"));
        }

        if (filter.getIsActive() != null) {
            query.addCriteria(Criteria.where("isActive").is(filter.getIsActive()));
        } else {
            query.addCriteria(Criteria.where("isActive").is(true));
        }

        long totalCount = mongoTemplate.count(query, AssetEntity.class);
        query.with(pageRequest.getPageRequest());
        List<AssetEntity> assets = mongoTemplate.find(query, AssetEntity.class);

        List<AssetSummaryDto> data = new ArrayList<>();
        for (AssetEntity asset : assets) {
            MetadataEntity latestVersion = findLatestCompletedVersion(asset.getAssetId());
            data.add(AssetSummaryDto.builder()
                    .asset(asset)
                    .latestVersion(latestVersion)
                    .build());
        }

        return PageResult.<AssetSummaryDto>builder()
                .totalCount(totalCount)
                .data(data)
                .build();
    }

    @Override
    @Transactional
    public AssetEntity updateAsset(AssetUpdateRequestDto request) {
        validateUpdateAssetRequest(request);

        AssetEntity asset = getAssetOrThrow(request.getAssetId().trim());
        ensureAssetPermission(asset, Action.EDIT);

        if (StringUtils.isNotNullOrBlank(request.getAssetName())) {
            asset.setAssetName(request.getAssetName().trim());
        }

        if (request.getDescription() != null) {
            asset.setDescription(trimToNull(request.getDescription()));
        }

        if (request.getShareExpiry() != null) {
            asset.setShareExpiry(request.getShareExpiry());
        }

        if (Boolean.TRUE.equals(request.getRegenerateShareToken())) {
            asset.setShareToken(passwordEncoder.encode(UUID.randomUUID().toString()));
        }

        buildAudit(asset, false);
        AssetEntity saved = assetRepo.save(asset);
        writeAssetAuditLog(saved, AuditAction.UPDATE);
        return saved;
    }

    @Override
    @Transactional
    public AssetEntity moveAsset(AssetMoveRequestDto request) {
        validateMoveRequest(request);

        AssetEntity asset = getAssetOrThrow(request.getAssetId().trim());
        ensureAssetPermission(asset, Action.EDIT);
        ProjectEntity project = getProjectOrThrow(asset.getProjectId());
        FolderEntity currentFolder = null;
        if (StringUtils.isNotNullOrBlank(asset.getFolderId())) {
            currentFolder = getActiveFolderOrThrow(asset.getFolderId());
        }

        FolderEntity targetFolder = null;
        String targetFolderId = trimToNull(request.getTargetFolderId());
        if (targetFolderId != null) {
            targetFolder = getActiveFolderOrThrow(targetFolderId);
            ensureFolderInProject(targetFolder, project);
            ensureFolderAccess(targetFolder, Action.UPLOAD);
        } else {
            ensureProjectPermission(project, Action.UPLOAD);
        }

        asset.setFolderId(targetFolderId);
        buildAudit(asset, false);
        AssetEntity saved = assetRepo.save(asset);

        if (currentFolder != null) {
            incrementFolderAssetCount(currentFolder, -1);
        }
        if (targetFolder != null) {
            incrementFolderAssetCount(targetFolder, 1);
        }

        writeAssetAuditLog(saved, AuditAction.UPDATE);
        return saved;
    }

    @Override
    @Transactional
    public void moveToTrash(String assetId) {
        AssetEntity asset = getAssetOrThrow(assetId);
        ensureAssetPermission(asset, Action.TRASH);

        if (Boolean.TRUE.equals(asset.getIsTrash())) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "asset is already in trash");
        }

        moveToTrashAudit(asset);
        assetRepo.save(asset);

        ProjectEntity project = getProjectOrThrow(asset.getProjectId());
        incrementProjectAssetCount(project, -1);

        if (StringUtils.isNotNullOrBlank(asset.getFolderId())) {
            FolderEntity folder = folderRepo.findById(asset.getFolderId()).orElse(null);
            if (folder != null && Boolean.TRUE.equals(folder.getIsActive())) {
                incrementFolderAssetCount(folder, -1);
            }
        }

        writeAssetAuditLog(asset, AuditAction.TRASH);
    }

    @Override
    @Transactional
    public void restoreFromTrash(String assetId) {
        AssetEntity asset = getAssetOrThrow(assetId);
        ensureAssetPermission(asset, Action.TRASH);

        if (!Boolean.TRUE.equals(asset.getIsTrash())) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "asset is not in trash");
        }

        FolderEntity folder = StringUtils.isNotNullOrBlank(asset.getFolderId())
                ? folderRepo.findById(asset.getFolderId()).orElse(null)
                : null;
        // folder chua con trong thung rac thi phai khoi phuc folder truoc
        if (folder != null && Boolean.TRUE.equals(folder.getIsTrash())) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "Folder is in trash, restore it first");
        }

        restoreTrashAudit(asset);
        assetRepo.save(asset);

        ProjectEntity project = getProjectOrThrow(asset.getProjectId());
        incrementProjectAssetCount(project, 1);

        if (folder != null && Boolean.TRUE.equals(folder.getIsActive())) {
            incrementFolderAssetCount(folder, 1);
        }
        writeAssetAuditLog(asset, AuditAction.RESTORE);
    }

    @Override
    @Transactional
    public void deleteAsset(String assetId) {
        AssetEntity asset = getAssetOrThrow(assetId);
        ensureAssetPermission(asset, Action.DELETE_PERMANENT);

        // asset da o thung rac thi project da bi tru luc bo vao thung rac, khong tru lan 2
        boolean wasTrash = Boolean.TRUE.equals(asset.getIsTrash());
        softDeleteAudit(asset);
        assetRepo.save(asset);

        List<MetadataEntity> versions = metadataRepo.findByAssetId(asset.getAssetId());
        Instant trashedAt = Instant.now();
        for (MetadataEntity version : versions) {
            version.setIsActive(false);
//            version.setTrashedAt(trashedAt);
        }
        if (!versions.isEmpty()) {
            metadataRepo.saveAll(versions);
        }

        if (!wasTrash) {
            incrementProjectAssetCount(getProjectOrThrow(asset.getProjectId()), -1);
        }

        if (StringUtils.isNotNullOrBlank(asset.getFolderId())) {
            FolderEntity folder = folderRepo.findById(asset.getFolderId()).orElse(null);
            if (folder != null && Boolean.TRUE.equals(folder.getIsActive())) {
                // asset tu bo thung rac: folder da bi tru roi. asset trash theo folder: folder chua bi tru
                boolean folderAlreadyDecremented = wasTrash && !Boolean.TRUE.equals(folder.getIsTrash());
                if (!folderAlreadyDecremented) {
                    incrementFolderAssetCount(folder, -1);
                }
            }
        }

        writeAssetAuditLog(asset, AuditAction.DELETE);
    }

    @Override
    @Transactional
    public void undoDelete(String assetId) {
        AssetEntity asset = getInactiveAssetOrThrow(assetId);
        ensureDeletedAssetPermission(asset, Action.TRASH);

        undoDeleteAudit(asset);
        assetRepo.save(asset);

        writeAssetAuditLog(asset, AuditAction.RESTORE);
    }

    @Override
    @Transactional
    public AssetCreateResponseDto createVersion(AssetCreateRequestDto request) {
        validateCreateVersionRequest(request);

        AssetEntity asset = getAssetOrThrow(request.getAssetId().trim());
        ensureAssetPermission(asset, Action.UPLOAD);
        return createNewVersion(request, asset);

    }

    AssetCreateResponseDto createNewVersion(AssetCreateRequestDto request, AssetEntity asset) {
        MediaType computedMediaType = MediaType.fromMime(request.getMimeType());
        if (computedMediaType != asset.getMediaType()) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "mediaType must match original version");
        }

        int currentCount = asset.getVersionCount() != null ? asset.getVersionCount() : 0;
        int nextVersionNumber = currentCount + 1;

        String objectName = generateObjectName(requireNormalized(request.getFileName(), "fileName is required"));

        // todo: su dung service metadata
        MetadataEntity version = buildMetadataVersion(
            request,
            asset.getAssetId(),
            asset.getProjectId(),
            nextVersionNumber,
            objectName,
            null
        );
        metadataRepo.save(version);

        UploadSessionInitResponseDto upload = initiateUploadSession(asset.getAssetId(), version, request.getFileSize());

        asset.setVersionCount(nextVersionNumber);
        if (request.getAssetStatus() != null) {
            ensureAssetStatusAllowed(request.getAssetStatus());
            asset.setAssetStatus(request.getAssetStatus());
        }
        buildAudit(asset, false);
        assetRepo.save(asset);

        ProjectEntity project = getProjectOrThrow(asset.getProjectId());
        incrementProjectTotalVersions(project, 1);

        writeVersionAuditLog(asset.getAssetId(), nextVersionNumber, AuditAction.UPLOAD_NEW_VERSION);

        // todo: gui email thong bao cho cac user da update phien ban moi (kafka)

        return AssetCreateResponseDto.builder()
                .version(version)
                .asset(asset)
                .upload(upload)
                .build();
    }

    @Override
    @Transactional
    public MetadataEntity updateVersion(VersionUpdateRequestDto request) {
        if (request == null || request.getVersionNumber() == null) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "versionNumber is required");
        }

        MetadataEntity fileVersion = metadataRepo.findByAssetIdAndVersionNumber(request.getAssetId(), request.getVersionNumber())
                .orElseThrow(() -> new FileBusinessException(ErrorCode.FILE_NOT_FOUND));

        AssetEntity asset = getAssetOrThrow(fileVersion.getAssetId());
        ensureAssetPermission(asset, Action.EDIT);

        if (StringUtils.isNotNullOrBlank(request.getDownloadFileName())) {
            fileVersion.setDownloadFileName(request.getDownloadFileName().trim());
        }

        if (request.getProcessingStatus() != null) {
            fileVersion.setProcessingStatus(request.getProcessingStatus());
        }

        if (request.getProcessingError() != null) {
            fileVersion.setProcessingError(request.getProcessingError());
        }

        if (request.getMediaInfo() != null) {
            fileVersion.setMediaInfo(mapMediaInfo(request.getMediaInfo()));
        }

        MetadataEntity saved = metadataRepo.save(fileVersion);
        writeVersionAuditLog(asset.getAssetId(), saved.getVersionNumber(), AuditAction.UPDATE);
        return saved;
    }

    @Override
    public PageResult<MetadataEntity> getVersionPage(PageRequestDto<VersionFilterRequestDto> dto) {
        PageRequestDto<VersionFilterRequestDto> pageRequest = dto != null ? dto : new PageRequestDto<>();
        VersionFilterRequestDto filter = pageRequest.getFilter();

        if (filter == null || StringUtils.isNullOrBlank(filter.getAssetId())) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "assetId is required");
        }

        AssetEntity asset = getAssetOrThrow(filter.getAssetId().trim());
        ensureAssetPermission(asset, Action.VIEW);

        Query query = new Query();
        query.addCriteria(Criteria.where("assetId").is(asset.getAssetId()));

        if (filter.getIncludeTrash() == null || !filter.getIncludeTrash()) {
            query.addCriteria(Criteria.where("isTrash").ne(true));
        }

        if (filter.getStatus() != null) {
            query.addCriteria(Criteria.where("status").is(filter.getStatus()));
        }

        if (filter.getProcessingStatus() != null) {
            query.addCriteria(Criteria.where("processingStatus").is(filter.getProcessingStatus()));
        }

        long totalCount = mongoTemplate.count(query, MetadataEntity.class);

        PageRequest paging = pageRequest.getPageRequest();
        if (StringUtils.isNullOrBlank(pageRequest.getSorting())) {
            paging = PageRequest.of(paging.getPageNumber(), paging.getPageSize(), Sort.by(Sort.Direction.DESC, "versionNumber"));
        }
        query.with(paging);

        List<MetadataEntity> versions = mongoTemplate.find(query, MetadataEntity.class);

        return PageResult.<MetadataEntity>builder()
                .totalCount(totalCount)
                .data(versions)
                .build();
    }

    @Override
    public MetadataEntity getVersion(String assetId, Integer versionNumber) {
        return assetAccessService.getVersion(assetId, versionNumber);
    }

    @Override
    public MetadataEntity getLatestVersion(String assetId) {
        if (StringUtils.isNullOrBlank(assetId)) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "assetId is required");
        }

        AssetEntity asset = getAssetOrThrow(assetId.trim());
        ensureAssetPermission(asset, Action.VIEW);

        return findLatestCompletedVersion(asset.getAssetId());
    }

    @Override
    @Transactional
    public void deleteVersion(String assetId, Integer versionNumber) {
        if (StringUtils.isNullOrBlank(assetId)) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "assetId is required");
        }
        if (versionNumber == null) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "versionNumber is required");
        }

        MetadataEntity version = metadataRepo.findByAssetIdAndVersionNumber(assetId.trim(), versionNumber)
                .orElseThrow(() -> new FileBusinessException(ErrorCode.FILE_NOT_FOUND));

        AssetEntity asset = getAssetOrThrow(version.getAssetId());
        // xoa mem version (isTrash), khong xoa cung
        ensureAssetPermission(asset, Action.TRASH);

        long activeCount = metadataRepo.countByAssetIdAndIsTrashFalse(asset.getAssetId());
        if (activeCount <= 1) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "cannot delete the only version of an asset");
        }

        version.setIsTrash(true);
        version.setTrashedAt(Instant.now());
        metadataRepo.save(version);

        writeVersionAuditLog(asset.getAssetId(), version.getVersionNumber(), AuditAction.DELETE);
    }

    private void validateCreateAssetRequest(AssetCreateRequestDto request) {
        if (request == null) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "Request body is required");
        }

        if (StringUtils.isNullOrBlank(request.getProjectId())) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "projectId is required");
        }

        requireNormalized(request.getFileName(), "fileName is required");

        if (request.getFileSize() == null || request.getFileSize() <= 0) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "fileSize is required");
        }
        if (request.getFileSize() > settings.dataSize(SettingKey.UPLOAD_MAX_FILE_SIZE).toBytes()) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "fileSize exceeds limit: " + settings.dataSize(SettingKey.UPLOAD_MAX_FILE_SIZE).toBytes() + " bytes");
        }

        // mediaType is required for backward compatibility, but server computes it from mimeType
        if (request.getMediaType() == null) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "mediaType is required");
        }
    }

    private void validateUpdateAssetRequest(AssetUpdateRequestDto request) {
        if (request == null || StringUtils.isNullOrBlank(request.getAssetId())) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "assetId is required");
        }
    }

    private void validateMoveRequest(AssetMoveRequestDto request) {
        if (request == null || StringUtils.isNullOrBlank(request.getAssetId())) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "assetId is required");
        }
    }

    private void validateCreateVersionRequest(AssetCreateRequestDto request) {
        if (request == null) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "Request body is required");
        }

        if (StringUtils.isNullOrBlank(request.getAssetId())) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "assetId is required");
        }

        requireNormalized(request.getFileName(), "fileName is required");

        if (request.getFileSize() == null || request.getFileSize() <= 0) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "fileSize is required");
        }
        if (request.getFileSize() > settings.dataSize(SettingKey.UPLOAD_MAX_FILE_SIZE).toBytes()) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "fileSize exceeds limit: " + settings.dataSize(SettingKey.UPLOAD_MAX_FILE_SIZE).toBytes() + " bytes");
        }

        if (request.getMediaType() == null) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "mediaType is required");
        }
    }

    private String generateObjectName(String fileName) {
        String normalizedFileName = requireNormalized(fileName, "fileName is required");
        String objectName;
        do {
            objectName = UUID.randomUUID() + "_" + normalizedFileName;
        } while (metadataRepo.existsByObjectName(objectName));
        return objectName;
    }

    /**
     * E1 — initiate the upload_sessions document for a freshly saved MetadataEntity version.
     * SINGLE mode (declaredSize <= 8 MiB) skips CreateMultipartUpload entirely (01_api_contract.md E1.4).
     */
    private UploadSessionInitResponseDto initiateUploadSession(String assetId, MetadataEntity version, long declaredSize) {
        String ownerId = auditService.getCurrentUserId();
        // SEC-08: chan tran session TRUOC khi cham storage, de lan bi 429 khong sinh multipart rac
        uploadSessionService.ensureSessionQuota(ownerId);
        boolean single = declaredSize <= SMALL_FILE_THRESHOLD;
        // SEC-03: the S3 uploadId must never leave the server — do NOT persist it onto
        // MetadataEntity.uploadId (that field only ever gets populated by the legacy E7 flow).
        String uploadId = single ? null : storageService.createMultipartUpload(version.getObjectName());

        UploadSessionEntity session = uploadSessionService.create(
                ownerId, assetId, version.getFileId(), version.getObjectName(), declaredSize, uploadId);

        return uploadSessionService.buildInitResponse(session);
    }

        private MetadataEntity buildMetadataVersion(
            AssetCreateRequestDto request,
            String assetId,
            String projectId,
            int versionNumber,
            String objectName,
            String uploadId
        ) {
        String currentUserId = auditService.getCurrentUserId();
        String currentUserEmail = auditService.getCurrentUserEmail();

        MediaType resolvedMediaType = MediaType.fromMime(request.getMimeType());
        MetadataEntity metadata = MetadataEntity.builder()
                .fileName(request.getFileName())
                .downloadFileName(withVersionSuffix(request.getFileName(), versionNumber))
                .objectName(objectName)
                .mimeType(request.getMimeType())
                .fileSize(request.getFileSize())
                .compressionAlgo(request.getCompressionAlgo())
                .ownerId(currentUserId)
                .ownerEmail(currentUserEmail)
                .uploadId(uploadId)
                .status(UploadStatus.UPLOADING)
                .processingStatus(defaultProcessingStatus(resolvedMediaType))
                .assetId(assetId)
                .projectId(projectId)
                .versionNumber(versionNumber)
                .mediaType(resolvedMediaType)
                .isActive(true)
                .isTrash(false)
                .build();

        if (request.getTimeToLive() == null) {
            metadata.setTimeToLive(Integer.MAX_VALUE);
        } else {
            metadata.setTimeToLive(request.getTimeToLive());
        }

        metadata.setShareToken(passwordEncoder.encode(UUID.randomUUID().toString()));
        return metadata;
    }

    // chen "_vN" truoc phan extension, tranh lam hong duoi file (vd .mp4 -> .mp4v1)
    private String withVersionSuffix(String fileName, int versionNumber) {
        int dot = fileName.lastIndexOf('.');
        if (dot <= 0) {
            return fileName + "_v" + versionNumber;
        }
        return fileName.substring(0, dot) + "_v" + versionNumber + fileName.substring(dot);
    }

    private ProcessingStatus defaultProcessingStatus(MediaType mediaType) {
        if (mediaType == MediaType.VIDEO) {
            return ProcessingStatus.PENDING;
        }
        return ProcessingStatus.READY;
    }

    private void ensureAssetStatusAllowed(AssetStatus status) {
        if (status == AssetStatus.APPROVED || status == AssetStatus.REQUEST_CHANGES) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "assetStatus should be managed by review workflow");
        }
    }

    private MetadataEntity findLatestCompletedVersion(String assetId) {
        Query query = new Query();
        query.addCriteria(Criteria.where("assetId").is(assetId));
        query.addCriteria(Criteria.where("status").is(UploadStatus.COMPLETED));
        query.addCriteria(Criteria.where("isTrash").ne(true));
        query.with(Sort.by(Sort.Direction.DESC, "versionNumber"));
        return mongoTemplate.findOne(query, MetadataEntity.class);
    }

    private List<String> findAssetIdsByMediaType(String projectId, MediaType mediaType) {
        Query query = new Query();
        query.addCriteria(Criteria.where("assetId").exists(true));
        query.addCriteria(Criteria.where("mediaType").is(mediaType));
        query.addCriteria(Criteria.where("isTrash").ne(true));
        query.addCriteria(Criteria.where("isActive").is(true));
        query.with(Sort.by(Sort.Direction.DESC, "versionNumber"));

        List<MetadataEntity> versions = mongoTemplate.find(query, MetadataEntity.class);
        Set<String> assetIds = new HashSet<>();
        for (MetadataEntity version : versions) {
            if (StringUtils.isNotNullOrBlank(version.getAssetId())) {
                assetIds.add(version.getAssetId());
            }
        }
        return new ArrayList<>(assetIds);
    }

    private ProjectEntity getProjectOrThrow(String projectId) {
        ProjectEntity project = projectRepo.findById(projectId)
                .orElseThrow(() -> new FileBusinessException(ErrorCode.PROJECT_NOT_FOUND));
        if (Boolean.FALSE.equals(project.getIsActive())) {
            throw new FileBusinessException(ErrorCode.PROJECT_NOT_FOUND);
        }
        return project;
    }

    private FolderEntity getActiveFolderOrThrow(String folderId) {
        FolderEntity folder = folderRepo.findById(folderId)
                .orElseThrow(() -> new FileBusinessException(ErrorCode.FOLDER_NOT_FOUND));
        if (Boolean.FALSE.equals(folder.getIsActive())) {
            throw new FileBusinessException(ErrorCode.FOLDER_NOT_FOUND);
        }
        return folder;
    }

    private AssetEntity getAssetOrThrow(String assetId) {
        if (StringUtils.isNullOrBlank(assetId)) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "assetId is required");
        }
        AssetEntity asset = assetRepo.findById(assetId.trim())
                .orElseThrow(() -> new FileBusinessException(ErrorCode.NOT_FOUND));
        if (Boolean.FALSE.equals(asset.getIsActive())) {
            throw new FileBusinessException(ErrorCode.NOT_FOUND);
        }
        return asset;
    }

    private AssetEntity getInactiveAssetOrThrow(String assetId) {
        if (StringUtils.isNullOrBlank(assetId)) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "assetId is required");
        }
        AssetEntity asset = assetRepo.findById(assetId.trim())
                .orElseThrow(() -> new FileBusinessException(ErrorCode.NOT_FOUND));
        if (Boolean.TRUE.equals(asset.getIsActive())) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "asset is not deleted");
        }
        return asset;
    }

    // asset da xoa (isActive=false) thi AccessService coi la khong ton tai, nen kiem tren folder chua hoac project
    private void ensureDeletedAssetPermission(AssetEntity asset, Action action) {
        ProjectEntity project = getProjectOrThrow(asset.getProjectId());
        if (StringUtils.isNotNullOrBlank(asset.getFolderId())) {
            FolderEntity folder = folderRepo.findById(asset.getFolderId()).orElse(null);
            if (folder != null && Boolean.TRUE.equals(folder.getIsActive())) {
                assetAccessService.ensureFolderInProject(folder, project);
                assetAccessService.ensureFolderAccess(folder, action);
                return;
            }
        }
        assetAccessService.ensureProjectPermission(project, action);
    }

    private void ensureFolderInProject(FolderEntity folder, ProjectEntity project) {
        assetAccessService.ensureFolderInProject(folder, project);
    }

    // cong trang thai project (ARCHIVED/COMPLETED) nam trong AccessResolver.can
    private void ensureAssetPermission(AssetEntity asset, Action action) {
        assetAccessService.ensureAssetPermission(asset, action);
    }

    private void ensureFolderAccess(FolderEntity folder, Action action) {
        assetAccessService.ensureFolderAccess(folder, action);
    }

    private void ensureProjectPermission(ProjectEntity project, Action action) {
        assetAccessService.ensureProjectPermission(project, action);
    }

    private void incrementProjectAssetCount(ProjectEntity project, int delta) {
        incrementProjectStat(project, "stats.assetCount", delta);
    }

    private void incrementProjectTotalVersions(ProjectEntity project, int delta) {
        incrementProjectStat(project, "stats.totalVersions", delta);
    }

    // $inc de khong ghi de collaborators/settings cua project khi chay dong thoi (giong FolderServiceImpl)
    private void incrementProjectStat(ProjectEntity project, String field, int delta) {
        if (project.getStats() == null) {
            // stats null thi $inc vao object null loi, khoi tao truoc
            ensureProjectStats(project);
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(project.getProjectId()).and("stats").is(null)),
                    new Update().set("stats", project.getStats()), ProjectEntity.class);
        }
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(project.getProjectId())),
                new Update().inc(field, delta), ProjectEntity.class);
    }

    // $inc de khong ghi de grants/link cua folder (giong FolderServiceImpl.incrementParentSubfolderCount)
    private void incrementFolderAssetCount(FolderEntity folder, int delta) {
        if (folder.getStats() == null) {
            // stats null thi $inc loi, khoi tao truoc
            ensureFolderStats(folder);
            mongoTemplate.updateFirst(
                    Query.query(Criteria.where("_id").is(folder.getFolderId()).and("stats").is(null)),
                    new Update().set("stats", folder.getStats()), FolderEntity.class);
        }
        mongoTemplate.updateFirst(
                Query.query(Criteria.where("_id").is(folder.getFolderId())),
                new Update().inc("stats.assetCount", delta)
                        .set("updateBy", auditService.getCurrentUserId())
                        .set("updateByEmail", auditService.getCurrentUserEmail()),
                FolderEntity.class);
    }

    private ProjectStats ensureProjectStats(ProjectEntity project) {
        if (project.getStats() == null) {
            project.setStats(ProjectStats.builder()
                    .folderCount(0)
                    .assetCount(0)
                    .totalVersions(0)
                    .pendingReviews(0)
                    .build());
        }
        return project.getStats();
    }

    private FolderStats ensureFolderStats(FolderEntity folder) {
        if (folder.getStats() == null) {
            folder.setStats(FolderStats.builder()
                    .assetCount(0)
                    .subfoldersCount(0)
                    .pendingReviewsCount(0)
                    .build());
        }
        return folder.getStats();
    }

    private void writeAssetAuditLog(AssetEntity asset, AuditAction action) {
        if (asset == null || StringUtils.isNullOrBlank(asset.getAssetId())) {
            return;
        }

        AuditLogCreateDTO dto = new AuditLogCreateDTO();
        dto.setAction(action);
        dto.setTargetType(AuditTargetType.ASSET);
        dto.setTargetId(asset.getAssetId());
        dto.setTargetName(asset.getAssetName());
        dto.setAssetId(asset.getAssetId());
        auditLogService.createAuditLog(dto);
    }

    private void writeVersionAuditLog(String assetId, Integer versionNumber, AuditAction action) {
        if (versionNumber == null) {
            return;
        }

        AuditLogCreateDTO dto = new AuditLogCreateDTO();
        dto.setAction(action);
        dto.setTargetType(AuditTargetType.FILE);
        dto.setTargetId(assetId);
        dto.setAssetId(assetId);
        dto.setVersionNumber(versionNumber);
        auditLogService.createAuditLog(dto);
    }

    private MetadataEntity.MediaInfo mapMediaInfo(MediaInfoDto input) {
        MetadataEntity.MediaInfo info = new MetadataEntity.MediaInfo();
        info.setDurationMs(input.getDurationMs());
        info.setWidth(input.getWidth());
        info.setHeight(input.getHeight());
        info.setFrameRate(input.getFrameRate());
        info.setCodec(input.getCodec());
        info.setColorSpace(input.getColorSpace());
        info.setHasAlpha(input.getHasAlpha());
        return info;
    }
}
