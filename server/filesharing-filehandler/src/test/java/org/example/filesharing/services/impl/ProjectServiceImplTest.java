package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.models.FolderEntity;
import com.file.service.filesharing.core.entity.models.ProjectEntity;
import com.file.service.filesharing.core.entity.models.project.ProjectCollaborator;
import com.file.service.filesharing.core.enums.ProjectStatus;
import com.file.service.filesharing.core.enums.access.AccessRole;
import com.file.service.filesharing.core.enums.auth.UserGrantedRole;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import com.file.service.filesharing.core.exceptions.specException.UserBusinessException;
import org.example.filesharing.entities.dtos.access.MyAccessDTO;
import org.example.filesharing.entities.dtos.folder.FolderBreadcrumbItemDTO;
import org.example.filesharing.entities.dtos.project.ProjectCollaboratorDTO;
import org.example.filesharing.entities.dtos.project.ProjectCreateUpdateDTO;
import org.example.filesharing.entities.dtos.project.ProjectDetailDTO;
import org.example.filesharing.entities.models.UserEntity;
import org.example.filesharing.repositories.ProjectRepo;
import org.example.filesharing.repositories.ReviewSessionRepo;
import org.example.filesharing.repositories.UserRepo;
import org.example.filesharing.services.AccessService;
import org.example.filesharing.services.AuditLogService;
import org.example.filesharing.services.AuditService;
import org.example.filesharing.utils.access.AccessContext;
import org.example.filesharing.utils.access.Action;
import org.example.filesharing.utils.access.ResourceRef;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.mockito.ArgumentCaptor;
import com.mongodb.client.result.UpdateResult;
import com.file.service.filesharing.core.entity.PageRequestDto;
import com.file.service.filesharing.core.enums.AuditAction;
import org.example.filesharing.entities.dtos.auditlog.AuditLogCreateDTO;
import org.example.filesharing.entities.dtos.project.ProjectFilterDTO;
import org.bson.Document;
import org.springframework.data.mongodb.core.query.UpdateDefinition;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

/** Project service kiem quyen qua AccessService, khong admin bypass (T12). */
class ProjectServiceImplTest {

    private static final String PX = "px";
    private static final String OWNER = "u1";
    private static final String MANAGER = "u3";
    private static final String MEMBER = "u2";

    private AccessService accessService;
    private AuditService auditService;
    private AuditLogService auditLogService;
    private MongoTemplate mongoTemplate;
    private ProjectRepo projectRepo;
    private UserRepo userRepo;
    private org.example.filesharing.services.NotificationDispatchService notificationDispatchService;
    private ProjectServiceImpl service;
    private ProjectEntity project;

    @BeforeEach
    void setUp() {
        projectRepo = mock(ProjectRepo.class);
        userRepo = mock(UserRepo.class);
        accessService = mock(AccessService.class);
        auditService = mock(AuditService.class);
        mongoTemplate = mock(MongoTemplate.class);
        auditLogService = mock(AuditLogService.class);
        notificationDispatchService = mock(org.example.filesharing.services.NotificationDispatchService.class);
        service = new ProjectServiceImpl(projectRepo, userRepo, mock(ReviewSessionRepo.class),
                mongoTemplate, auditService, auditLogService, accessService,
                notificationDispatchService);

        project = ProjectEntity.builder().projectId(PX).ownerId(OWNER).status(ProjectStatus.ACTIVE)
                .collaborators(new ArrayList<>(List.of(
                        collaborator(OWNER, AccessRole.MANAGER),
                        collaborator(MANAGER, AccessRole.MANAGER),
                        collaborator(MEMBER, AccessRole.EDITOR))))
                .build();
        project.setIsActive(true);
        when(projectRepo.findById(PX)).thenReturn(Optional.of(project));
    }

    private static ProjectCollaborator collaborator(String userId, AccessRole role) {
        return ProjectCollaborator.builder().userId(userId).role(role).build();
    }

