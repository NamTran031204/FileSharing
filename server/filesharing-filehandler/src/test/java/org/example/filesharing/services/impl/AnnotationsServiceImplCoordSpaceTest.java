package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.AnnotationsEntity;
import com.file.service.filesharing.core.entity.models.AssetEntity;
import com.file.service.filesharing.core.exceptions.specException.UserBusinessException;
import org.example.filesharing.entities.dtos.annotations.AnnotationCreateDTO;
import org.example.filesharing.repositories.AnnotationsRepo;
import org.example.filesharing.repositories.AssetRepo;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.MockitoAnnotations;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** He toa do ghi chu video: null cho du lieu cu, FRAME_1920 cho du lieu moi, gia tri khac bi tu choi. */
class AnnotationsServiceImplCoordSpaceTest {

    @Mock private AnnotationsRepo annotationsRepo;
    @Mock private AssetRepo assetRepo;
    @Mock private org.example.filesharing.services.AuditService auditService;
    @Mock private org.example.filesharing.services.SseService sseService;
    @Mock private org.springframework.data.mongodb.core.MongoTemplate mongoTemplate;
    @Mock private org.example.filesharing.repositories.UserRepo userRepo;
    @Mock private org.example.filesharing.services.AssetAccessService assetAccessService;
    @Mock private ActivityNotificationService activityNotificationService;
    @InjectMocks private AnnotationsServiceImpl service;

    @BeforeEach
    void setUp() {
        MockitoAnnotations.openMocks(this);
        // field cua lop cha khong qua constructor
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                org.example.filesharing.services.baseService.BaseAuditService.class, "auditService", auditService,
                org.example.filesharing.services.AuditService.class);
        when(assetRepo.findById("a1")).thenReturn(Optional.of(AssetEntity.builder().assetId("a1").build()));
        when(annotationsRepo.save(any())).thenAnswer(i -> i.getArgument(0));
    }

    private static AnnotationCreateDTO dto(String coordSpace) {
        AnnotationCreateDTO dto = new AnnotationCreateDTO();
        dto.setAssetId("a1");
        dto.setVersionNumber(1);
        dto.setCoordSpace(coordSpace);
        return dto;
    }

    @Test
    void luuHeToaDoVaChapNhanDeTrong() {
        assertEquals("FRAME_1920", service.createAnnotation(dto("FRAME_1920")).getCoordSpace());
        assertNull(service.createAnnotation(dto(null)).getCoordSpace());
    }

    @Test
    void heToaDoLaBiTuChoi() {
        assertThrows(UserBusinessException.class, () -> service.createAnnotation(dto("PIXEL")));
        ArgumentCaptor<AnnotationsEntity> saved = ArgumentCaptor.forClass(AnnotationsEntity.class);
        verify(annotationsRepo, never()).save(saved.capture());
    }
}
