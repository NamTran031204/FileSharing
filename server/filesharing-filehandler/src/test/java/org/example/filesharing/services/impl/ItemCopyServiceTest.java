package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.*;
import com.file.service.filesharing.core.enums.AssetStatus;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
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
import org.example.filesharing.utils.access.Action;
import org.example.filesharing.utils.access.ResourceRef;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ItemCopyServiceTest {

    private static final String PX = "px";
    private static final String ME = "u-me";

    private final AccessService accessService = mock(AccessService.class);
    private final ProjectRepo projectRepo = mock(ProjectRepo.class);
    private final AssetRepo assetRepo = mock(AssetRepo.class);
    private final FolderRepo folderRepo = mock(FolderRepo.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final StoredObjectService storedObjects = mock(StoredObjectService.class);
    private final AuditService auditService = mock(AuditService.class);
    private final ItemCopyService service = new ItemCopyService(accessService, projectRepo, assetRepo, folderRepo,
            mongo, storedObjects, auditService, mock(AuditLogService.class));

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(service, BaseAuditService.class, "auditService", auditService, AuditService.class);
        when(auditService.getCurrentUserId()).thenReturn(ME);
        when(projectRepo.findById(PX)).thenReturn(Optional.of(ProjectEntity.builder().projectId(PX).build()));
    }

    private FolderEntity folder(String id, String parentId, String... ancestors) {
        FolderEntity f = FolderEntity.builder().folderId(id).projectId(PX).parentFolderId(parentId).folderName(id)
                .ancestorIds(List.of(ancestors)).grants(List.of()).build();
        f.setIsActive(true);
        f.setIsTrash(false);
        when(folderRepo.findById(id)).thenReturn(Optional.of(f));
        return f;
    }

    private void asset(String id, String folderId) {
        AssetEntity a = AssetEntity.builder().assetId(id).projectId(PX).folderId(folderId).assetName("a.png")
                .versionCount(2).assetStatus(AssetStatus.APPROVED).shareToken("secret").latestReviewSessionId("r1")
                .ownerId("u-owner").build();
        a.setIsActive(true);
        a.setIsTrash(false);
        when(assetRepo.findById(id)).thenReturn(Optional.of(a));
    }

    private static MetadataEntity version(String fileId, String assetId, int number) {
        return MetadataEntity.builder().fileId(fileId).assetId(assetId).versionNumber(number)
                .objectName("obj-" + fileId).shareToken("t").uploadId("up").currentJobId("job").build();
    }

    @SuppressWarnings("unchecked")
    private <E> List<E> inserted(Class<E> type) {
        ArgumentCaptor<Collection<E>> captor = ArgumentCaptor.forClass(Collection.class);
        verify(mongo).insert(captor.capture(), eq(type));
        return List.copyOf(captor.getValue());
    }

    @Test
    void assetCopyKeepsAllVersionsAndObjectsButNoSharing() {
        asset("a1", "src");
        folder("target", null);
        MediaRenditionEntity rendition = MediaRenditionEntity.builder().renditionId("r").metadataId("v1")
                .assetId("a1").manifestKey("obj-v1/m3u8").build();
        when(mongo.find(any(Query.class), eq(MetadataEntity.class)))
                .thenReturn(List.of(version("v1", "a1", 1), version("v2", "a1", 2)));
        when(mongo.find(any(Query.class), eq(MediaRenditionEntity.class))).thenReturn(List.of(rendition));

        TransferResultDto result = service.copyAsset(PX, "a1", "target");

        AssetEntity copy = inserted(AssetEntity.class).get(0);
        assertEquals(TransferStatus.OK, result.getStatus());
        assertEquals(copy.getAssetId(), result.getNewId());
        assertNotEquals("a1", copy.getAssetId());
        assertEquals("target", copy.getFolderId());
        assertEquals(ME, copy.getOwnerId());
        assertEquals(2, copy.getVersionCount());
        assertNull(copy.getShareToken());
        assertNull(copy.getLatestReviewSessionId());

        List<MetadataEntity> versions = inserted(MetadataEntity.class);
        assertEquals(List.of(1, 2), versions.stream().map(MetadataEntity::getVersionNumber).toList());
        assertEquals(List.of("obj-v1", "obj-v2"), versions.stream().map(MetadataEntity::getObjectName).toList());
        assertTrue(versions.stream().allMatch(v -> v.getAssetId().equals(copy.getAssetId())
                && v.getShareToken() == null && v.getUploadId() == null && v.getCurrentJobId() == null
                && !v.getFileId().equals("v1") && !v.getFileId().equals("v2")));

        MediaRenditionEntity clone = inserted(MediaRenditionEntity.class).get(0);
        assertEquals(versions.get(0).getFileId(), clone.getMetadataId());
        assertEquals("obj-v1/m3u8", clone.getManifestKey());
        verify(storedObjects).retain(List.of("obj-v1", "obj-v2"));
    }

    @Test
    void sameNameGetsNumberBeforeExtension() {
        assertEquals("a (2).png", ItemCopyService.uniqueName("a.png", true,
                n -> n.equals("a.png") || n.equals("a (1).png")));
        assertEquals("v1.0 (1)", ItemCopyService.uniqueName("v1.0", false, "v1.0"::equals));
    }

    @Test
    void assetWithoutCompletedVersionIsSkipped() {
        asset("a1", "src");

        assertEquals(TransferStatus.SKIPPED, service.copyAsset(PX, "a1", null).getStatus());
        verify(mongo, never()).insert(anyList(), eq(AssetEntity.class));
    }

    @Test
    void processingAssetIsRejected() {
        asset("a1", "src");
        when(mongo.exists(any(Query.class), eq(MetadataEntity.class))).thenReturn(true);

        FileBusinessException e = assertThrows(FileBusinessException.class, () -> service.copyAsset(PX, "a1", null));
        assertEquals(ErrorCode.ASSET_PROCESSING, e.getErrorCode());
        verify(mongo, never()).insert(anyList(), eq(AssetEntity.class));
    }

    @Test
    void copyNeedsDownloadOnSourceAndUploadOnTarget() {
        asset("a1", "src");
        when(accessService.require(ResourceRef.asset("a1"), Action.DOWNLOAD))
                .thenThrow(new FileBusinessException(ErrorCode.ACTION_NOT_ALLOWED));
        assertThrows(FileBusinessException.class, () -> service.copyAsset(PX, "a1", null));

        reset(accessService);
        when(accessService.require(ResourceRef.project(PX), Action.UPLOAD))
                .thenThrow(new FileBusinessException(ErrorCode.ACTION_NOT_ALLOWED));
        assertThrows(FileBusinessException.class, () -> service.copyAsset(PX, "a1", null));
        verifyNoInteractions(mongo);
    }

    @Test
    void folderIntoItselfOrDescendantIsRejected() {
        folder("f", null);
        folder("child", "f", "f");

        for (String target : List.of("f", "child")) {
            FileBusinessException e = assertThrows(FileBusinessException.class,
                    () -> service.copyFolder(PX, "f", target));
            assertEquals(ErrorCode.FOLDER_CIRCULAR_REFERENCE, e.getErrorCode());
        }
        verifyNoInteractions(mongo);
    }

    @Test
    void folderCopyRebuildsTreeAndLeavesOutForbiddenBranches() {
        FolderEntity source = folder("f", null);
        FolderEntity open = folder("open", "f", "f");
        FolderEntity closed = folder("closed", "f", "f");
        FolderEntity underClosed = folder("under", "closed", "f", "closed");
        when(mongo.find(any(Query.class), eq(FolderEntity.class))).thenReturn(List.of(underClosed, open, closed));
        when(accessService.filterVisible(any(), anyList())).thenReturn(List.of(source, open, closed, underClosed));
        when(accessService.can(argThat(r -> r != null && !r.id().equals("closed")), eq(Action.DOWNLOAD)))
                .thenReturn(true);
        when(mongo.count(any(Query.class), eq(AssetEntity.class))).thenReturn(3L);

        TransferResultDto result = service.copyFolder(PX, "f", null);

        List<FolderEntity> copies = inserted(FolderEntity.class);
        assertEquals(List.of("f", "open"), copies.stream().map(FolderEntity::getFolderName).toList());
        FolderEntity root = copies.get(0);
        FolderEntity child = copies.get(1);
        assertEquals(result.getNewId(), root.getFolderId());
        assertEquals(List.of(), root.getAncestorIds());
        assertEquals(1, root.getLevel());
        assertEquals(List.of(root.getFolderId()), child.getAncestorIds());
        assertEquals(2, child.getLevel());
        assertEquals(1, root.getStats().getSubfoldersCount());
        assertTrue(copies.stream().allMatch(f -> f.getGrants() == null && f.getLink() == null
                && f.getSettings() == null));
        // 2 folder bi loai va 3 asset ben trong
        assertEquals(5, result.getSkippedCount());
    }
}
