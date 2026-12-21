import { CloseOutlined, CopyOutlined, DeleteOutlined, DownloadOutlined, FolderOpenOutlined } from '@ant-design/icons';
import { Button } from 'antd';
import i18n from '../../i18n';
import { useLayoutMode } from '../../utils/responsive.util';

interface SelectionToolbarProps {
    count: number;
    canMove: boolean;
    canCopy: boolean;
    canDownload: boolean;
    canTrash: boolean;
    onMove: () => void;
    onCopy: () => void;
    onDownload: () => void;
    onTrash: () => void;
    onClear: () => void;
}

const SelectionToolbar = ({ count, canMove, canCopy, canDownload, canTrash, onMove, onCopy, onDownload, onTrash, onClear }: SelectionToolbarProps) => {
    const isPhone = useLayoutMode() === 'phone';
    const actions = [
        { key: 'download', label: i18n.t('layout:transfer.download'), icon: <DownloadOutlined />, enabled: canDownload, run: onDownload },
        { key: 'moveTo', label: i18n.t('layout:transfer.moveTo'), icon: <FolderOpenOutlined />, enabled: canMove, run: onMove },
        { key: 'copyTo', label: i18n.t('layout:transfer.copyTo'), icon: <CopyOutlined />, enabled: canCopy, run: onCopy },
        { key: 'trash', label: i18n.t('layout:transfer.trash'), icon: <DeleteOutlined />, enabled: canTrash, run: onTrash, danger: true },
    ];
    const clear = <Button type="text" icon={<CloseOutlined />} aria-label={i18n.t('layout:transfer.clear')} onClick={onClear} />;
    const title = <span className="flex-1 whitespace-nowrap text-sm font-semibold text-foreground">{i18n.t('layout:transfer.selected', { count })}</span>;

    if (isPhone) {
        // thanh day che bottom nav trong luc dang chon
        return (
            <div data-selection-bar className="fixed inset-x-0 bottom-0 z-50 border-t border-primary/30 bg-card pb-[env(safe-area-inset-bottom)] shadow-lg">
                <div className="flex items-center gap-2 px-2">{clear}{title}</div>
                <div className="grid grid-cols-4">
                    {actions.map((a) => (
                        <button key={a.key} type="button" disabled={!a.enabled} onClick={a.run}
                            className={`flex min-h-14 flex-col items-center justify-center gap-1 text-[11px] font-semibold disabled:opacity-40 ${a.danger ? 'text-destructive' : 'text-foreground'}`}>
                            <span className="text-xl leading-none">{a.icon}</span>
                            <span className="max-w-full truncate px-1">{a.label}</span>
                        </button>
                    ))}
                </div>
            </div>
        );
    }

    // noi o day man hinh: chen vao luong se day the xuong giua hai cu click cua double-click
    return (
        <div data-selection-bar className="fixed bottom-6 left-1/2 z-30 flex max-w-[calc(100vw-2rem)] -translate-x-1/2 items-center gap-2 rounded-xl border border-primary/30 bg-card px-4 py-2 shadow-lg">
            {clear}
            {title}
            {actions.map((a) => (
                <Button key={a.key} icon={a.icon} danger={a.danger} disabled={!a.enabled} onClick={a.run}>
                    {a.label}
                </Button>
            ))}
        </div>
    );
};

export default SelectionToolbar;
