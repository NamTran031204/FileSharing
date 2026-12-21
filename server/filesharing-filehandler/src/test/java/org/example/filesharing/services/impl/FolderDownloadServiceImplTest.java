package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.AssetEntity;
import com.file.service.filesharing.core.entity.models.FolderEntity;
import com.file.service.filesharing.core.entity.models.MetadataEntity;
import com.file.service.filesharing.core.entity.models.ProjectEntity;
import com.file.service.filesharing.core.enums.AuditAction;
import com.file.service.filesharing.core.enums.AuditTargetType;
import com.file.service.filesharing.core.enums.ProjectStatus;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import com.file.service.filesharing.core.exceptions.specException.UserBusinessException;
import com.file.service.filesharing.core.setting.RuntimeSettings;
import com.file.service.filesharing.core.setting.SettingKey;
import org.example.filesharing.entities.dtos.auditlog.AuditLogCreateDTO;
import org.example.filesharing.entities.dtos.folder.FolderDownloadCheckDTO;
import org.example.filesharing.entities.dtos.folder.FolderDownloadRequestDTO;
import org.example.filesharing.entities.dtos.folder.SelectionDownloadRequestDTO;
import org.example.filesharing.repositories.FolderRepo;
import org.example.filesharing.repositories.ProjectRepo;
import org.example.filesharing.services.AccessService;
import org.example.filesharing.services.AuditLogService;
import org.example.filesharing.services.AuditService;
import org.example.filesharing.services.FolderDownloadService.Prepared;
import org.example.filesharing.services.StorageService;
import org.example.filesharing.utils.access.Action;
import org.example.filesharing.utils.access.ResourceRef;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.util.unit.DataSize;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

/** U14-U18: kiem quyen goc, ton tai, tran file/byte, tran dong thoi va audit cua tai folder zip. */
class FolderDownloadServiceImplTest {

    private static final String P = "p1";
    private static final String OWNER = "u-owner";

    private AccessService accessService;
    private AuditService auditService;
    private AuditLogService auditLogService;
    private FolderRepo folderRepo;
    private ProjectRepo projectRepo;
    private MongoTemplate mongoTemplate;
    private StorageService storageService;
    private RuntimeSettings settings;
    private FolderDownloadServiceImpl service;
    private FolderEntity root;

    @BeforeEach
    void setUp() {
        accessService = mock(AccessService.class);
        auditService = mock(AuditService.class);
        auditLogService = mock(AuditLogService.class);
        folderRepo = mock(FolderRepo.class);
        projectRepo = mock(ProjectRepo.class);
        mongoTemplate = mock(MongoTemplate.class);
        storageService = mock(StorageService.class);
        settings = mock(RuntimeSettings.class);
        service = new FolderDownloadServiceImpl(accessService, auditService, auditLogService, folderRepo, projectRepo,
                mongoTemplate, storageService, settings);

        ProjectEntity project = ProjectEntity.builder().projectId(P).projectName("Du an").ownerId(OWNER)
                .status(ProjectStatus.ACTIVE).collaborators(new ArrayList<>()).build();
        root = FolderEntity.builder().folderId("r").projectId(P).folderName("R").grants(new ArrayList<>()).build();
        root.setIsActive(true);
        root.setIsTrash(false);

        when(auditService.getCurrentUserId()).thenReturn(OWNER);
        when(projectRepo.findById(P)).thenReturn(Optional.of(project));
        when(folderRepo.findById("r")).thenReturn(Optional.of(root));
        when(folderRepo.findByProjectId(P)).thenReturn(List.of(root));
        when(accessService.chain("r")).thenReturn(List.of(root));
        when(mongoTemplate.find(any(Query.class), eq(AssetEntity.class))).thenReturn(List.of(
                AssetEntity.builder().assetId("a1").assetName("a1").projectId(P).folderId("r").build(),
                AssetEntity.builder().assetId("a2").assetName("a2").projectId(P).folderId("r").build()));
        when(mongoTemplate.find(any(Query.class), eq(MetadataEntity.class))).thenReturn(List.of(
                MetadataEntity.builder().assetId("a1").versionNumber(1).objectName("o1").fileName("a1.jpg").fileSize(10L).build(),
                MetadataEntity.builder().assetId("a1").versionNumber(2).objectName("o1v2").fileName("a1.jpg").fileSize(15L).build(),
                MetadataEntity.builder().assetId("a2").versionNumber(1).objectName("o2").fileName("a2.jpg").fileSize(20L).build()));
        when(settings.intValue(SettingKey.DOWNLOAD_FOLDER_MAX_FILES)).thenReturn(10_000);
        when(settings.dataSize(SettingKey.DOWNLOAD_FOLDER_MAX_BYTES)).thenReturn(DataSize.ofGigabytes(50));
        when(settings.intValue(SettingKey.DOWNLOAD_FOLDER_MAX_CONCURRENT)).thenReturn(2);
    }

