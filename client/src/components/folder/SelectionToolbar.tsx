import { CloseOutlined, CopyOutlined, FolderOpenOutlined } from '@ant-design/icons';
import { Button } from 'antd';
import i18n from '../../i18n';

interface SelectionToolbarProps {
    count: number;
    canMove: boolean;
    canCopy: boolean;
    onMove: () => void;
    onCopy: () => void;
    onClear: () => void;
}

const SelectionToolbar = ({ count, canMove, canCopy, onMove, onCopy, onClear }: SelectionToolbarProps) => (
    // noi o day man hinh: chen vao luong se day the xuong giua hai cu click cua double-click
    <div className="fixed bottom-6 left-1/2 z-30 flex min-w-[28rem] -translate-x-1/2 items-center gap-3 rounded-xl border border-primary/30 bg-card px-4 py-2 shadow-lg">
        <Button type="text" icon={<CloseOutlined />} aria-label={i18n.t('layout:transfer.clear')} onClick={onClear} />
        <span className="flex-1 text-sm font-semibold text-foreground">
            {i18n.t('layout:transfer.selected', { count })}
        </span>
        <Button icon={<FolderOpenOutlined />} disabled={!canMove} onClick={onMove}>
            {i18n.t('layout:transfer.moveTo')}
        </Button>
        <Button icon={<CopyOutlined />} disabled={!canCopy} onClick={onCopy}>
            {i18n.t('layout:transfer.copyTo')}
        </Button>
    </div>
);

export default SelectionToolbar;
