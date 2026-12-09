package org.example.filesharing.entities.dtos.notification;

import lombok.Data;

/** Bo loc danh sach thong bao cua chinh nguoi dung; nguoi dung lay tu JWT, khong nhan userId. */
@Data
public class MyNotificationFilterDTO {
    private Boolean isRead;
}
