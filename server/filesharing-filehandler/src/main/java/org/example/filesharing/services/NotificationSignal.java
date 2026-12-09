package org.example.filesharing.services;

import com.file.service.filesharing.core.enums.NotificationType;

/**
 * Bao cho client cua nguoi dung biet co thay doi thong bao (chuong cua), khong mang noi dung.
 * Hien thuc hien tai goi thang SseService (1 instance); len nhieu instance chi thay hien thuc nay.
 */
public interface NotificationSignal {

    /** co thong bao moi da luu */
    void publish(String userId, String notificationId, NotificationType type);

    /** trang thai doc thay doi (read/read-all): client dong bo lai so dem */
    void sync(String userId);
}