    private void loginAs(String userId, UserGrantedRole... roles) {
        UserEntity user = UserEntity.builder().userId(userId).userGrantedRoles(new ArrayList<>(List.of(roles))).build();
        when(auditService.getCurrentUser()).thenReturn(user);
        when(auditService.getCurrentUserId()).thenReturn(userId);
    }

    private static AccessContext ctx(AccessRole own) {
        return new AccessContext(own, null, own, null, true, ProjectStatus.ACTIVE, false, List.of());
    }

    private static MyAccessDTO noAccess() {
        return MyAccessDTO.builder().capabilities(List.of()).sources(List.of()).build();
    }

    private static FileBusinessException denied() {
        return new FileBusinessException(ErrorCode.ACCESS_DENIED);
    }

    @Test
    void adminWithoutRoleIsDeniedOnGetById() {
        loginAs("admin", UserGrantedRole.ROLE_SA);
        when(accessService.myAccess(ResourceRef.project(PX))).thenReturn(noAccess());
        when(accessService.require(ResourceRef.project(PX), Action.VIEW)).thenThrow(denied());

        FileBusinessException e = assertThrows(FileBusinessException.class, () -> service.getProjectById(PX));

        assertEquals(ErrorCode.ACCESS_DENIED, e.getErrorCode());
    }

    @Test
    void memberGetsFullProjectWithMyAccess() {
        loginAs(MEMBER);
        MyAccessDTO my = MyAccessDTO.builder().role(AccessRole.EDITOR).ownRole(AccessRole.EDITOR)
                .capabilities(List.of(Action.VIEW, Action.UPLOAD)).sources(List.of()).build();
        when(accessService.myAccess(ResourceRef.project(PX))).thenReturn(my);

        ProjectDetailDTO dto = service.getProjectById(PX);

        assertEquals(OWNER, dto.getOwnerId());
        assertEquals(3, dto.getCollaborators().size());
        assertSame(my, dto.getMyAccess());
        assertNull(dto.getAccessRoots());
        verify(mongoTemplate, never()).find(any(Query.class), eq(FolderEntity.class));
    }

    @Test
    void projectResponsesCarryNoTokenOrVisibility() throws Exception {
        // P6 da xoa truong cu khoi ProjectEntity; giu kiem response khong co lai cac khoa nay
        loginAs(OWNER);
        when(accessService.myAccess(ResourceRef.project(PX))).thenReturn(MyAccessDTO.builder()
                .role(AccessRole.OWNER).ownRole(AccessRole.OWNER).capabilities(List.of(Action.VIEW)).sources(List.of()).build());

        com.fasterxml.jackson.databind.ObjectMapper json = new com.fasterxml.jackson.databind.ObjectMapper().findAndRegisterModules();
        // entity: get-page, create-new, update-detail, status... tra thang ProjectEntity
        for (Object body : List.of(service.getProjectById(PX), project)) {
            String s = json.writeValueAsString(body);
            for (String banned : List.of("shareToken", "shareExpiry", "\"visibility\"", "projectRole", "projectPermissions")) {
                org.junit.jupiter.api.Assertions.assertFalse(s.contains(banned), banned + " in " + s);
            }
        }
    }

    @Test
    void folderOnlyGuestGetsReducedProjectWithAccessRoots() {
        loginAs("u-guest");
        project.setProjectName("PX-ws2");
        when(accessService.myAccess(ResourceRef.project(PX))).thenReturn(noAccess());
        FolderEntity f1 = FolderEntity.builder().folderId("f1").projectId(PX).folderName("Gui khach").level(1).build();
        FolderEntity f1a = FolderEntity.builder().folderId("f1a").projectId(PX).parentFolderId("f1").folderName("F1a").build();
        List<FolderEntity> folders = List.of(f1, f1a);
        when(mongoTemplate.find(any(Query.class), eq(FolderEntity.class))).thenReturn(folders);
        when(accessService.filterVisible(project, folders)).thenReturn(folders);

        ProjectDetailDTO dto = service.getProjectById(PX);

        assertEquals("PX-ws2", dto.getProjectName());
        assertEquals(ProjectStatus.ACTIVE, dto.getStatus());
        assertNull(dto.getMyAccess().getRole());
        assertEquals(List.of("f1"), dto.getAccessRoots().stream().map(FolderBreadcrumbItemDTO::getFolderId).toList());
        assertEquals("Gui khach", dto.getAccessRoots().get(0).getFolderName());
        assertNull(dto.getCollaborators());
        assertNull(dto.getOwnerId());
        verify(accessService, never()).require(any(), any());
    }

