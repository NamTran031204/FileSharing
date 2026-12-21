package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.AuditLogEntity;
import com.file.service.filesharing.core.entity.models.auditlog.AuditRequestInfo;
import com.file.service.filesharing.core.enums.AuditAction;
import com.file.service.filesharing.core.enums.AuditActorType;
import com.file.service.filesharing.core.enums.AuditTargetType;
import com.file.service.filesharing.core.logging.LogContext;
import org.example.filesharing.entities.dtos.auditlog.AuditLogCreateDTO;
import org.example.filesharing.repositories.AssetRepo;
import org.example.filesharing.repositories.AuditLogRepo;
import org.example.filesharing.repositories.FolderRepo;
import org.example.filesharing.services.AccessService;
import org.example.filesharing.services.AuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.slf4j.MDC;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class AuditLogServiceImplTest {

    private AuditLogRepo repo;
    private AuditLogServiceImpl service;

    @BeforeEach
    void setUp() {
        repo = mock(AuditLogRepo.class);
        when(repo.save(any(AuditLogEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new AuditLogServiceImpl(repo, mock(AuditService.class), mock(MongoTemplate.class),
                mock(AssetRepo.class), mock(FolderRepo.class), mock(AccessService.class));
    }

    @AfterEach
    void clean() {
        RequestContextHolder.resetRequestAttributes();
        MDC.clear();
    }

    private static AuditLogCreateDTO dto() {
        AuditLogCreateDTO d = new AuditLogCreateDTO();
        d.setAction(AuditAction.CREATE);
        d.setTargetType(AuditTargetType.PROJECT);
        d.setTargetId("p1");
        d.setActorType(AuditActorType.SYSTEM);
        return d;
    }

    private AuditLogEntity saved() {
        ArgumentCaptor<AuditLogEntity> cap = ArgumentCaptor.forClass(AuditLogEntity.class);
        verify(repo).save(cap.capture());
        return cap.getValue();
    }

    @Test
    void trongHttpRequestGanRequestIdIpVaUserAgent() {
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.setRemoteAddr("10.1.2.3");
        req.addHeader("User-Agent", "JUnit-UA");
        req.setAttribute(LogContext.ATTR_REQUEST_ID, "req-77");
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(req));

        service.createAuditLog(dto());

        AuditRequestInfo info = saved().getRequestInfo();
        assertEquals("req-77", info.getRequestId());
        assertEquals("10.1.2.3", info.getIpAddress());
        assertEquals("JUnit-UA", info.getUserAgent());
    }

    @Test
    void ngoaiRequestThiRequestInfoNullVaVanLuu() {
        service.createAuditLog(dto());
        assertNull(saved().getRequestInfo());
    }

    @Test
    void dtoDaCoRequestInfoThiGiuNguyen() {
        AuditLogCreateDTO d = dto();
        d.setRequestInfo(AuditRequestInfo.builder().requestId("tu-dto").build());
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        service.createAuditLog(d);
        assertEquals("tu-dto", saved().getRequestInfo().getRequestId());
    }
}
