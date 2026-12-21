package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.AssetEntity;
import com.file.service.filesharing.core.entity.models.FolderEntity;
import com.file.service.filesharing.core.entity.models.MetadataEntity;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import com.file.service.filesharing.core.exceptions.specException.UserBusinessException;
import com.file.service.filesharing.core.utils.StringUtils;
import lombok.RequiredArgsConstructor;
import org.example.filesharing.entities.dtos.asset.AssetMoveRequestDto;
import org.example.filesharing.entities.dtos.transfer.*;
import org.example.filesharing.repositories.AssetRepo;
import org.example.filesharing.repositories.FolderRepo;
import org.example.filesharing.services.AccessService;
import org.example.filesharing.services.AssetService;
import org.example.filesharing.services.FolderService;
import org.example.filesharing.services.ItemTransferService;
import org.example.filesharing.utils.LiveItems;
import org.example.filesharing.utils.access.Action;
import org.example.filesharing.utils.access.ResourceRef;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.stereotype.Service;

import java.util.*;
import java.util.function.Function;

@Service
@RequiredArgsConstructor
public class ItemTransferServiceImpl implements ItemTransferService {

    private final AccessService accessService;
    private final AssetRepo assetRepo;
    private final FolderRepo folderRepo;
    private final MongoTemplate mongoTemplate;
    private final AssetService assetService;
    private final FolderService folderService;
    private final ItemCopyService itemCopyService;

    @Override
    public TransferResponseDto move(String projectId, TransferRequestDto request) {
        String targetId = validate(projectId, request);
        return run(request, item -> item.getType() == ItemType.ASSET
                ? moveAsset(projectId, item.getId(), targetId)
                : moveFolder(projectId, item.getId(), targetId));
    }

    @Override
    public TransferResponseDto copy(String projectId, TransferRequestDto request) {
        String targetId = validate(projectId, request);
        return run(request, item -> item.getType() == ItemType.ASSET
                ? itemCopyService.copyAsset(projectId, item.getId(), targetId)
                : itemCopyService.copyFolder(projectId, item.getId(), targetId));
    }

    private TransferResultDto moveAsset(String projectId, String assetId, String targetId) {
        AssetEntity asset = assetRepo.findById(assetId)
                .filter(a -> projectId.equals(a.getProjectId()) && !Boolean.FALSE.equals(a.getIsActive()))
                .orElseThrow(() -> new FileBusinessException(ErrorCode.NOT_FOUND));
        // kiem quyen truoc moi thu khac de loi trung ten khong lo noi dung folder dich
        accessService.require(ResourceRef.asset(assetId), Action.EDIT);
        requireUpload(projectId, targetId);
        if (Boolean.TRUE.equals(asset.getIsTrash())) {
            throw new FileBusinessException(ErrorCode.NOT_FOUND);
        }
        if (Objects.equals(StringUtils.isNullOrBlank(asset.getFolderId()) ? null : asset.getFolderId(), targetId)) {
            return result(ItemType.ASSET, assetId, TransferStatus.SKIPPED);
        }
        if (mongoTemplate.exists(LiveItems.processingVersions(List.of(assetId)), MetadataEntity.class)) {
            throw new FileBusinessException(ErrorCode.ASSET_PROCESSING);
        }
        if (mongoTemplate.exists(LiveItems.assetNamed(projectId, targetId, asset.getAssetName()), AssetEntity.class)) {
            throw new FileBusinessException(ErrorCode.ASSET_NAME_CONFLICT);
        }
        assetService.moveAsset(AssetMoveRequestDto.builder().assetId(assetId).targetFolderId(targetId).build());
        return result(ItemType.ASSET, assetId, TransferStatus.OK);
    }