    private void matched(long n) {
        when(mongoTemplate.updateFirst(any(Query.class), any(UpdateDefinition.class), eq(ProjectEntity.class)))
                .thenReturn(UpdateResult.acknowledged(n, n, null));
    }

    private void neverWritten() {
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(ProjectEntity.class));
        verifyNoInteractions(auditLogService);
    }

    private Document sentSet(ArgumentCaptor<UpdateDefinition> u) {
        return (Document) ((Update) u.getValue()).getUpdateObject().get("$set");
    }

    @Test
    void statusEndpointRejectsArchivedAndAlwaysNeedsManageProject() {
        loginAs(MANAGER);
        when(accessService.require(any(), any())).thenThrow(denied());

        UserBusinessException e = assertThrows(UserBusinessException.class,
                () -> service.updateProjectStatus(PX, ProjectStatus.ARCHIVED));
        assertEquals(ErrorCode.BAD_REQUEST, e.getErrorCode());
        verify(accessService, never()).require(any(), any());
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(ProjectEntity.class));

        assertThrows(FileBusinessException.class, () -> service.updateProjectStatus(PX, ProjectStatus.COMPLETED));
        verify(accessService).require(ResourceRef.project(PX), Action.MANAGE_PROJECT);

        project.setStatus(ProjectStatus.ARCHIVED);
        clearInvocations(accessService);
        assertThrows(FileBusinessException.class, () -> service.updateProjectStatus(PX, ProjectStatus.ACTIVE));
        verify(accessService).require(ResourceRef.project(PX), Action.MANAGE_PROJECT);
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(ProjectEntity.class));
    }

    @Test
    void archiveFromCompletedStoresStatusBeforeTrashWithConditionAndAudit() {
        loginAs(OWNER);
        project.setStatus(ProjectStatus.COMPLETED);
        when(accessService.require(any(), any())).thenReturn(ctx(AccessRole.OWNER));
        matched(1);

        service.archiveProject(PX);

        ArgumentCaptor<Query> q = ArgumentCaptor.forClass(Query.class);
        ArgumentCaptor<UpdateDefinition> u = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongoTemplate).updateFirst(q.capture(), u.capture(), eq(ProjectEntity.class));
        Document set = sentSet(u);
        assertEquals(ProjectStatus.COMPLETED, set.get("statusBeforeTrash"));
        assertEquals(ProjectStatus.ARCHIVED, set.get("status"));
        assertNotNull(set.get("trashedAt"));
        String query = q.getValue().getQueryObject().toString();
        assertTrue(query.contains("status") && query.contains("ACTIVE") && query.contains("COMPLETED"), query);
        assertTrue(query.contains("isActive"), query);
        ArgumentCaptor<AuditLogCreateDTO> a = ArgumentCaptor.forClass(AuditLogCreateDTO.class);
        verify(auditLogService).createAuditLog(a.capture());
        assertEquals(AuditAction.TRASH, a.getValue().getAction());
    }

    @Test
    void archiveWhenAlreadyArchivedIsBadRequestAndWritesNothing() {
        loginAs(OWNER);
        project.setStatus(ProjectStatus.ARCHIVED);
        when(accessService.require(any(), any())).thenReturn(ctx(AccessRole.OWNER));

        UserBusinessException e = assertThrows(UserBusinessException.class, () -> service.archiveProject(PX));

        assertEquals(ErrorCode.BAD_REQUEST, e.getErrorCode());
        neverWritten();
    }

    @Test
    void archiveLostRaceIsBadRequestWithoutAudit() {
        loginAs(OWNER);
        when(accessService.require(any(), any())).thenReturn(ctx(AccessRole.OWNER));
        matched(0);

        UserBusinessException e = assertThrows(UserBusinessException.class, () -> service.archiveProject(PX));

        assertEquals(ErrorCode.BAD_REQUEST, e.getErrorCode());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void restoreReturnsToStatusBeforeTrashAndAuditsRestore() {
        loginAs(OWNER);
        project.setStatus(ProjectStatus.ARCHIVED);
        project.setStatusBeforeTrash(ProjectStatus.COMPLETED);
        when(accessService.require(any(), any())).thenReturn(ctx(AccessRole.OWNER));
        matched(1);

        service.restoreProject(PX);

        ArgumentCaptor<UpdateDefinition> u = ArgumentCaptor.forClass(UpdateDefinition.class);
        verify(mongoTemplate).updateFirst(any(Query.class), u.capture(), eq(ProjectEntity.class));
        assertEquals(ProjectStatus.COMPLETED, sentSet(u).get("status"));
        Document unset = (Document) ((Update) u.getValue()).getUpdateObject().get("$unset");
        assertTrue(unset.containsKey("trashedAt") && unset.containsKey("statusBeforeTrash"), unset.toString());
        ArgumentCaptor<AuditLogCreateDTO> a = ArgumentCaptor.forClass(AuditLogCreateDTO.class);
        verify(auditLogService).createAuditLog(a.capture());
        assertEquals(AuditAction.RESTORE, a.getValue().getAction());
    }

    @Test
    void restoreLostRaceIsBadRequestWithoutAudit() {
        loginAs(OWNER);
        project.setStatus(ProjectStatus.ARCHIVED);
        when(accessService.require(any(), any())).thenReturn(ctx(AccessRole.OWNER));
        matched(0);

        UserBusinessException e = assertThrows(UserBusinessException.class, () -> service.restoreProject(PX));

        assertEquals(ErrorCode.BAD_REQUEST, e.getErrorCode());
        verifyNoInteractions(auditLogService);
    }

    @Test
    void deleteWhenActiveIsBadRequestAndWritesNothing() {
        loginAs(OWNER);
        when(accessService.require(any(), any())).thenReturn(ctx(AccessRole.OWNER));

        UserBusinessException e = assertThrows(UserBusinessException.class, () -> service.deleteProject(PX));

        assertEquals(ErrorCode.BAD_REQUEST, e.getErrorCode());
        neverWritten();
    }

    @Test
    void deletedProjectIsProjectNotFound() {
        loginAs(OWNER);
        project.setIsActive(false);

        FileBusinessException e = assertThrows(FileBusinessException.class, () -> service.archiveProject(PX));

        assertEquals(ErrorCode.PROJECT_NOT_FOUND, e.getErrorCode());
        verify(accessService, never()).require(any(), any());
    }

    @Test
    void getPageArchivedFilterIsOwnerOnlyAndDefaultHidesArchived() {
        loginAs(OWNER);
        ProjectFilterDTO filter = new ProjectFilterDTO();
        filter.setStatus(ProjectStatus.ARCHIVED);
        PageRequestDto<ProjectFilterDTO> req = new PageRequestDto<>();
        req.setFilter(filter);

        service.getProjectPage(req);

        ArgumentCaptor<Query> q = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate).count(q.capture(), eq(ProjectEntity.class));
        String json = q.getValue().getQueryObject().toString();
        assertTrue(json.contains("ownerId=" + OWNER), json);
        assertFalse(json.contains("collaborators"), json);

        clearInvocations(mongoTemplate);
        PageRequestDto<ProjectFilterDTO> empty = new PageRequestDto<>();
        empty.setFilter(new ProjectFilterDTO());
        service.getProjectPage(empty);
        verify(mongoTemplate).count(q.capture(), eq(ProjectEntity.class));
        String json2 = q.getValue().getQueryObject().toString();
        assertTrue(json2.contains("$ne") && json2.contains("ARCHIVED"), json2);
    }

    @Test
    void updateDetailWithArchivedStatusIsBadRequestBeforeRequire() {
        loginAs(OWNER);
        ProjectCreateUpdateDTO dto = new ProjectCreateUpdateDTO();
        dto.setProjectId(PX);
        dto.setStatus(ProjectStatus.ARCHIVED);

        UserBusinessException e = assertThrows(UserBusinessException.class, () -> service.updateProjectDetail(dto));

        assertEquals(ErrorCode.BAD_REQUEST, e.getErrorCode());
        verify(accessService, never()).require(any(), any());
        verify(mongoTemplate, never()).updateFirst(any(Query.class), any(UpdateDefinition.class), eq(ProjectEntity.class));
    }

    @Test
    void updateDetailWithCollaboratorsIsBadRequest() {
        // thanh vien chi doi qua /api/access (design 6.2)
        loginAs(OWNER);
        when(accessService.require(any(), any())).thenReturn(ctx(AccessRole.OWNER));
        ProjectCreateUpdateDTO dto = new ProjectCreateUpdateDTO();
        dto.setProjectId(PX);
        dto.setCollaborators(List.of());

        UserBusinessException e = assertThrows(UserBusinessException.class, () -> service.updateProjectDetail(dto));

        assertEquals(ErrorCode.BAD_REQUEST, e.getErrorCode());
        verifyNoInteractions(mongoTemplate);
    }

    @Test
    void managerCannotRemoveOwnerEntry() {
        loginAs(MANAGER);
        when(accessService.require(ResourceRef.project(PX), Action.MANAGE_ACCESS)).thenReturn(ctx(AccessRole.MANAGER));

        FileBusinessException e = assertThrows(FileBusinessException.class,
                () -> service.removeCollaboratorFromProject(PX, OWNER));

        assertEquals(ErrorCode.ACTION_NOT_ALLOWED, e.getErrorCode());
        verifyNoInteractions(mongoTemplate);
    }

    // ---------- P6: tao project kem thanh vien dung thang AccessRole ----------

    private static ProjectCreateUpdateDTO createWith(String userId, String role) {
        ProjectCollaboratorDTO c = new ProjectCollaboratorDTO();
        c.setUserId(userId);
        c.setRole(role);
        ProjectCreateUpdateDTO dto = new ProjectCreateUpdateDTO();
        dto.setProjectName("p-new");
        dto.setCollaborators(List.of(c));
        return dto;
    }

    @Test
    void createRejectsRoleOutsideProjectScale() {
        loginAs(OWNER);

        UserBusinessException restricted = assertThrows(UserBusinessException.class,
                () -> service.createNewProject(createWith(MEMBER, "RESTRICTED")));
        UserBusinessException legacy = assertThrows(UserBusinessException.class,
                () -> service.createNewProject(createWith(MEMBER, "PRODUCER")));
        FileBusinessException owner = assertThrows(FileBusinessException.class,
                () -> service.createNewProject(createWith(MEMBER, "OWNER")));

        assertEquals(ErrorCode.BAD_REQUEST, restricted.getErrorCode());
        assertEquals(ErrorCode.BAD_REQUEST, legacy.getErrorCode());
        assertEquals(ErrorCode.ACTION_NOT_ALLOWED, owner.getErrorCode());
        verify(projectRepo, never()).save(any());
    }

    @Test
    void createStoresAccessRoleAndOwnerEntryAsManager() {
        loginAs(OWNER);
        // buildAudit cua lop cha dung field @Autowired rieng
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                org.example.filesharing.services.baseService.BaseAuditService.class, "auditService", auditService,
                AuditService.class);
        when(userRepo.findById(MEMBER)).thenReturn(Optional.of(UserEntity.builder().userId(MEMBER).build()));
        when(projectRepo.save(any(ProjectEntity.class))).thenAnswer(inv -> inv.getArgument(0));

        ProjectEntity saved = service.createNewProject(createWith(MEMBER, "COMMENTER"));

        assertEquals(2, saved.getCollaborators().size());
        assertEquals(OWNER, saved.getCollaborators().get(0).getUserId());
        assertEquals(AccessRole.MANAGER, saved.getCollaborators().get(0).getRole());
        assertEquals(MEMBER, saved.getCollaborators().get(1).getUserId());
        assertEquals(AccessRole.COMMENTER, saved.getCollaborators().get(1).getRole());
        assertEquals(Boolean.TRUE, saved.getSettings().getViewersCanDownload());
        // chi bao thanh vien moi, khong bao owner, dung dung addedAt da luu
        verify(notificationDispatchService).notifyProjectMemberAdded(saved.getProjectId(), MEMBER, OWNER,
                AccessRole.COMMENTER, saved.getCollaborators().get(1).getAddedAt());
        verifyNoMoreInteractions(notificationDispatchService);
    }

    @Test
    void removingOtherNeedsManageAccessAndWritesNothingWhenDenied() {
        loginAs(MEMBER);
        when(accessService.require(ResourceRef.project(PX), Action.MANAGE_ACCESS)).thenThrow(
                new FileBusinessException(ErrorCode.ACTION_NOT_ALLOWED));

        FileBusinessException e = assertThrows(FileBusinessException.class,
                () -> service.removeCollaboratorFromProject(PX, MANAGER));

        assertEquals(ErrorCode.ACTION_NOT_ALLOWED, e.getErrorCode());
        verifyNoInteractions(mongoTemplate);
    }

    @Test
    void nonMemberLeavingIsAccessDenied() {
        loginAs("u4", UserGrantedRole.ROLE_SA);

        FileBusinessException e = assertThrows(FileBusinessException.class, () -> service.leaveProject(PX));

        assertEquals(ErrorCode.ACCESS_DENIED, e.getErrorCode());
        verifyNoInteractions(mongoTemplate);
    }

    @Test
    void memberLeavingTrashedProjectIsNotFoundAndWritesNothing() {
        project.setStatus(ProjectStatus.ARCHIVED);
        loginAs(MEMBER);
        when(accessService.resolve(ResourceRef.project(PX), MEMBER))
                .thenThrow(new FileBusinessException(ErrorCode.PROJECT_NOT_FOUND));

        FileBusinessException e = assertThrows(FileBusinessException.class, () -> service.leaveProject(PX));

        assertEquals(ErrorCode.PROJECT_NOT_FOUND, e.getErrorCode());
        verifyNoInteractions(mongoTemplate);
        verifyNoInteractions(auditLogService);
    }

    @Test
    void statusAndDetailWriteOnlyWhileNotTrashedAndLostRaceIsNotFound() {
        loginAs(MANAGER);
        // buildAudit cua lop cha dung field @Autowired rieng
        org.springframework.test.util.ReflectionTestUtils.setField(service,
                org.example.filesharing.services.baseService.BaseAuditService.class, "auditService", auditService,
                AuditService.class);
        when(accessService.require(any(), any())).thenReturn(ctx(AccessRole.MANAGER));
        matched(0);

        FileBusinessException e = assertThrows(FileBusinessException.class,
                () -> service.updateProjectStatus(PX, ProjectStatus.COMPLETED));
        assertEquals(ErrorCode.PROJECT_NOT_FOUND, e.getErrorCode());
        verifyNoInteractions(auditLogService);

        ProjectCreateUpdateDTO dto = new ProjectCreateUpdateDTO();
        dto.setProjectId(PX);
        dto.setProjectName("ten moi");
        e = assertThrows(FileBusinessException.class, () -> service.updateProjectDetail(dto));
        assertEquals(ErrorCode.PROJECT_NOT_FOUND, e.getErrorCode());

        ArgumentCaptor<Query> q = ArgumentCaptor.forClass(Query.class);
        verify(mongoTemplate, times(2)).updateFirst(q.capture(), any(UpdateDefinition.class), eq(ProjectEntity.class));
        for (Query sent : q.getAllValues()) {
            Document where = sent.getQueryObject();
            assertEquals(new Document("$ne", ProjectStatus.ARCHIVED), where.get("status"), where.toString());
            assertEquals(true, where.get("isActive"), where.toString());
        }
    }
}