    // ---------- U14 ----------

    @Test
    void kiemDownloadTaiFolderGocHoacProject() {
        FolderDownloadCheckDTO dto = service.check(new FolderDownloadRequestDTO(P, "r"));
        verify(accessService).require(ResourceRef.folder("r"), Action.DOWNLOAD);
        assertEquals("R", dto.getRootName());
        assertEquals(2, dto.getFileCount());
        // a1 lay phien ban moi nhat (15 byte)
        assertEquals(35, dto.getTotalBytes());
        assertEquals(0, dto.getSkippedCount());

        FolderDownloadCheckDTO projectDto = service.check(new FolderDownloadRequestDTO(P, null));
        verify(accessService).require(ResourceRef.project(P), Action.DOWNLOAD);
        assertEquals("Du an", projectDto.getRootName());
    }

    @Test
    void loiQuyenTuAccessServiceDuocNemTiep() {
        when(accessService.require(ResourceRef.folder("r"), Action.DOWNLOAD))
                .thenThrow(new FileBusinessException(ErrorCode.ACTION_NOT_ALLOWED));
        FileBusinessException e = assertThrows(FileBusinessException.class, () -> service.prepare(P, "r"));
        assertEquals(ErrorCode.ACTION_NOT_ALLOWED, e.getErrorCode());
        verifyNoInteractions(auditLogService);
    }

    // ---------- U19b ----------

    @Test
    void checkTraEntriesKhopKeHoachKhongGhiAudit() {
        FolderDownloadCheckDTO dto = service.check(new FolderDownloadRequestDTO(P, "r"));

        assertEquals(List.of("R/", "R/a1.jpg", "R/a2.jpg"),
                dto.getEntries().stream().map(FolderDownloadCheckDTO.Entry::getPath).toList());
        FolderDownloadCheckDTO.Entry dir = dto.getEntries().get(0);
        assertTrue(dir.isDirectory());
        assertNull(dir.getSize());
        assertFalse(dto.getEntries().get(1).isDirectory());
        assertEquals(15L, dto.getEntries().get(1).getSize());
        assertTrue(dto.getEntries().stream().noneMatch(FolderDownloadCheckDTO.Entry::isLocked));
        verifyNoInteractions(auditLogService);
    }

    // ---------- U15 ----------

    @Test
    void folderTrashInactiveHoacKhacProjectLaNotFound() {
        root.setIsTrash(true);
        assertEquals(ErrorCode.FOLDER_NOT_FOUND,
                assertThrows(FileBusinessException.class, () -> service.check(new FolderDownloadRequestDTO(P, "r"))).getErrorCode());

        root.setIsTrash(false);
        root.setIsActive(false);
        assertEquals(ErrorCode.FOLDER_NOT_FOUND,
                assertThrows(FileBusinessException.class, () -> service.prepare(P, "r")).getErrorCode());

        root.setIsActive(true);
        assertEquals(ErrorCode.FOLDER_NOT_FOUND,
                assertThrows(FileBusinessException.class, () -> service.check(new FolderDownloadRequestDTO("p-khac", "r"))).getErrorCode());

        assertEquals(ErrorCode.BAD_REQUEST,
                assertThrows(UserBusinessException.class, () -> service.check(new FolderDownloadRequestDTO(" ", "r"))).getErrorCode());
        verify(accessService, never()).require(any(), any());
    }

