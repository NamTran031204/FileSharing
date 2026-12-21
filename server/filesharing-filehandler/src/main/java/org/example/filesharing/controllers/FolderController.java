package org.example.filesharing.controllers;

import lombok.RequiredArgsConstructor;
import com.file.service.filesharing.core.entity.CommonResponse;
import com.file.service.filesharing.core.entity.PageRequestDto;
import com.file.service.filesharing.core.entity.PageResult;
import org.example.filesharing.entities.dtos.folder.FolderArchiveResponseDTO;
import org.example.filesharing.entities.dtos.folder.FolderCreateRequestDTO;
import org.example.filesharing.entities.dtos.folder.FolderDetailDTO;
import org.example.filesharing.entities.dtos.folder.FolderFilterRequestDTO;
import org.example.filesharing.entities.dtos.folder.FolderListItemDTO;
import org.example.filesharing.entities.dtos.folder.FolderTreeCreateRequestDTO;
import org.example.filesharing.entities.dtos.folder.FolderTreeCreateResponseDTO;
import org.example.filesharing.entities.dtos.folder.FolderTreeResponseDTO;
import org.example.filesharing.entities.dtos.folder.FolderUpdateRequestDTO;
import com.file.service.filesharing.core.entity.models.FolderEntity;
import jakarta.servlet.http.HttpServletResponse;
import org.example.filesharing.entities.dtos.folder.FolderDownloadCheckDTO;
import org.example.filesharing.entities.dtos.folder.FolderDownloadRequestDTO;
import org.example.filesharing.entities.dtos.folder.SelectionDownloadRequestDTO;
import org.example.filesharing.services.FolderDownloadService;
import org.example.filesharing.services.FolderService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.web.bind.annotation.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("api/folder")
@RequiredArgsConstructor
public class FolderController {

    private final FolderService folderService;
    private final FolderDownloadService folderDownloadService;

    @PostMapping("/create-new")
    public CommonResponse<FolderEntity> createNewFolder(@RequestBody FolderCreateRequestDTO request) {
        return CommonResponse.success(folderService.createNewFolder(request));
    }

    @PostMapping("/create-tree")
    public CommonResponse<FolderTreeCreateResponseDTO> createFolderTree(@RequestBody FolderTreeCreateRequestDTO request) {
        return CommonResponse.success(folderService.createFolderTree(request));
    }

    @PostMapping("/update-detail")
    public CommonResponse<FolderEntity> updateFolderDetail(@RequestBody FolderUpdateRequestDTO request) {
        return CommonResponse.success(folderService.updateFolderDetail(request));
    }

    @GetMapping("/get-by-id/{folderId}")
    public CommonResponse<FolderDetailDTO> getFolderById(@PathVariable("folderId") String folderId) {
        return CommonResponse.success(folderService.getFolderById(folderId));
    }

    @PostMapping("/get-page")
    public CommonResponse<PageResult<FolderListItemDTO>> getFolderPage(@RequestBody PageRequestDto<FolderFilterRequestDTO> dto) {
        return CommonResponse.success(folderService.getFolderPage(dto));
    }

    @GetMapping("/get-tree/{projectId}")
    public CommonResponse<FolderTreeResponseDTO> getFolderTree(
            @PathVariable("projectId") String projectId) {
        return CommonResponse.success(folderService.getFolderTree(projectId));
    }

    @PostMapping("/move-to-trash/{folderId}")
    public CommonResponse<FolderArchiveResponseDTO> archiveFolder(@PathVariable("folderId") String folderId) {
        return CommonResponse.success(folderService.archiveFolder(folderId));
    }

    @PostMapping("/restore-from-trash/{folderId}")
    public CommonResponse<FolderEntity> restoreFolder(@PathVariable("folderId") String folderId) {
        return CommonResponse.success(folderService.restoreFolder(folderId));
    }

    @PostMapping("/get-trash")
    public CommonResponse<PageResult<FolderListItemDTO>> getFolderTrash(@RequestBody PageRequestDto<FolderFilterRequestDTO> dto) {
        return CommonResponse.success(folderService.getFolderTrash(dto));
    }

    @DeleteMapping("/delete/{folderId}")
    public CommonResponse<String> deleteFolder(@PathVariable("folderId") String folderId) {
        folderService.deleteFolder(folderId);
        return CommonResponse.success("Folder permanently deleted");
    }

    @PostMapping("/download-zip/check")
    public CommonResponse<FolderDownloadCheckDTO> checkFolderDownload(@RequestBody FolderDownloadRequestDTO request) {
        return CommonResponse.success(folderDownloadService.check(request));
    }

    // ghi dong bo thang vao response: StreamingResponseBody chay async, bi async timeout cat luot tai dai.
    // prepare kiem xong moi thu truoc khi cham vao response nen loi van tra JSON qua GlobalExceptionHandler
    @GetMapping("/download-zip")
    public void downloadFolderZip(@RequestParam("projectId") String projectId,
                                  @RequestParam(value = "folderId", required = false) String folderId,
                                  HttpServletResponse response) throws IOException {
        writeZip(folderDownloadService.prepare(projectId, folderId), response);
    }

    @PostMapping("/download-zip/check-selection")
    public CommonResponse<FolderDownloadCheckDTO> checkSelectionDownload(@RequestBody SelectionDownloadRequestDTO request) {
        return CommonResponse.success(folderDownloadService.checkSelection(request));
    }

    @GetMapping("/download-zip/selection")
    public void downloadSelectionZip(@RequestParam("projectId") String projectId,
                                     @RequestParam(value = "assetIds", required = false) List<String> assetIds,
                                     @RequestParam(value = "folderIds", required = false) List<String> folderIds,
                                     HttpServletResponse response) throws IOException {
        writeZip(folderDownloadService.prepareSelection(
                new SelectionDownloadRequestDTO(projectId, assetIds, folderIds)), response);
    }

    private void writeZip(FolderDownloadService.Prepared reserved, HttpServletResponse response) throws IOException {
        try (FolderDownloadService.Prepared prepared = reserved) {
            response.setContentType("application/zip");
            response.setHeader(HttpHeaders.CONTENT_DISPOSITION, ContentDisposition.attachment()
                    .filename(prepared.plan().rootName() + ".zip", StandardCharsets.UTF_8)
                    .build()
                    .toString());
            folderDownloadService.stream(prepared, response.getOutputStream());
        }
    }
}
