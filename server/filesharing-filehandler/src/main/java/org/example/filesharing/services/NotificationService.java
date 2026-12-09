package org.example.filesharing.services;

import com.file.service.filesharing.core.entity.PageRequestDto;
import com.file.service.filesharing.core.entity.PageResult;
import org.example.filesharing.entities.dtos.notification.MyNotificationFilterDTO;
import org.example.filesharing.entities.dtos.notification.NotificationResponseDTO;

/** Thong bao cua chinh nguoi dung dang dang nhap; tao thong bao chi qua NotificationDispatchService. */
public interface NotificationService {

    PageResult<NotificationResponseDTO> getMyPage(PageRequestDto<MyNotificationFilterDTO> dto);

    long countMyUnread();

    NotificationResponseDTO getMine(String notificationId);

    void markRead(String notificationId);

    long markAllRead();
}
