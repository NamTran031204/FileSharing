import {authFetch} from '../api/baseApi.ts';

export type NotificationStreamStatus = 'idle' | 'connecting' | 'connected' | 'retrying' | 'polling' | 'stopped';

export interface NotificationSignalEvent {
    notificationId: string;
    type: string;
}

export interface NotificationStreamHandlers {
    /** vua ket noi (hoac noi lai): dong bo lai so dem, khong hien popup */
    onReady: () => void;
    /** co thong bao moi da luu */
    onNotification: (event: NotificationSignalEvent) => void;
    /** trang thai doc thay doi o tab/thiet bi khac */
    onSync: () => void;
    /** SSE khong dung duoc: hoi dinh ky so dem */
    onPoll: () => void;
    onStatus?: (status: NotificationStreamStatus) => void;
}

const STREAM_PATH = '/notification/stream';
const MIN_BACKOFF_MS = 1_000;
const MAX_BACKOFF_MS = 30_000;
// server ping 25s; 60s khong nhan byte nao coi nhu ket noi chet (proxy cat ngam, may ngu)
const WATCHDOG_MS = 60_000;
const POLL_MS = 60_000;
// that bai lien tiep tu lan nay thi vua thu lai SSE vua hoi dinh ky
const FAILS_BEFORE_POLL = 3;

interface ParsedEvent {
    event: string;
    data: string;
}

/** Tach event SSE tu cac dong; dong bat dau bang ':' la comment (ping). */
export function parseSseLines(lines: string[], pending: { event: string; data: string[] }): ParsedEvent[] {
    const out: ParsedEvent[] = [];
    for (const raw of lines) {
        const line = raw.endsWith('\r') ? raw.slice(0, -1) : raw;
        if (line === '') {
            if (pending.data.length > 0 || pending.event !== 'message') {
                out.push({event: pending.event, data: pending.data.join('\n')});
            }
            pending.event = 'message';
            pending.data = [];
            continue;
        }
        if (line.startsWith(':')) continue;
        const idx = line.indexOf(':');
        const field = idx === -1 ? line : line.slice(0, idx);
        let value = idx === -1 ? '' : line.slice(idx + 1);
        if (value.startsWith(' ')) value = value.slice(1);
        if (field === 'event') pending.event = value;
        else if (field === 'data') pending.data.push(value);
    }
    return out;
}

/**
 * Ket noi SSE thong bao cua nguoi dung: tu noi lai (backoff co jitter 1s -> 30s), watchdog 60s,
 * 401 sau khi da thu refresh thi dung han, bi thay ket noi (replaced) thi chuyen sang hoi dinh ky.
 * SSE chi la chuong cua: mat tin khong sao vi so dem luon lay lai qua API.
 */
export class NotificationStream {
    private handlers: NotificationStreamHandlers | null = null;
    private abort: AbortController | null = null;
    private retryTimer: ReturnType<typeof setTimeout> | null = null;
    private watchdogTimer: ReturnType<typeof setTimeout> | null = null;
    private pollTimer: ReturnType<typeof setInterval> | null = null;
    private failures = 0;
    private stopped = true;
    private replaced = false;
    // moi lan start/stop tang the he: vong connect/read cu (abort cham) khong duoc noi lai hay dong timer cua vong moi
    private generation = 0;

    private readonly onOnline = () => {
        // co mang lai: noi ngay, khong doi het backoff
        if (!this.stopped && !this.replaced && this.retryTimer) {
            clearTimeout(this.retryTimer);
            this.retryTimer = null;
            void this.connect();
        }
    };

    start(handlers: NotificationStreamHandlers): void {
        if (!this.stopped) return;
        this.handlers = handlers;
        this.generation += 1;
        this.stopped = false;
        this.replaced = false;
        this.failures = 0;
        window.addEventListener('online', this.onOnline);
        void this.connect();
    }

    stop(): void {
        this.generation += 1;
        this.stopped = true;
        window.removeEventListener('online', this.onOnline);
        this.abort?.abort();
        this.abort = null;
        this.clearTimer('retry');
        this.clearTimer('watchdog');
        this.stopPolling();
        this.setStatus('stopped');
        this.handlers = null;
    }

    private live(gen: number): boolean {
        return gen === this.generation && !this.stopped && !this.replaced;
    }

