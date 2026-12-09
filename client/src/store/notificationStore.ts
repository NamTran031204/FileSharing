import {action, computed, makeObservable, observable, runInAction} from 'mobx';
import notificationApi, {type NotificationItem} from '../api/notificationApi.ts';
import {NotificationStream, type NotificationStreamStatus} from '../service/notificationStream.ts';

const PAGE_SIZE = 20;
// nhieu tin den sat nhau chi goi API dem mot lan
const COUNT_DEBOUNCE_MS = 300;

/**
 * Chuong thong bao: so chua doc, danh sach, hang doi popup.
 * So dem luon lay tu API (nguon su that); SSE chi bao "co thay doi".
 */
class NotificationStore {
    unreadCount = 0;
    items: NotificationItem[] = [];
    totalCount = 0;
    loading = false;
    error: string | null = null;
    panelOpen = false;
    streamStatus: NotificationStreamStatus = 'idle';
    /** thong bao moi den qua SSE, UI hien popup roi goi consumeIncoming */
    incoming: NotificationItem[] = [];

    private readonly stream = new NotificationStream();
    private running = false;
    private countAbort: AbortController | null = null;
    private countTimer: ReturnType<typeof setTimeout> | null = null;
    private pageSeq = 0;

    private readonly onVisibility = () => {
        if (document.visibilityState === 'visible') this.resync();
    };
    private readonly onUnauthorized = () => this.stop();

    constructor() {
        makeObservable(this, {
            unreadCount: observable,
            items: observable,
            totalCount: observable,
            loading: observable,
            error: observable,
            panelOpen: observable,
            streamStatus: observable,
            incoming: observable,
            hasMore: computed,
            setPanelOpen: action,
            markRead: action,
            markAllRead: action,
            consumeIncoming: action,
        });
    }

    get hasMore(): boolean {
        return this.items.length < this.totalCount;
    }

    start(): void {
        if (this.running) return;
        this.running = true;
        document.addEventListener('visibilitychange', this.onVisibility);
        window.addEventListener('auth:unauthorized', this.onUnauthorized);
        this.stream.start({
            onReady: () => this.resync(),
            onSync: () => this.resync(),
            onPoll: () => this.refreshCount(),
            onNotification: (e) => void this.onIncoming(e.notificationId),
            onStatus: (s) => runInAction(() => { this.streamStatus = s; }),
        });
    }

    stop(): void {
        if (!this.running) return;
        this.running = false;
        document.removeEventListener('visibilitychange', this.onVisibility);
        window.removeEventListener('auth:unauthorized', this.onUnauthorized);
        this.stream.stop();
        this.countAbort?.abort();
        this.countAbort = null;
        if (this.countTimer) clearTimeout(this.countTimer);
        this.countTimer = null;
    }

    /** goi API dem sau 300ms; request dang bay bi huy de ket qua cu khong de len ket qua moi */
    refreshCount(): void {
        if (this.countTimer) clearTimeout(this.countTimer);
        this.countTimer = setTimeout(() => {
            this.countTimer = null;
            void this.fetchCount();
        }, COUNT_DEBOUNCE_MS);
    }

    setPanelOpen(open: boolean): void {
        this.panelOpen = open;
        if (open) void this.loadFirstPage();
    }

    async loadFirstPage(): Promise<void> {
        const seq = ++this.pageSeq;
        runInAction(() => {
            this.loading = true;
            this.error = null;
        });
        try {
            const page = await notificationApi.getMyPage({
                maxResultCount: PAGE_SIZE, skipCount: 0, sorting: 'createdAt desc', filter: {},
            });
            if (seq !== this.pageSeq) return;
            runInAction(() => {
                this.items = page.data;
                this.totalCount = Number(page.totalCount);
            });
        } catch (e) {
            if (seq !== this.pageSeq) return;
            runInAction(() => { this.error = e instanceof Error ? e.message : String(e); });
        } finally {
            if (seq === this.pageSeq) runInAction(() => { this.loading = false; });
        }
    }

    async loadMore(): Promise<void> {
        if (this.loading || !this.hasMore) return;
        const seq = ++this.pageSeq;
        runInAction(() => { this.loading = true; });
        try {
            const page = await notificationApi.getMyPage({
                maxResultCount: PAGE_SIZE, skipCount: this.items.length, sorting: 'createdAt desc', filter: {},
            });
            if (seq !== this.pageSeq) return;
            runInAction(() => {
                const known = new Set(this.items.map(i => i.notificationId));
                this.items = [...this.items, ...page.data.filter(i => !known.has(i.notificationId))];
                this.totalCount = Number(page.totalCount);
            });
        } catch (e) {
            if (seq !== this.pageSeq) return;
            runInAction(() => { this.error = e instanceof Error ? e.message : String(e); });
        } finally {
            if (seq === this.pageSeq) runInAction(() => { this.loading = false; });
        }
    }

    /** cap nhat lac quan roi doi chieu bang API dem */
    async markRead(notificationId: string): Promise<void> {
        const item = this.items.find(i => i.notificationId === notificationId);
        if (item && !item.isRead) {
            item.isRead = true;
            this.unreadCount = Math.max(0, this.unreadCount - 1);
        }
        try {
            await notificationApi.markRead(notificationId);
        } catch {
            if (this.panelOpen) void this.loadFirstPage();
        } finally {
            this.refreshCount();
        }
    }

    async markAllRead(): Promise<void> {
        this.items.forEach(i => { i.isRead = true; });
        this.unreadCount = 0;
        try {
            await notificationApi.markAllRead();
        } catch {
            if (this.panelOpen) void this.loadFirstPage();
        } finally {
            this.refreshCount();
        }
    }

    consumeIncoming(): NotificationItem[] {
        const list = this.incoming;
        this.incoming = [];
        return list;
    }

    // ready/sync/tab hien lai: dong bo so dem va danh sach, khong popup (tranh bom popup khi bu tin)
    private resync(): void {
        this.refreshCount();
        if (this.panelOpen) void this.loadFirstPage();
    }

    private async fetchCount(): Promise<void> {
        this.countAbort?.abort();
        const controller = new AbortController();
        this.countAbort = controller;
        try {
            const count = await notificationApi.getUnreadCount(controller.signal);
            if (controller.signal.aborted) return;
            runInAction(() => { this.unreadCount = Number(count) || 0; });
        } catch {
            // loi thi giu so cu, khong ve 0
        }
    }

    private async onIncoming(notificationId: string): Promise<void> {
        this.refreshCount();
        try {
            const item = await notificationApi.getMine(notificationId);
            runInAction(() => {
                if (this.panelOpen) {
                    // panel dang mo: chen len dau, khong popup trung
                    if (!this.items.some(i => i.notificationId === item.notificationId)) {
                        this.items = [item, ...this.items];
                        this.totalCount += 1;
                    }
                } else {
                    this.incoming = [...this.incoming, item];
                }
            });
        } catch {
            // khong lay duoc noi dung: chi cap nhat so dem, khong popup
        }
    }
}

export default NotificationStore;
