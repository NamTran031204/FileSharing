package org.example.filesharing.controllers;

import com.file.service.filesharing.core.entity.CommonResponse;
import com.file.service.filesharing.core.entity.PageRequestDto;
import com.file.service.filesharing.core.entity.PageResult;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.example.filesharing.entities.dtos.notification.MyNotificationFilterDTO;
import org.example.filesharing.entities.dtos.notification.NotificationResponseDTO;
import org.example.filesharing.services.AuditService;
import org.example.filesharing.services.NotificationService;
import org.example.filesharing.services.SseService;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/** Thong bao cua chinh nguoi dung dang dang nhap; khong co endpoint nao nhan userId tu client. */
@RequiredArgsConstructor
@RequestMapping("api/notification")
@RestController
public class NotificationController {

    private final NotificationService notificationService;
    private final SseService sseService;
    private final AuditService auditService;

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(HttpServletResponse response) {
        // chong proxy (nginx) gom du lieu lam event den tre
        response.setHeader("Cache-Control", "no-cache");
        response.setHeader("X-Accel-Buffering", "no");
        return sseService.subscribeUser(auditService.getCurrentUserId());
    }

    @PostMapping("/get-my-paged")
    public CommonResponse<PageResult<NotificationResponseDTO>> getMyPaged(
            @RequestBody PageRequestDto<MyNotificationFilterDTO> dto) {
        return CommonResponse.success(notificationService.getMyPage(dto));
    }

    @GetMapping("/unread-count")
    public CommonResponse<Long> unreadCount() {
        return CommonResponse.success(notificationService.countMyUnread());
    }

    @GetMapping("/mine/{notificationId}")
    public CommonResponse<NotificationResponseDTO> getMine(@PathVariable("notificationId") String notificationId) {
        return CommonResponse.success(notificationService.getMine(notificationId));
    }

    @PostMapping("/{notificationId}/read")
    public CommonResponse<Boolean> markRead(@PathVariable("notificationId") String notificationId) {
        notificationService.markRead(notificationId);
        return CommonResponse.success(true);
    }

    @PostMapping("/read-all")
    public CommonResponse<Long> markAllRead() {
        return CommonResponse.success(notificationService.markAllRead());
    }
}