    private TransferResultDto moveFolder(String projectId, String folderId, String targetId) {
        FolderEntity folder = folderRepo.findById(folderId)
                .filter(f -> projectId.equals(f.getProjectId())
                        && !Boolean.FALSE.equals(f.getIsActive()) && !Boolean.TRUE.equals(f.getIsTrash()))
                .orElseThrow(() -> new FileBusinessException(ErrorCode.FOLDER_NOT_FOUND));
        if (Objects.equals(folder.getParentFolderId(), targetId)) {
            accessService.require(ResourceRef.folder(folderId), Action.EDIT);
            return result(ItemType.FOLDER, folderId, TransferStatus.SKIPPED);
        }
        folderService.moveFolder(folderId, targetId);
        return result(ItemType.FOLDER, folderId, TransferStatus.OK);
    }

    private void requireUpload(String projectId, String targetId) {
        accessService.require(targetId != null ? ResourceRef.folder(targetId) : ResourceRef.project(projectId),
                Action.UPLOAD);
    }

    /** Kiem ca request va dich; tra folder dich, null la goc project. */
    private String validate(String projectId, TransferRequestDto request) {
        if (request == null || request.getItems() == null || request.getItems().isEmpty()
                || request.getItems().stream()
                .anyMatch(i -> i == null || i.getType() == null || StringUtils.isNullOrBlank(i.getId()))) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "items are required");
        }
        String targetId = StringUtils.isNullOrBlank(request.getTargetFolderId())
                ? null : request.getTargetFolderId().trim();
        if (targetId != null) {
            folderRepo.findById(targetId)
                    .filter(f -> projectId.equals(f.getProjectId())
                            && !Boolean.FALSE.equals(f.getIsActive()) && !Boolean.TRUE.equals(f.getIsTrash()))
                    .orElseThrow(() -> new FileBusinessException(ErrorCode.FOLDER_NOT_FOUND));
        }
        return targetId;
    }

    /** Chay tung muc; muc loi nghiep vu khong lam dung cac muc con lai. */
    private TransferResponseDto run(TransferRequestDto request,
                                    Function<TransferRequestDto.Item, TransferResultDto> action) {
        List<TransferRequestDto.Item> items = request.getItems().stream().distinct().toList();
        Set<String> selectedFolders = new HashSet<>();
        items.stream().filter(i -> i.getType() == ItemType.FOLDER).forEach(i -> selectedFolders.add(i.getId()));

        List<TransferResultDto> results = new ArrayList<>(items.size());
        for (TransferRequestDto.Item item : items) {
            // muc nam trong folder cung duoc chon thi di theo folder do
            if (insideSelected(item, selectedFolders)) {
                results.add(result(item.getType(), item.getId(), TransferStatus.SKIPPED));
                continue;
            }
            try {
                results.add(action.apply(item));
            } catch (FileBusinessException e) {
                results.add(failed(item, e.getErrorCode()));
            } catch (UserBusinessException e) {
                results.add(failed(item, e.getErrorCode()));
            }
        }
        return new TransferResponseDto(results);
    }

    private boolean insideSelected(TransferRequestDto.Item item, Set<String> selectedFolders) {
        if (selectedFolders.isEmpty()) {
            return false;
        }
        String folderId = item.getType() == ItemType.FOLDER ? item.getId()
                : assetRepo.findById(item.getId()).map(AssetEntity::getFolderId).orElse(null);
        if (folderId == null) {
            return false;
        }
        if (item.getType() == ItemType.ASSET && selectedFolders.contains(folderId)) {
            return true;
        }
        return folderRepo.findById(folderId)
                .map(f -> f.getAncestorIds() != null && f.getAncestorIds().stream().anyMatch(selectedFolders::contains))
                .orElse(false);
    }

    private static TransferResultDto result(ItemType type, String id, TransferStatus status) {
        return TransferResultDto.builder().type(type).id(id).status(status).build();
    }

    private static TransferResultDto failed(TransferRequestDto.Item item, ErrorCode code) {
        return TransferResultDto.builder().type(item.getType()).id(item.getId()).status(TransferStatus.FAILED)
                .errorCode(code.name()).message(code.getMessage()).build();
    }
}
