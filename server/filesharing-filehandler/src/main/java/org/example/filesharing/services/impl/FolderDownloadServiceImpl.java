package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.AssetEntity;
import com.file.service.filesharing.core.entity.models.FolderEntity;
import com.file.service.filesharing.core.entity.models.MetadataEntity;
import com.file.service.filesharing.core.entity.models.ProjectEntity;
import com.file.service.filesharing.core.enums.AuditAction;
import com.file.service.filesharing.core.enums.AuditTargetType;
import com.file.service.filesharing.core.enums.UploadStatus;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import com.file.service.filesharing.core.exceptions.specException.UserBusinessException;
import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingKey;
import com.file.service.filesharing.core.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.filesharing.entities.dtos.auditlog.AuditLogCreateDTO;
import org.example.filesharing.entities.dtos.folder.FolderDownloadCheckDTO;
import org.example.filesharing.entities.dtos.folder.FolderDownloadRequestDTO;
import org.example.filesharing.entities.dtos.folder.SelectionDownloadRequestDTO;
import org.example.filesharing.repositories.FolderRepo;
import org.example.filesharing.repositories.ProjectRepo;
import org.example.filesharing.services.AccessService;
import org.example.filesharing.services.AuditLogService;
import org.example.filesharing.services.AuditService;
import org.example.filesharing.services.FolderDownloadService;
import org.example.filesharing.services.StorageService;
import org.example.filesharing.utils.access.Action;
import org.example.filesharing.utils.access.ResourceRef;
import org.example.filesharing.utils.download.FolderZipPlan;
import org.example.filesharing.utils.download.FolderZipWriter;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.io.OutputStream;
import java.time.Instant;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
@Slf4j
public class FolderDownloadServiceImpl implements FolderDownloadService {

    private static final String ROOT_FOLDER = "FOLDER";
    private static final String ROOT_PROJECT = "PROJECT";
    private static final int MAX_SELECTION = 100;

    private final AccessService accessService;
    private final AuditService auditService;
    private final AuditLogService auditLogService;
    private final FolderRepo folderRepo;
    private final ProjectRepo projectRepo;
    private final MongoTemplate mongoTemplate;
    private final StorageService storageService;
    private final RuntimeSettings settings;

    // so luot dang stream tren node nay
    private final AtomicInteger active = new AtomicInteger();

    private record Loaded(FolderZipPlan plan, String rootType, String rootId, String userId) {
    }

    @Override
    public FolderDownloadCheckDTO check(FolderDownloadRequestDTO request) {
        return toCheck(load(request == null ? null : request.getProjectId(), request == null ? null : request.getFolderId()));
    }

    @Override
    public FolderDownloadCheckDTO checkSelection(SelectionDownloadRequestDTO request) {
        return toCheck(loadSelection(request));
    }

    private FolderDownloadCheckDTO toCheck(Loaded l) {
        return FolderDownloadCheckDTO.builder()
                .rootName(l.plan().rootName())
                .fileCount(l.plan().fileCount())
                .totalBytes(l.plan().totalBytes())
                .skippedCount(l.plan().skipped().size())
                .entries(l.plan().entries().stream()
                        .map(e -> FolderDownloadCheckDTO.Entry.builder().path(e.path()).directory(e.directory())
                                .locked(e.locked()).size(e.directory() ? null : e.size()).build())
                        .toList())
                .build();
    }

    @Override
    public Prepared prepare(String projectId, String folderId) {
        return reserve(load(projectId, folderId));
    }

    @Override
    public Prepared prepareSelection(SelectionDownloadRequestDTO request) {
        return reserve(loadSelection(request));
    }

    private Prepared reserve(Loaded l) {
        int max = settings.intValue(SettingKey.DOWNLOAD_FOLDER_MAX_CONCURRENT);
        if (active.incrementAndGet() > max) {
            active.decrementAndGet();
            log.info("[folder-zip] outcome=REJECTED_BUSY user={} root={}:{} max={}", l.userId(), l.rootType(),
                    l.rootId(), max);
            throw new FileBusinessException(ErrorCode.FOLDER_DOWNLOAD_BUSY);
        }
        AtomicBoolean released = new AtomicBoolean();
        Runnable release = () -> {
            if (released.compareAndSet(false, true)) {
                active.decrementAndGet();
            }
        };
        try {
            writeAudit(l);
        } catch (RuntimeException e) {
            release.run();
            throw e;
        }
        log.info("[folder-zip] start user={} root={}:{} fileCount={} totalBytes={} skippedCount={}", l.userId(),
                l.rootType(), l.rootId(), l.plan().fileCount(), l.plan().totalBytes(), l.plan().skipped().size());
        return new Prepared(l.plan(), l.rootType(), l.rootId(), release);
    }

