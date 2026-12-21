package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.AssetEntity;
import com.file.service.filesharing.core.entity.models.FolderEntity;
import com.file.service.filesharing.core.entity.models.MetadataEntity;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import org.example.filesharing.entities.dtos.asset.AssetMoveRequestDto;
import org.example.filesharing.entities.dtos.transfer.*;
import org.example.filesharing.repositories.AssetRepo;
import org.example.filesharing.repositories.FolderRepo;
import org.example.filesharing.services.AccessService;
import org.example.filesharing.services.AssetService;
import org.example.filesharing.services.FolderService;
import org.example.filesharing.utils.access.Action;
import org.example.filesharing.utils.access.ResourceRef;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class ItemTransferServiceImplTest {

    private static final String PX = "px";

    private final AccessService accessService = mock(AccessService.class);
    private final AssetRepo assetRepo = mock(AssetRepo.class);
    private final FolderRepo folderRepo = mock(FolderRepo.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final AssetService assetService = mock(AssetService.class);
    private final FolderService folderService = mock(FolderService.class);
    private final ItemTransferServiceImpl service =
            new ItemTransferServiceImpl(accessService, assetRepo, folderRepo, mongo, assetService, folderService,
                    mock(ItemCopyService.class));

    @BeforeEach
    void setUp() {
        folder("target", PX, null);
    }

    private void folder(String id, String projectId, String parentId, String... ancestors) {
        FolderEntity f = FolderEntity.builder().folderId(id).projectId(projectId).parentFolderId(parentId)
                .folderName(id).ancestorIds(List.of(ancestors)).build();
        f.setIsActive(true);
        f.setIsTrash(false);
        when(folderRepo.findById(id)).thenReturn(Optional.of(f));
    }

    private AssetEntity asset(String id, String projectId, String folderId) {
        AssetEntity a = AssetEntity.builder().assetId(id).projectId(projectId).folderId(folderId)
                .assetName(id + ".png").build();
        a.setIsActive(true);
        a.setIsTrash(false);
        when(assetRepo.findById(id)).thenReturn(Optional.of(a));
        return a;
    }

    private static TransferRequestDto.Item item(ItemType type, String id) {
        return new TransferRequestDto.Item(type, id);
    }

    private Map<String, TransferResultDto> move(String target, TransferRequestDto.Item... items) {
        return service.move(PX, new TransferRequestDto(List.of(items), target)).getResults().stream()
                .collect(Collectors.toMap(TransferResultDto::getId, r -> r));
    }

    @Test
    void eachBadItemFailsAloneAndTheRestMove() {
        asset("ok", PX, "src");
        asset("denied", PX, "src");
        asset("clash", PX, "src");
        asset("foreign", "other", "src");
        asset("trashed", PX, "src").setIsTrash(true);
        asset("there", PX, "target");
        asset("busy", PX, "src");
        when(mongo.exists(argThat((Query q) -> q != null && q.getQueryObject().toString().contains("busy")),
                eq(MetadataEntity.class))).thenReturn(true);
        when(accessService.require(ResourceRef.asset("denied"), Action.EDIT))
                .thenThrow(new FileBusinessException(ErrorCode.ACTION_NOT_ALLOWED));
        when(mongo.exists(argThat((Query q) -> q != null && "clash.png".equals(q.getQueryObject().get("assetName"))),
                eq(AssetEntity.class))).thenReturn(true);

        Map<String, TransferResultDto> results = move("target",
                item(ItemType.ASSET, "ok"), item(ItemType.ASSET, "denied"), item(ItemType.ASSET, "clash"),
                item(ItemType.ASSET, "foreign"), item(ItemType.ASSET, "trashed"), item(ItemType.ASSET, "there"),
                item(ItemType.ASSET, "busy"));

        assertEquals("ASSET_PROCESSING", results.get("busy").getErrorCode());

        assertEquals(TransferStatus.OK, results.get("ok").getStatus());
        assertEquals("ACTION_NOT_ALLOWED", results.get("denied").getErrorCode());
        assertEquals("ASSET_NAME_CONFLICT", results.get("clash").getErrorCode());
        assertEquals("NOT_FOUND", results.get("foreign").getErrorCode());
        assertEquals("NOT_FOUND", results.get("trashed").getErrorCode());
        assertEquals(TransferStatus.SKIPPED, results.get("there").getStatus());

        ArgumentCaptor<AssetMoveRequestDto> moved = ArgumentCaptor.forClass(AssetMoveRequestDto.class);
        verify(assetService).moveAsset(moved.capture());
        assertEquals("ok", moved.getValue().getAssetId());
    }

    @Test
    void movesToRootWithoutTargetFolder() {
        asset("a", PX, "src");
        folder("f", PX, "src", "src");

        Map<String, TransferResultDto> results = move(null, item(ItemType.ASSET, "a"), item(ItemType.FOLDER, "f"));

        assertEquals(TransferStatus.OK, results.get("a").getStatus());
        assertEquals(TransferStatus.OK, results.get("f").getStatus());
        verify(folderService).moveFolder("f", null);
        verify(accessService).require(ResourceRef.project(PX), Action.UPLOAD);
    }

    @Test
    void itemsInsideASelectedFolderFollowIt() {
        folder("f", PX, null);
        folder("child", PX, "f", "f");
        asset("inside", PX, "f");
        asset("deep", PX, "child");

        Map<String, TransferResultDto> results = move("target", item(ItemType.FOLDER, "f"),
                item(ItemType.FOLDER, "child"), item(ItemType.ASSET, "inside"), item(ItemType.ASSET, "deep"));

        verify(folderService).moveFolder("f", "target");
        verify(folderService, never()).moveFolder(eq("child"), any());
        verifyNoInteractions(assetService);
        assertEquals(TransferStatus.SKIPPED, results.get("deep").getStatus());
    }

    @Test
    void foreignOrMissingTargetFailsTheWholeRequest() {
        folder("alien", "other", null);
        asset("a", PX, "src");

        for (String target : List.of("alien", "missing")) {
            assertThrows(FileBusinessException.class, () -> move(target, item(ItemType.ASSET, "a")));
        }
        verifyNoInteractions(assetService);
    }
}
