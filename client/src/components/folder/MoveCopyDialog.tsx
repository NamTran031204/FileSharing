import { Modal, Tree, type TreeDataNode } from 'antd';
import { FolderFilled } from '@ant-design/icons';
import { useState } from 'react';
import type { FolderTreeItemDTO } from '../../api/api/index.defs';
import type { TransferItem, TransferMode } from '../../api/itemTransferApi';
import i18n from '../../i18n';

interface MoveCopyDialogProps {
    mode: TransferMode;
    items: TransferItem[];
    treeItems: FolderTreeItemDTO[];
    projectName: string;
    /** vi tri hien tai, null = goc project */
    sourceFolderId: string | null;
    onCancel: () => void;
    onConfirm: (targetFolderId: string | null) => void;
}

const ROOT = 'root';

const MoveCopyDialog = ({ mode, items, treeItems, projectName, sourceFolderId, onCancel, onConfirm }: MoveCopyDialogProps) => {
    const [target, setTarget] = useState<string | null>(null);
    const moving = new Set(items.filter((i) => i.type === 'FOLDER').map((i) => i.id));
    const current = sourceFolderId ?? ROOT;

    // khong cho chon chinh folder dang chuyen, con chau cua no, va vi tri hien tai khi di chuyen
    const blocked = (id: string, ancestors: string[] = []) =>
        moving.has(id) || ancestors.some((a) => moving.has(a)) || (mode === 'move' && id === current);

    const nodes = new Map<string, TreeDataNode>(
        treeItems.map((item) => [item.folderId!, {
            key: item.folderId!,
            title: item.folderName ?? '—',
            icon: <FolderFilled className="text-primary" />,
            disabled: blocked(item.folderId!, item.ancestorIds),
            children: [],
        }]),
    );
    const roots: TreeDataNode[] = [];
    treeItems.forEach((item) => {
        const parent = item.parentFolderId ? nodes.get(item.parentFolderId) : undefined;
        (parent ? parent.children! : roots).push(nodes.get(item.folderId!)!);
    });

    return (
        <Modal
            open
            centered
            title={i18n.t(mode === 'move' ? 'layout:transfer.moveTitle' : 'layout:transfer.copyTitle', { count: items.length })}
            okText={i18n.t(mode === 'move' ? 'layout:transfer.moveHere' : 'layout:transfer.copyHere')}
            okButtonProps={{ disabled: target === null }}
            onOk={() => onConfirm(target === ROOT ? null : target)}
            onCancel={onCancel}
        >
            <div className="max-h-[50vh] overflow-auto">
                <Tree
                    showIcon
                    blockNode
                    defaultExpandAll
                    selectedKeys={target ? [target] : []}
                    onSelect={(keys) => setTarget((keys[0] as string | undefined) ?? null)}
                    treeData={[{
                        key: ROOT,
                        title: projectName,
                        icon: <FolderFilled className="text-primary" />,
                        disabled: mode === 'move' && current === ROOT,
                        children: roots,
                    }]}
                />
            </div>
        </Modal>
    );
};

export default MoveCopyDialog;