    @Override
    public void stream(Prepared prepared, OutputStream out) {
        long start = System.nanoTime();
        String userId = auditService.getCurrentUserId();
        FolderZipPlan plan = prepared.plan();
        try {
            FolderZipWriter.Result r = FolderZipWriter.write(plan, storageService::openObject, out);
            log.info("[folder-zip] end outcome={} user={} root={}:{} fileCount={} totalBytes={} skippedCount={} "
                            + "bytesSent={} durationMs={}", r.outcome(), userId, prepared.rootType(), prepared.rootId(),
                    plan.fileCount(), plan.totalBytes(), plan.skipped().size() + r.skippedAtOpen().size(),
                    r.bytesWritten(), elapsedMs(start));
        } catch (FileBusinessException e) {
            log.warn("[folder-zip] end outcome=FAILED user={} root={}:{} fileCount={} totalBytes={} durationMs={} code={}",
                    userId, prepared.rootType(), prepared.rootId(), plan.fileCount(), plan.totalBytes(),
                    elapsedMs(start), e.getErrorCode().getCode());
            throw e;
        }
    }

    // ---------- noi bo ----------

    // kiem ton tai + quyen o goc, gom ke hoach theo quyen tung folder con, ap tran file/byte
    private Loaded load(String projectId, String folderId) {
        if (StringUtils.isNullOrBlank(projectId)) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "projectId is required");
        }
        String pid = projectId.trim();
        String fid = StringUtils.isNullOrBlank(folderId) ? null : folderId.trim();

        FolderEntity root = null;
        if (fid != null) {
            root = folderRepo.findById(fid)
                    .filter(f -> !Boolean.FALSE.equals(f.getIsActive()) && !Boolean.TRUE.equals(f.getIsTrash())
                            && pid.equals(f.getProjectId()))
                    .orElseThrow(() -> new FileBusinessException(ErrorCode.FOLDER_NOT_FOUND));
            accessService.require(ResourceRef.folder(fid), Action.DOWNLOAD);
        } else {
            accessService.require(ResourceRef.project(pid), Action.DOWNLOAD);
        }
        ProjectEntity project = projectRepo.findById(pid)
                .orElseThrow(() -> new FileBusinessException(ErrorCode.PROJECT_NOT_FOUND));

        List<FolderEntity> rootChain = fid == null ? List.of() : accessService.chain(fid);
        List<FolderEntity> folders = folderRepo.findByProjectId(pid);
        List<AssetEntity> assets = findAssets(pid, FolderZipPlan.subtreeFolderIds(fid, folders), fid == null);
        Map<String, MetadataEntity> latest = findLatestVersions(assets);

        String rootName = root != null ? root.getFolderName() : project.getProjectName();
        String userId = auditService.getCurrentUserId();
        FolderZipPlan plan = FolderZipPlan.build(project, rootChain, rootName, folders, assets, latest, userId,
                Instant.now());

        return capped(new Loaded(plan, root != null ? ROOT_FOLDER : ROOT_PROJECT, fid != null ? fid : pid, userId));
    }

    // muc khong ton tai/khac project/trong thung rac bi loai truoc khi hoi quyen, loi khong kem ten muc
    private Loaded loadSelection(SelectionDownloadRequestDTO request) {
        if (request == null || StringUtils.isNullOrBlank(request.getProjectId())) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "projectId is required");
        }
        String pid = request.getProjectId().trim();
        List<String> assetIds = distinctIds(request.getAssetIds());
        List<String> folderIds = distinctIds(request.getFolderIds());
        int count = assetIds.size() + folderIds.size();
        if (count < 1 || count > MAX_SELECTION) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "selection must contain 1 to 100 items");
        }

        for (String fid : folderIds) {
            folderRepo.findById(fid)
                    .filter(f -> !Boolean.FALSE.equals(f.getIsActive()) && !Boolean.TRUE.equals(f.getIsTrash())
                            && pid.equals(f.getProjectId()))
                    .orElseThrow(() -> new FileBusinessException(ErrorCode.FOLDER_NOT_FOUND));
        }
        List<AssetEntity> selected = List.of();
        if (!assetIds.isEmpty()) {
            Query query = Query.query(Criteria.where("assetId").in(assetIds));
            query.fields().include("assetId", "assetName", "projectId", "folderId", "isActive", "isTrash");
            selected = mongoTemplate.find(query, AssetEntity.class).stream()
                    .filter(a -> pid.equals(a.getProjectId()) && !Boolean.FALSE.equals(a.getIsActive())
                            && !Boolean.TRUE.equals(a.getIsTrash()))
                    .toList();
            if (selected.size() != assetIds.size()) {
                throw new FileBusinessException(ErrorCode.FILE_NOT_FOUND);
            }
        }
        folderIds.forEach(id -> accessService.require(ResourceRef.folder(id), Action.DOWNLOAD));
        assetIds.forEach(id -> accessService.require(ResourceRef.asset(id), Action.DOWNLOAD));

        ProjectEntity project = projectRepo.findById(pid)
                .orElseThrow(() -> new FileBusinessException(ErrorCode.PROJECT_NOT_FOUND));
        List<FolderEntity> folders = folderRepo.findByProjectId(pid);
        Set<String> subtree = new LinkedHashSet<>();
        folderIds.forEach(id -> subtree.addAll(FolderZipPlan.subtreeFolderIds(id, folders)));
        List<AssetEntity> inFolders = subtree.isEmpty() ? List.of() : findAssets(pid, subtree, false);
        Map<String, MetadataEntity> latest = findLatestVersions(
                Stream.concat(selected.stream(), inFolders.stream()).toList());

        String userId = auditService.getCurrentUserId();
        FolderZipPlan plan = FolderZipPlan.buildSelection(project, project.getProjectName(),
                folderIds.stream().map(accessService::chain).toList(), selected, folders, inFolders, latest,
                userId, Instant.now());
        return capped(new Loaded(plan, ROOT_PROJECT, pid, userId));
    }

    private static List<String> distinctIds(List<String> ids) {
        return ids == null ? List.of() : ids.stream().filter(StringUtils::isNotNullOrBlank).map(String::trim).distinct().toList();
    }

    private Loaded capped(Loaded l) {
        FolderZipPlan plan = l.plan();
        int maxFiles = settings.intValue(SettingKey.DOWNLOAD_FOLDER_MAX_FILES);
        long maxBytes = settings.dataSize(SettingKey.DOWNLOAD_FOLDER_MAX_BYTES).toBytes();
        if (plan.fileCount() > maxFiles || plan.totalBytes() > maxBytes) {
            log.info("[folder-zip] outcome=REJECTED_TOO_LARGE user={} root={}:{} fileCount={} totalBytes={} "
                    + "maxFiles={} maxBytes={}", l.userId(), l.rootType(), l.rootId(), plan.fileCount(), plan.totalBytes(),
                    maxFiles, maxBytes);
            throw new FileBusinessException(ErrorCode.FOLDER_DOWNLOAD_TOO_LARGE);
        }
        return l;
    }

    // asset hoat dong, khong trash trong cay con; o goc project lay them asset khong thuoc folder nao
    private List<AssetEntity> findAssets(String projectId, Set<String> folderIds, boolean projectRoot) {
        Criteria inFolders = Criteria.where("folderId").in(folderIds);
        Criteria location = projectRoot
                ? new Criteria().orOperator(inFolders, Criteria.where("folderId").is(null),
                Criteria.where("folderId").exists(false))
                : inFolders;
        Query query = Query.query(new Criteria().andOperator(
                Criteria.where("projectId").is(projectId),
                Criteria.where("isActive").is(true),
                Criteria.where("isTrash").ne(true),
                location));
        query.fields().include("assetId", "assetName", "projectId", "folderId");
        return mongoTemplate.find(query, AssetEntity.class);
    }

    // phien ban COMPLETED moi nhat, khong trash, cung tieu chi findLatestCompletedVersion nhung theo lo
    private Map<String, MetadataEntity> findLatestVersions(List<AssetEntity> assets) {
        Map<String, MetadataEntity> latest = new HashMap<>();
        if (assets.isEmpty()) {
            return latest;
        }
        Query query = Query.query(Criteria.where("assetId").in(assets.stream().map(AssetEntity::getAssetId).toList())
                .and("status").is(UploadStatus.COMPLETED)
                .and("isTrash").ne(true));
        query.fields().include("assetId", "versionNumber", "objectName", "fileName", "downloadFileName", "fileSize");
        for (MetadataEntity v : mongoTemplate.find(query, MetadataEntity.class)) {
            latest.merge(v.getAssetId(), v, (a, b) -> version(b) > version(a) ? b : a);
        }
        return latest;
    }

    private static int version(MetadataEntity m) {
        return m.getVersionNumber() == null ? 0 : m.getVersionNumber();
    }

    private void writeAudit(Loaded l) {
        AuditLogCreateDTO dto = new AuditLogCreateDTO();
        dto.setAction(AuditAction.DOWNLOAD);
        dto.setTargetType(ROOT_FOLDER.equals(l.rootType()) ? AuditTargetType.FOLDER : AuditTargetType.PROJECT);
        dto.setTargetId(l.rootId());
        dto.setTargetName(l.plan().rootName());
        auditLogService.createAuditLog(dto);
    }

    private static long elapsedMs(long startNanos) {
        return (System.nanoTime() - startNanos) / 1_000_000;
    }
}