    private async connect(): Promise<void> {
        const gen = this.generation;
        if (!this.live(gen)) return;
        const controller = new AbortController();
        this.abort = controller;
        this.setStatus(this.failures > 0 ? 'retrying' : 'connecting');

        // watchdog ca o pha ket noi: proxy giu request khong tra header cung bi huy va noi lai
        this.armWatchdog(controller);
        let response: Response;
        try {
            response = await authFetch(STREAM_PATH, {
                signal: controller.signal,
                headers: {Accept: 'text/event-stream'},
            }, {silent: true});
        } catch {
            // abort do stop()/replaced/the he moi thi dung; abort do watchdog hoac loi mang thi noi lai
            if (!this.live(gen)) return;
            this.clearTimer('watchdog');
            this.scheduleRetry();
            return;
        }
        if (!this.live(gen)) return;
        if (controller.signal.aborted) {
            this.clearTimer('watchdog');
            this.scheduleRetry();
            return;
        }

        if (response.status === 401) {
            // authFetch da thu refresh mot lan: het phien that, khong noi lai (tranh vong lap)
            this.stop();
            return;
        }
        if (!response.ok || !response.body) {
            this.clearTimer('watchdog');
            this.scheduleRetry();
            return;
        }

        this.failures = 0;
        this.stopPolling();
        this.setStatus('connected');
        await this.read(response.body, controller, gen);
    }

    private async read(body: ReadableStream<Uint8Array>, controller: AbortController, gen: number): Promise<void> {
        const reader = body.getReader();
        const decoder = new TextDecoder();
        const pending = {event: 'message', data: [] as string[]};
        let buffer = '';
        this.armWatchdog(controller);
        try {
            for (;;) {
                const {done, value} = await reader.read();
                if (done || controller.signal.aborted) break;
                this.armWatchdog(controller);
                buffer += decoder.decode(value, {stream: true});
                const lines = buffer.split('\n');
                buffer = lines.pop() ?? '';
                for (const event of parseSseLines(lines, pending)) {
                    if (!this.live(gen)) return;
                    this.dispatch(event);
                }
            }
        } catch {
            // mang rot hoac bi abort boi watchdog: xu ly ben duoi
        }
        if (!this.live(gen)) return;
        this.clearTimer('watchdog');
        this.scheduleRetry();
    }

    private dispatch(event: ParsedEvent): void {
        const h = this.handlers;
        if (!h) return;
        switch (event.event) {
            case 'ready':
                h.onReady();
                break;
            case 'sync':
                h.onSync();
                break;
            case 'notification':
                try {
                    const payload = JSON.parse(event.data) as NotificationSignalEvent;
                    if (payload?.notificationId) h.onNotification(payload);
                } catch {
                    // tin hong: van dong bo so dem
                    h.onSync();
                }
                break;
            case 'replaced':
                // tab khac lay cho: khong noi lai SSE trong phien nay, chi hoi dinh ky
                this.replaced = true;
                this.abort?.abort();
                this.startPolling();
                break;
        }
    }

    private scheduleRetry(): void {
        if (this.stopped || this.replaced) return;
        this.failures += 1;
        if (this.failures >= FAILS_BEFORE_POLL) this.startPolling();
        const base = Math.min(MAX_BACKOFF_MS, MIN_BACKOFF_MS * 2 ** (this.failures - 1));
        // jitter: tranh moi tab/moi nguoi dung noi lai cung luc (vi du cung het han 30 phut)
        const delay = Math.round(base / 2 + Math.random() * (base / 2));
        this.setStatus(this.pollTimer ? 'polling' : 'retrying');
        this.clearTimer('retry');
        this.retryTimer = setTimeout(() => {
            this.retryTimer = null;
            void this.connect();
        }, delay);
    }

    private armWatchdog(controller: AbortController): void {
        this.clearTimer('watchdog');
        this.watchdogTimer = setTimeout(() => controller.abort(), WATCHDOG_MS);
    }

    private startPolling(): void {
        if (this.pollTimer || this.stopped) return;
        this.setStatus('polling');
        this.pollTimer = setInterval(() => {
            // tab an thi khong hoi; khi hien lai store tu dong bo
            if (document.visibilityState === 'visible') this.handlers?.onPoll();
        }, POLL_MS);
    }

    private stopPolling(): void {
        if (this.pollTimer) {
            clearInterval(this.pollTimer);
            this.pollTimer = null;
        }
    }

    private clearTimer(kind: 'retry' | 'watchdog'): void {
        const timer = kind === 'retry' ? this.retryTimer : this.watchdogTimer;
        if (timer) clearTimeout(timer);
        if (kind === 'retry') this.retryTimer = null;
        else this.watchdogTimer = null;
    }

    private setStatus(status: NotificationStreamStatus): void {
        this.handlers?.onStatus?.(status);
    }
}