    // ---------- U16 ----------

    @Test
    void vuotTranFileHoacByteTraTooLarge() {
        when(settings.intValue(SettingKey.DOWNLOAD_FOLDER_MAX_FILES)).thenReturn(1);
        assertEquals(ErrorCode.FOLDER_DOWNLOAD_TOO_LARGE,
                assertThrows(FileBusinessException.class, () -> service.check(new FolderDownloadRequestDTO(P, "r"))).getErrorCode());
        assertEquals(ErrorCode.FOLDER_DOWNLOAD_TOO_LARGE,
                assertThrows(FileBusinessException.class, () -> service.prepare(P, "r")).getErrorCode());

        when(settings.intValue(SettingKey.DOWNLOAD_FOLDER_MAX_FILES)).thenReturn(10_000);
        when(settings.dataSize(SettingKey.DOWNLOAD_FOLDER_MAX_BYTES)).thenReturn(DataSize.ofBytes(34));
        assertEquals(ErrorCode.FOLDER_DOWNLOAD_TOO_LARGE,
                assertThrows(FileBusinessException.class, () -> service.prepare(P, "r")).getErrorCode());

        verify(storageService, never()).openObject(anyString());
        verifyNoInteractions(auditLogService);
    }

    // ---------- U17 ----------

    @Test
    void tranDongThoiVaTraCho() {
        Prepared first = service.prepare(P, "r");
        Prepared second = service.prepare(P, "r");
        assertEquals(ErrorCode.FOLDER_DOWNLOAD_BUSY,
                assertThrows(FileBusinessException.class, () -> service.prepare(P, "r")).getErrorCode());

        first.close();
        // close lan 2 khong tra them cho
        first.close();
        Prepared third = service.prepare(P, "r");
        assertEquals(ErrorCode.FOLDER_DOWNLOAD_BUSY,
                assertThrows(FileBusinessException.class, () -> service.prepare(P, "r")).getErrorCode());

        second.close();
        third.close();
    }

    @Test
    void auditLoiThiTraChoNgay() {
        when(auditLogService.createAuditLog(any())).thenThrow(new RuntimeException("mongo loi"));
        assertThrows(RuntimeException.class, () -> service.prepare(P, "r"));
        assertThrows(RuntimeException.class, () -> service.prepare(P, "r"));
        // neu cho khong duoc tra thi lan 3 da la BUSY
        RuntimeException e = assertThrows(RuntimeException.class, () -> service.prepare(P, "r"));
        assertFalse(e instanceof FileBusinessException);
    }

    // ---------- tai nhieu muc da chon ----------

    private static SelectionDownloadRequestDTO selection(List<String> assetIds, List<String> folderIds) {
        return new SelectionDownloadRequestDTO(P, assetIds, folderIds);
    }

    private static AssetEntity active(String id, String projectId, boolean trash) {
        AssetEntity a = AssetEntity.builder().assetId(id).assetName(id).projectId(projectId).folderId("r").build();
        a.setIsActive(true);
        a.setIsTrash(trash);
        return a;
    }

    private ErrorCode selectionError(SelectionDownloadRequestDTO request) {
        return assertThrows(RuntimeException.class, () -> service.checkSelection(request)) instanceof FileBusinessException f
                ? f.getErrorCode() : ErrorCode.BAD_REQUEST;
    }

    @Test
    void chonNhieuMucKiemQuyenTungMuc() {
        when(mongoTemplate.find(any(Query.class), eq(AssetEntity.class)))
                .thenReturn(List.of(active("a1", P, false), active("a2", P, false)));

        assertEquals(2, service.checkSelection(selection(List.of("a1", "a2"), null)).getFileCount());

        verify(accessService).require(ResourceRef.asset("a1"), Action.DOWNLOAD);
        verify(accessService).require(ResourceRef.asset("a2"), Action.DOWNLOAD);
        verify(accessService, never()).require(ResourceRef.project(P), Action.DOWNLOAD);
    }

