import { FileOutlined, FolderOutlined, LockOutlined } from '@ant-design/icons';
import { Modal, Tooltip, Tree } from 'antd';
import type { DataNode } from 'antd/es/tree';
import { useMemo } from 'react';
import type { FolderDownloadCheckDTO } from '../../api/api/index.defs';
import i18n from '../../i18n';
import { buildDownloadTree, formatBytes, type DownloadTreeNode } from '../../service/folderDownloadTree.util';

interface FolderDownloadPreviewModalProps {
    open: boolean;
    info: FolderDownloadCheckDTO | null;
    onOk: () => void;
    onCancel: () => void;
    afterClose?: () => void;
}

const toDataNode = (n: DownloadTreeNode): DataNode & { raw: DownloadTreeNode } => ({
    key: n.key,
    title: n.name,
    isLeaf: !n.isDirectory || n.locked,
    // folder khoa khong chon duoc, khong mo rong duoc
    disabled: n.locked,
    selectable: false,
    children: n.children?.map(toDataNode),
    raw: n,
});

// hop xem truoc cay file/folder se nam trong zip; folder khoa hien do nhat, khong bam duoc
const FolderDownloadPreviewModal = ({ open, info, onOk, onCancel, afterClose }: FolderDownloadPreviewModalProps) => {
    const treeData = useMemo(() => buildDownloadTree(info?.entries).map(toDataNode), [info]);
    const skipped = info?.skippedCount ?? 0;

    return (
        <Modal
            open={open}
            title={i18n.t('layout:folderAssetPage.downloadPreviewTitle', { name: info?.rootName })}
            okText={i18n.t('layout:folderAssetPage.downloadOk')}
            onOk={onOk}
            onCancel={onCancel}
            afterClose={afterClose}
            width={640}
            destroyOnHidden
        >
            <div className="mb-2 text-muted-foreground">
                {i18n.t('layout:folderAssetPage.downloadSummary', {
                    count: info?.fileCount ?? 0,
                    size: formatBytes(Number(info?.totalBytes ?? 0)),
                })}
            </div>
            {skipped > 0 && (
                <div className="mb-2 text-muted-foreground">
                    {i18n.t('layout:folderAssetPage.downloadSkipped', { count: skipped })}
                </div>
            )}
            <Tree
                treeData={treeData}
                height={360}
                blockNode
                selectable={false}
                defaultExpandedKeys={treeData.map((n) => n.key)}
                titleRender={(node) => {
                    const n = (node as unknown as { raw: DownloadTreeNode }).raw;
                    if (n.locked) {
                        return (
                            <Tooltip title={i18n.t('layout:folderAssetPage.downloadLockedTooltip')}>
                                <span className="inline-flex cursor-not-allowed items-center gap-1 rounded bg-destructive/10 px-1 text-destructive">
                                    <LockOutlined />
                                    {n.name}
                                </span>
                            </Tooltip>
                        );
                    }
                    return (
                        <span className="inline-flex w-full items-center justify-between gap-3">
                            <span className="inline-flex items-center gap-1">
                                {n.isDirectory ? <FolderOutlined /> : <FileOutlined />}
                                {n.name}
                            </span>
                            {!n.isDirectory && <span className="text-muted-foreground">{formatBytes(n.size)}</span>}
                        </span>
                    );
                }}
            />
        </Modal>
    );
};

export default FolderDownloadPreviewModal;
