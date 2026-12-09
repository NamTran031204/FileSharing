package org.example.filesharing.jobs.scheduled;

import com.file.service.filesharing.core.entity.models.NotificationEntity;
import com.file.service.filesharing.core.entity.models.ProjectEntity;
import com.file.service.filesharing.core.entity.models.project.ProjectCollaborator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.example.filesharing.services.NotificationDispatchService;
import org.example.filesharing.services.impl.NotificationDispatchServiceImpl;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

/**
 * Phat bu thong bao "duoc them vao du an" bi mat (luu loi het retry, tien trinh chet truoc khi luu).
 * Quet thanh vien them trong 1 gio gan day; thieu thong bao theo _id xac dinh thi phat lai (idempotent nho _id).
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class NotificationReconcileJob {

    private static final Duration WINDOW = Duration.ofHours(1);

    private final MongoTemplate mongoTemplate;
    private final NotificationDispatchService notificationDispatchService;

    @Scheduled(fixedDelay = 300_000L, initialDelay = 60_000L)
    public void reconcileProjectMemberAdded() {
        try {
            Instant since = Instant.now().minus(WINDOW);
            Query query = Query.query(Criteria.where("collaborators.addedAt").gte(since));
            query.fields().include("collaborators");
            List<ProjectEntity> projects = mongoTemplate.find(query, ProjectEntity.class);
            int repaired = 0;
            for (ProjectEntity project : projects) {
                if (project.getCollaborators() == null) continue;
                for (ProjectCollaborator c : project.getCollaborators()) {
                    if (needsNotification(project.getProjectId(), c, since)) {
                        notificationDispatchService.notifyProjectMemberAdded(project.getProjectId(), c.getUserId(),
                                c.getAddedBy(), c.getRole(), c.getAddedAt());
                        repaired++;
                    }
                }
            }
            if (repaired > 0) {
                log.info("notification reconcile re-dispatched {} project member notification(s)", repaired);
            }
        } catch (RuntimeException e) {
            log.warn("notification reconcile failed errorType={}", e.getClass().getSimpleName());
        }
    }

    private boolean needsNotification(String projectId, ProjectCollaborator c, Instant since) {
        if (c.getUserId() == null || c.getAddedAt() == null || c.getAddedBy() == null || c.getRole() == null) return false;
        if (c.getAddedAt().isBefore(since) || c.getUserId().equals(c.getAddedBy())) return false;
        String id = NotificationDispatchServiceImpl.projectMemberNotificationId(projectId, c.getUserId(), c.getAddedAt());
        return !mongoTemplate.exists(Query.query(Criteria.where("_id").is(id)), NotificationEntity.class);
    }
}