    @Test
    void motMucKhongQuyenThiTuChoiCaYeuCau() {
        when(mongoTemplate.find(any(Query.class), eq(AssetEntity.class)))
                .thenReturn(List.of(active("a1", P, false)));
        when(accessService.require(ResourceRef.asset("a1"), Action.DOWNLOAD))
                .thenThrow(new FileBusinessException(ErrorCode.ACTION_NOT_ALLOWED));

        assertEquals(ErrorCode.ACTION_NOT_ALLOWED, selectionError(selection(List.of("a1"), List.of("r"))));
        assertThrows(FileBusinessException.class, () -> service.prepareSelection(selection(List.of("a1"), null)));
        verifyNoInteractions(auditLogService);
    }

    @Test
    void mucKhongTonTaiKhacProjectHoacTrongThungRacBiTuChoi() {
        when(mongoTemplate.find(any(Query.class), eq(AssetEntity.class))).thenReturn(List.of());
        assertEquals(ErrorCode.FILE_NOT_FOUND, selectionError(selection(List.of("khong-co"), null)));
        when(mongoTemplate.find(any(Query.class), eq(AssetEntity.class))).thenReturn(List.of(active("a1", "p-khac", false)));
        assertEquals(ErrorCode.FILE_NOT_FOUND, selectionError(selection(List.of("a1"), null)));
        when(mongoTemplate.find(any(Query.class), eq(AssetEntity.class))).thenReturn(List.of(active("a1", P, true)));
        assertEquals(ErrorCode.FILE_NOT_FOUND, selectionError(selection(List.of("a1"), null)));
        root.setIsTrash(true);
        assertEquals(ErrorCode.FOLDER_NOT_FOUND, selectionError(selection(null, List.of("r"))));
        verify(accessService, never()).require(any(), any());
    }

    @Test
    void soMucPhaiTu1Den100() {
        assertEquals(ErrorCode.BAD_REQUEST, selectionError(selection(null, null)));
        List<String> many = java.util.stream.IntStream.range(0, 101).mapToObj(i -> "a" + i).toList();
        assertEquals(ErrorCode.BAD_REQUEST, selectionError(selection(many, null)));
    }

    @Test
    void chonNhieuMucVanApTranDungLuong() {
        when(settings.dataSize(SettingKey.DOWNLOAD_FOLDER_MAX_BYTES)).thenReturn(DataSize.ofBytes(1));
        assertEquals(ErrorCode.FOLDER_DOWNLOAD_TOO_LARGE, selectionError(selection(null, List.of("r"))));
    }

    // ---------- U18 ----------

    @Test
    void auditMotLanMoiPrepareKhongGhiKhiCheck() {
        service.check(new FolderDownloadRequestDTO(P, "r"));
        verifyNoInteractions(auditLogService);

        try (Prepared p = service.prepare(P, "r")) {
            assertEquals("FOLDER", p.rootType());
        }
        try (Prepared p = service.prepare(P, null)) {
            assertEquals("PROJECT", p.rootType());
        }
        ArgumentCaptor<AuditLogCreateDTO> captor = ArgumentCaptor.forClass(AuditLogCreateDTO.class);
        verify(auditLogService, times(2)).createAuditLog(captor.capture());
        AuditLogCreateDTO folderAudit = captor.getAllValues().get(0);
        assertEquals(AuditAction.DOWNLOAD, folderAudit.getAction());
        assertEquals(AuditTargetType.FOLDER, folderAudit.getTargetType());
        assertEquals("r", folderAudit.getTargetId());
        assertEquals("R", folderAudit.getTargetName());
        assertEquals(AuditTargetType.PROJECT, captor.getAllValues().get(1).getTargetType());
        assertEquals(P, captor.getAllValues().get(1).getTargetId());
    }
}
