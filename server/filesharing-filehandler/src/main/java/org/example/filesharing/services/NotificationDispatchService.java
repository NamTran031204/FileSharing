package org.example.filesharing.services;

import com.file.service.filesharing.core.entity.models.NotificationEntity;
import com.file.service.filesharing.core.enums.access.AccessRole;

import java.time.Instant;

/**
 * Cong phat thong bao duy nhat: luu (chong trung theo _id) -> ghi lich su IN_APP -> bao qua NotificationSignal.
 * Khong bao gio nem loi ra nguoi goi: nghiep vu goc khong duoc hong vi thong bao.
 */
public interface NotificationDispatchService {

    /** entity da du truong, notificationId la khoa su kien xac dinh */
    void dispatch(NotificationEntity entity);

    /** addedAt phai la dung gia tri da ghi vao collaborators.addedAt */
    void notifyProjectMemberAdded(String projectId, String targetUserId, String actorUserId, AccessRole role, Instant addedAt);
}
