import baseApi, {type PageRequest, type PageResult} from './baseApi.ts';

export interface NotificationItem {
    notificationId: string;
    type: string;
    title: string;
    message: string;
    link: string | null;
    isRead: boolean;
    readAt: string | null;
    createdAt: string;
    actorName: string | null;
}

export interface MyNotificationFilter {
    isRead?: boolean | null;
}

// thong bao cua chinh nguoi dung dang dang nhap (userId lay tu phien o server)
const notificationApi = {
    getMyPage: (req: PageRequest<MyNotificationFilter>, signal?: AbortSignal) =>
        baseApi.post<PageResult<NotificationItem>>('/notification/get-my-paged', req, signal),

    getUnreadCount: (signal?: AbortSignal) =>
        baseApi.get<number>('/notification/unread-count', signal),

    getMine: (notificationId: string) =>
        baseApi.get<NotificationItem>(`/notification/mine/${encodeURIComponent(notificationId)}`),

    markRead: (notificationId: string) =>
        baseApi.post<boolean>(`/notification/${encodeURIComponent(notificationId)}/read`, {}),

    markAllRead: () =>
        baseApi.post<number>('/notification/read-all', {}),
};

export default notificationApi;
