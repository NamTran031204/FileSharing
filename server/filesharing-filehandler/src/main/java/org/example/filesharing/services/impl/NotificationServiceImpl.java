package org.example.filesharing.services.impl;

import com.file.service.filesharing.core.entity.PageRequestDto;
import com.file.service.filesharing.core.entity.PageResult;
import com.file.service.filesharing.core.entity.models.NotificationEntity;
import com.file.service.filesharing.core.exceptions.ErrorCode;
import com.file.service.filesharing.core.exceptions.specException.FileBusinessException;
import com.file.service.filesharing.core.exceptions.specException.UserBusinessException;
import com.mongodb.client.result.UpdateResult;
import lombok.RequiredArgsConstructor;
import org.example.filesharing.entities.dtos.notification.MyNotificationFilterDTO;
import org.example.filesharing.entities.dtos.notification.NotificationResponseDTO;
import org.example.filesharing.services.AuditService;
import org.example.filesharing.services.NotificationService;
import org.example.filesharing.services.NotificationSignal;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

/**
 * Thong bao cua chinh nguoi dung: moi truy van gan userId lay tu JWT.
 * Dem chua doc va danh sach dung chung visibleCriteria de so chuong khong lech danh sach.
 */
@Service
@RequiredArgsConstructor
public class NotificationServiceImpl implements NotificationService {

    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 50;

    private final MongoTemplate mongoTemplate;
    private final AuditService auditService;
    private final NotificationSignal notificationSignal;

    @Override
    public PageResult<NotificationResponseDTO> getMyPage(PageRequestDto<MyNotificationFilterDTO> dto) {
        PageRequestDto<MyNotificationFilterDTO> request = dto != null ? dto : new PageRequestDto<>();
        Sort sort = parseSort(request.getSorting());
        String userId = auditService.getCurrentUserId();

        Criteria criteria = visibleCriteria(userId);
        if (request.getFilter() != null && request.getFilter().getIsRead() != null) {
            criteria.and("isRead").is(request.getFilter().getIsRead());
        }
        Query query = Query.query(criteria);
        long total = mongoTemplate.count(query, NotificationEntity.class);

        int size = request.getMaxResultCount() == null || request.getMaxResultCount() <= 0
                ? DEFAULT_PAGE_SIZE : Math.min(request.getMaxResultCount(), MAX_PAGE_SIZE);
        int skip = request.getSkipCount() == null || request.getSkipCount() < 0 ? 0 : request.getSkipCount();
        query.with(sort).skip(skip).limit(size);

        List<NotificationResponseDTO> data = mongoTemplate.find(query, NotificationEntity.class).stream()
                .map(NotificationServiceImpl::toDto)
                .toList();
        return PageResult.<NotificationResponseDTO>builder().totalCount(total).data(data).build();
    }

    @Override
    public long countMyUnread() {
        Criteria criteria = visibleCriteria(auditService.getCurrentUserId()).and("isRead").is(false);
        return mongoTemplate.count(Query.query(criteria), NotificationEntity.class);
    }

    @Override
    public NotificationResponseDTO getMine(String notificationId) {
        NotificationEntity entity = mongoTemplate.findOne(
                byId(auditService.getCurrentUserId(), requireId(notificationId)), NotificationEntity.class);
        if (entity == null) {
            throw new FileBusinessException(ErrorCode.NOT_FOUND);
        }
        return toDto(entity);
    }

    @Override
    public void markRead(String notificationId) {
        String userId = auditService.getCurrentUserId();
        String id = requireId(notificationId);
        Query unread = Query.query(visibleCriteria(userId).and("_id").is(id).and("isRead").is(false));
        UpdateResult result = mongoTemplate.updateFirst(unread, readUpdate(), NotificationEntity.class);
        if (result.getModifiedCount() > 0) {
            notificationSignal.sync(userId);
            return;
        }
        // da doc thi khong doi gi; khong thuoc nguoi dung hay khong ton tai deu tra NOT_FOUND (khong lo ton tai)
        if (!mongoTemplate.exists(byId(userId, id), NotificationEntity.class)) {
            throw new FileBusinessException(ErrorCode.NOT_FOUND);
        }
    }

    @Override
    public long markAllRead() {
        String userId = auditService.getCurrentUserId();
        Query unread = Query.query(visibleCriteria(userId).and("isRead").is(false));
        long modified = mongoTemplate.updateMulti(unread, readUpdate(), NotificationEntity.class).getModifiedCount();
        if (modified > 0) {
            notificationSignal.sync(userId);
        }
        return modified;
    }

    // dieu kien hien thi dung chung: cua nguoi dung, chua xoa, chua het han (TTL cua Mongo tre ~60s nen loc them)
    private static Criteria visibleCriteria(String userId) {
        return Criteria.where("userId").is(userId)
                .and("isActive").is(true)
                .orOperator(Criteria.where("expiresAt").is(null), Criteria.where("expiresAt").gt(Instant.now()));
    }

    private static Query byId(String userId, String id) {
        return Query.query(visibleCriteria(userId).and("_id").is(id));
    }

    private static Update readUpdate() {
        Instant now = Instant.now();
        return new Update().set("isRead", true).set("readAt", now).set("updatedAt", now);
    }

    private static String requireId(String notificationId) {
        if (notificationId == null || notificationId.isBlank()) {
            throw new UserBusinessException(ErrorCode.BAD_REQUEST, "notificationId is required");
        }
        return notificationId.trim();
    }

    // chi cho sap xep theo createdAt (co index), field tuy y bi tu choi
    private static Sort parseSort(String sorting) {
        if (sorting == null || sorting.isBlank()) {
            return Sort.by(Sort.Direction.DESC, "createdAt");
        }
        String[] parts = sorting.trim().split("\\s+");
        if (parts.length <= 2 && "createdAt".equals(parts[0])) {
            if (parts.length == 1 || "desc".equalsIgnoreCase(parts[1])) return Sort.by(Sort.Direction.DESC, "createdAt");
            if ("asc".equalsIgnoreCase(parts[1])) return Sort.by(Sort.Direction.ASC, "createdAt");
        }
        throw new UserBusinessException(ErrorCode.BAD_REQUEST, "sorting is not supported");
    }

    private static NotificationResponseDTO toDto(NotificationEntity e) {
        return NotificationResponseDTO.builder()
                .notificationId(e.getNotificationId())
                .type(e.getType())
                .title(e.getTitle())
                .message(e.getMessage())
                .link(e.getLink())
                .isRead(Boolean.TRUE.equals(e.getIsRead()))
                .readAt(e.getReadAt())
                .createdAt(e.getCreatedAt())
                .actorName(e.getContext() == null ? null : e.getContext().getActorName())
                .build();
    }
}
