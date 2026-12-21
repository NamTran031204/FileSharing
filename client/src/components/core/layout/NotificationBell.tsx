import {BellOutlined} from '@ant-design/icons';
import {Badge, Button, Empty, notification, Popover, Spin} from 'antd';
import {reaction} from 'mobx';
import {observer} from 'mobx-react-lite';
import {useEffect} from 'react';
import {useTranslation} from 'react-i18next';
import {useNavigate} from 'react-router-dom';
import type {NotificationItem} from '../../../api/notificationApi.ts';
import {useStore} from '../../../store';

// toi da 3 popup cung luc, cai moi day cai cu nhat; theme lay tu ConfigProvider.config o Root.tsx
notification.config({maxCount: 3, placement: 'topRight', duration: 6});

function relativeTime(iso: string | null, lang: string): string {
    if (!iso) return '';
    const diffSec = Math.round((new Date(iso).getTime() - Date.now()) / 1000);
    const rtf = new Intl.RelativeTimeFormat(lang, {numeric: 'auto'});
    const abs = Math.abs(diffSec);
    if (abs < 60) return rtf.format(diffSec, 'second');
    if (abs < 3600) return rtf.format(Math.round(diffSec / 60), 'minute');
    if (abs < 86400) return rtf.format(Math.round(diffSec / 3600), 'hour');
    return rtf.format(Math.round(diffSec / 86400), 'day');
}

const NotificationBell = observer(() => {
    const {notificationStore: store} = useStore();
    const {t, i18n} = useTranslation('layout');
    const navigate = useNavigate();

    const open = (item: NotificationItem) => {
        void store.markRead(item.notificationId);
        store.setPanelOpen(false);
        if (item.link) navigate(item.link);
    };

    // stream song cung header: roi trang/dang xuat thi dong ket noi
    useEffect(() => {
        store.start();
        return () => store.stop();
    }, [store]);

    // thong bao moi qua SSE -> popup goc tren phai
    useEffect(() => reaction(
        () => store.incoming.length,
        (len) => {
            if (len === 0) return;
            for (const item of store.consumeIncoming()) {
                notification.open({
                    key: item.notificationId,
                    message: item.title,
                    description: item.message,
                    icon: <BellOutlined className="text-primary"/>,
                    className: 'cursor-pointer',
                    onClick: () => {
                        notification.destroy(item.notificationId);
                        void store.markRead(item.notificationId);
                        if (item.link) navigate(item.link);
                    },
                });
            }
        },
    ), [store, navigate]);

    const panel = (
        <div className="w-[360px] max-w-[90vw]">
            <div className="flex items-center justify-between px-3 py-2 border-b border-primary/10">
                <span className="font-semibold text-primary-dark">{t('notification.title')}</span>
                <Button type="link" size="small" disabled={store.unreadCount === 0}
                        onClick={() => void store.markAllRead()}>
                    {t('notification.markAllRead')}
                </Button>
            </div>
            <div className="max-h-[420px] overflow-y-auto">
                {store.error && store.items.length === 0 ? (
                    <div className="flex flex-col items-center gap-2 py-6 text-primary-dark/70">
                        <span>{t('notification.loadError')}</span>
                        <Button size="small" onClick={() => void store.loadFirstPage()}>{t('notification.retry')}</Button>
                    </div>
                ) : store.items.length === 0 ? (
                    store.loading
                        ? <div className="flex justify-center py-6"><Spin/></div>
                        : <Empty className="py-4" image={Empty.PRESENTED_IMAGE_SIMPLE} description={t('notification.empty')}/>
                ) : (
                    <ul>
                        {store.items.map(item => (
                            <li key={item.notificationId}>
                                <button
                                    type="button"
                                    onClick={() => open(item)}
                                    data-unread={!item.isRead}
                                    className={`w-full text-left flex gap-2 px-3 py-2 border-b border-primary/5 transition-colors hover:bg-primary/15 ${item.isRead ? '' : 'bg-primary/10'}`}
                                >
                                    <span aria-hidden className={`mt-1.5 h-2 w-2 shrink-0 rounded-full ${item.isRead ? 'bg-transparent' : 'bg-primary'}`}/>
                                    {!item.isRead && <span className="sr-only">{t('notification.unread')}</span>}
                                    <span className="min-w-0 flex-1">
                                        <span className={`block truncate text-primary-dark ${item.isRead ? '' : 'font-semibold'}`}>{item.title}</span>
                                        <span className="block text-sm text-primary-dark/70 line-clamp-2">{item.message}</span>
                                        <span className="block text-xs text-primary-dark/50">{relativeTime(item.createdAt, i18n.language)}</span>
                                    </span>
                                </button>
                            </li>
                        ))}
                    </ul>
                )}
                {store.hasMore && store.items.length > 0 && (
                    <div className="flex justify-center py-2">
                        <Button type="link" size="small" loading={store.loading} onClick={() => void store.loadMore()}>
                            {t('notification.loadMore')}
                        </Button>
                    </div>
                )}
            </div>
        </div>
    );

    return (
        <Popover
            content={panel}
            trigger="click"
            placement="bottomRight"
            arrow={false}
            open={store.panelOpen}
            onOpenChange={(v) => store.setPanelOpen(v)}
            styles={{container: {padding: 0}}}
        >
            <button
                type="button"
                aria-label={t('notification.bellLabel', {count: store.unreadCount})}
                className="p-2 pointer-coarse:min-h-11 pointer-coarse:min-w-11 pointer-coarse:scale-100 hover:bg-primary/10 rounded-lg transition-all text-primary active:opacity-80 scale-95"
            >
                <Badge count={store.unreadCount} overflowCount={99} size="small">
                    <BellOutlined className="text-lg text-primary"/>
                </Badge>
            </button>
        </Popover>
    );
});

export default NotificationBell;
