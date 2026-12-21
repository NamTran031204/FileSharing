import { CopyOutlined, FolderOpenOutlined, ScissorOutlined, SnippetsOutlined } from '@ant-design/icons';
import { Dropdown, Modal, type MenuProps } from 'antd';
import { useEffect, useMemo, useState, type MouseEvent as ReactMouseEvent } from 'react';
import { Action, ProcessingStatus, type AssetSummaryDto, type FolderListItemDTO } from '../api/api/index.defs';
import { transferApi, type TransferItem, type TransferMode, type TransferResult } from '../api/itemTransferApi';
import type { CardItemState } from '../components/core/crud/cardItem';
import DropBreadcrumb, { type DropCrumb } from '../components/folder/DropBreadcrumb';
import MoveCopyDialog from '../components/folder/MoveCopyDialog';
import SelectionToolbar from '../components/folder/SelectionToolbar';
import { isCoarsePointer } from '../utils/responsive.util';
import { API_BASE } from '../api/baseApi';
import { AssetControllerService } from '../api/api/AssetControllerService';
import { FolderControllerService } from '../api/api/FolderControllerService';
import i18n from '../i18n';
import { useStore } from '../store';
import { dropTargetProps, endItemDrag, fromKey, itemKey, startItemDrag } from '../utils/itemDnd';
import uiUtils from '../utils/uiUtils';
import { useFileHotkeys } from './useFileHotkeys';
import { useItemSelection } from './useItemSelection';

interface Args {
    projectId: string | undefined;
    projectName: string;
    currentFolderId: string | undefined;
    folders: FolderListItemDTO[];
    assets: AssetSummaryDto[];
    crumbs: DropCrumb[];
    onOpenFolder: (folderId: string | null) => void;
    onOpenAsset: (asset: AssetSummaryDto) => void;
    onChanged: () => void;
}

/**
 * Chon nhieu, di chuyen/sao chep (dialog, menu chuot phai, phim tat, keo tha) cho man project.
 * Goi trong component observer() vi doc clipboardStore va folderStore.
 */
export function useFolderTransfer({
    projectId, projectName, currentFolderId, folders, assets, crumbs, onOpenFolder, onOpenAsset, onChanged,
}: Args) {
    const { folderStore, clipboardStore } = useStore();
    const [dialog, setDialog] = useState<{ mode: TransferMode; items: TransferItem[] } | null>(null);
    const [menu, setMenu] = useState<{ x: number; y: number; keys: string[] } | null>(null);
    const current = currentFolderId ?? null;

    // file dang xu ly khong duoc chon/move/copy; SSE sua truc tiep latestVersion nen tinh lai moi lan render
    const busy = new Set(assets
        .filter((a) => {
            const status = a.latestVersion?.processingStatus;
            return status === ProcessingStatus.PENDING || status === ProcessingStatus.PROCESSING;
        })
        .map((a) => a.asset?.assetId ?? ''));
    const busyIds = [...busy].join();

    const orderedKeys = useMemo(
        () => [
            ...folders.map((f) => itemKey('FOLDER', f.folderId ?? '')),
            ...assets.map((a) => a.asset?.assetId ?? '')
                .filter((id) => !busyIds.split(',').includes(id))
                .map((id) => itemKey('ASSET', id)),
        ],
        [folders, assets, busyIds],
    );
    const selection = useItemSelection(orderedKeys, `${projectId}/${current}`);
    const selectedItems = [...selection.selected].map(fromKey);

    // quyen o vi tri dang mo; folder con chi co the cao hon (ke thua chi cong), server van kiem tung muc
    const canMove = folderStore.can(Action.EDIT);
    const canCopy = folderStore.can(Action.DOWNLOAD);
    const canPaste = folderStore.can(Action.UPLOAD);

    useEffect(() => {
        if (clipboardStore.projectId && clipboardStore.projectId !== projectId) clipboardStore.clear();
    }, [projectId, clipboardStore]);

    const tree = new Map(folderStore.treeItems.map((i) => [i.folderId!, i]));

    // doc clipboard ngay trong luot render cua page (observer): luoi con khong phai observer nen doc o do khong ve lai
    const cutKeys = new Set(clipboardStore.mode === 'cut' && clipboardStore.projectId === projectId
        ? clipboardStore.items.map((i) => itemKey(i.type, i.id))
        : []);

    const nameOf = (item: TransferItem) =>
        item.name ?? (item.type === 'FOLDER'
            ? folders.find((f) => f.folderId === item.id)?.folderName ?? tree.get(item.id)?.folderName
            : assets.find((a) => a.asset?.assetId === item.id)?.asset?.assetName) ?? item.id;

    // quyen ke thua doi theo vi tri: hoi khi nguon, dich hoac folder duoc chuyen co link/grant rieng
    const changesAccess = (items: TransferItem[], targetId: string | null) => {
        const ids = [current, targetId, ...items.filter((i) => i.type === 'FOLDER').map((i) => i.id)];
        return ids
            .flatMap((id) => (id ? [id, ...(tree.get(id)?.ancestorIds ?? [])] : []))
            .some((id) => tree.get(id)?.hasLink || tree.get(id)?.hasDirectGrants);
    };

    const report = (mode: TransferMode, items: TransferItem[], results: TransferResult[]) => {
        const done = results.filter((r) => r.status === 'OK').length;
        const skipped = results.reduce((sum, r) => sum + (r.skippedCount ?? 0), 0);
        const failed = results.filter((r) => r.status === 'FAILED');
        if (done) {
            uiUtils.showSuccess(i18n.t(mode === 'move' ? 'layout:transfer.moved' : 'layout:transfer.copied', { count: done }));
        }
        if (skipped) {
            uiUtils.showInfor(i18n.t('layout:transfer.skippedInside', { count: skipped }));
        }
        if (failed.length) {
            const lines = failed.slice(0, 3).map((r) =>
                `${nameOf(items.find((i) => i.id === r.id) ?? r)}: ${i18n.t(`layout:transfer.error.${r.errorCode}`, { defaultValue: r.message })}`);
            if (failed.length > 3) lines.push(i18n.t('layout:transfer.moreErrors', { count: failed.length - 3 }));
            uiUtils.showError(lines.join(' · '));
        }
    };

    const transfer = async (mode: TransferMode, items: TransferItem[], targetId: string | null) => {
        if (!projectId || !items.length) return;
        if (mode === 'move' && changesAccess(items, targetId)) {
            const confirmed = await new Promise<boolean>((resolve) => {
                Modal.confirm({
                    title: i18n.t('access:move.title'),
                    content: i18n.t('access:move.warning'),
                    okText: i18n.t('access:move.ok'),
                    onOk: () => resolve(true),
                    onCancel: () => resolve(false),
                });
            });
            if (!confirmed) return;
        }
        try {
            const results = await transferApi(mode, projectId, items, targetId);
            report(mode, items, results);
        } catch (error) {
            uiUtils.showError(error instanceof Error ? error.message : i18n.t('layout:transfer.failed'));
        } finally {
            selection.clear();
            onChanged();
        }
    };

    // tai nhieu muc: kiem quyen va tran truoc bang POST roi de trinh duyet tu tai zip
    const download = async (items: TransferItem[]) => {
        if (!projectId || !items.length) return;
        const assetIds = items.filter((i) => i.type === 'ASSET').map((i) => i.id);
        const folderIds = items.filter((i) => i.type === 'FOLDER').map((i) => i.id);
        try {
            const res = await FolderControllerService.checkSelection({ body: { projectId, assetIds, folderIds } });
            if (!res?.isSuccessful) throw new Error(res?.message);
            const query = new URLSearchParams({ projectId });
            assetIds.forEach((id) => query.append('assetIds', id));
            folderIds.forEach((id) => query.append('folderIds', id));
            const link = document.createElement('a');
            link.href = `${API_BASE}/folder/download-zip/selection?${query.toString()}`;
            link.target = '_blank';
            link.rel = 'noopener';
            document.body.appendChild(link);
            link.click();
            link.remove();
            selection.clear();
        } catch (error) {
            uiUtils.showError(error instanceof Error && error.message ? error.message : i18n.t('layout:transfer.downloadFailed'));
        }
    };

    // chi dua vao thung rac, goi tung muc de muc loi khong chan muc con lai
    const trash = (items: TransferItem[]) => {
        if (!items.length) return;
        Modal.confirm({
            title: i18n.t('layout:transfer.trashConfirm', { count: items.length }),
            content: items.slice(0, 5).map(nameOf).join(', ') + (items.length > 5 ? '…' : ''),
            okText: i18n.t('layout:transfer.trash'),
            okButtonProps: { danger: true },
            onOk: async () => {
                const failed: string[] = [];
                for (const item of items) {
                    try {
                        const res = item.type === 'FOLDER'
                            ? await FolderControllerService.moveToTrash({ folderId: item.id })
                            : await AssetControllerService.moveToTrash({ assetId: item.id });
                        if (!res?.isSuccessful) throw new Error(res?.message);
                    } catch (error) {
                        failed.push(`${nameOf(item)}${error instanceof Error && error.message ? `: ${error.message}` : ''}`);
                    }
                }
                const done = items.length - failed.length;
                if (done) uiUtils.showSuccess(i18n.t('layout:transfer.trashed', { count: done }));
                if (failed.length) {
                    uiUtils.showError(i18n.t('layout:transfer.trashFailed', { count: failed.length }) + ' ' + failed.slice(0, 3).join(' · '));
                }
                selection.clear();
                onChanged();
            },
        });
    };

    const copyToClipboard = (mode: 'copy' | 'cut', items: TransferItem[]) => {
        if (!projectId || !items.length || !(mode === 'cut' ? canMove : canCopy)) return;
        clipboardStore.set(mode, projectId, items.map((i) => ({ ...i, name: nameOf(i) })));
        uiUtils.showInfor(i18n.t(mode === 'cut' ? 'layout:transfer.cutReady' : 'layout:transfer.copyReady', { count: items.length }));
    };

    const paste = async (targetId: string | null) => {
        const { items, mode, projectId: from } = clipboardStore;
        if (!items.length || from !== projectId || !canPaste) return;
        if (mode === 'cut') clipboardStore.clear();
        await transfer(mode === 'cut' ? 'move' : 'copy', [...items], targetId);
    };

    // dan vao folder dang chon neu chon dung mot folder, khong thi vao folder dang mo
    const pasteTarget = selectedItems.length === 1 && selectedItems[0].type === 'FOLDER'
        && !clipboardStore.items.some((i) => i.id === selectedItems[0].id)
        ? selectedItems[0].id : current;

    useFileHotkeys({
        hasSelection: selectedItems.length > 0,
        onCopy: () => copyToClipboard('copy', selectedItems),
        onCut: () => copyToClipboard('cut', selectedItems),
        onPaste: () => void paste(pasteTarget),
        onSelectAll: selection.selectAll,
        onEscape: () => {
            selection.clear();
            clipboardStore.clear();
        },
    });

    /** Prop dich tha cho folder card, node cay va breadcrumb; null = goc project. */
    const dropProps = (targetId: string | null) => dropTargetProps(
        (items) => {
            const chain = targetId ? [targetId, ...(tree.get(targetId)?.ancestorIds ?? [])] : [];
            return canPaste && items.length > 0 && !items.some((i) => i.type === 'FOLDER' && chain.includes(i.id));
        },
        (items, mode) => {
            if (mode === 'move' && (targetId === current || !canMove)) return;
            if (mode === 'copy' && !canCopy) return;
            void transfer(mode, [...items], targetId);
        },
    );

    // keo/chuot phai tren muc chua chon thi chon rieng muc do
    const keysFor = (key: string) => {
        if (selection.selected.has(key)) return [...selection.selected];
        selection.replace([key]);
        return [key];
    };

    const cardItem = (type: TransferItem['type'], id: string): CardItemState => {
        const key = itemKey(type, id);
        if (type === 'ASSET' && busy.has(id)) {
            return { itemKey: key, selected: false, cut: false, locked: true, onSelect: () => {} };
        }
        return {
            itemKey: key,
            selected: selection.selected.has(key),
            cut: cutKeys.has(key),
            selecting: selectedItems.length > 0,
            onSelect: (mods) => selection.select(key, mods),
            // cam ung: khong keo tha, khong chuot phai de nhuong cho nhan giu
            rootProps: isCoarsePointer() ? { onContextMenu: (e: ReactMouseEvent) => e.preventDefault() } : {
                draggable: canMove || canCopy,
                onDragStart: (e) => {
                    const keys = keysFor(key);
                    startItemDrag(e, keys.map(fromKey), i18n.t('layout:transfer.selected', { count: keys.length }));
                },
                onDragEnd: endItemDrag,
                onContextMenu: (e: ReactMouseEvent) => {
                    e.preventDefault();
                    setMenu({ x: e.clientX, y: e.clientY, keys: keysFor(key) });
                },
                ...(type === 'FOLDER' ? dropProps(id) : {}),
            },
        };
    };

    const menuItems = (keys: string[]): MenuProps['items'] => {
        const items = keys.map(fromKey);
        const single = items.length === 1 ? items[0] : undefined;
        return [
            ...(single ? [{
                key: 'open',
                label: i18n.t('layout:transfer.open'),
                icon: <FolderOpenOutlined />,
                onClick: () => {
                    const asset = assets.find((a) => a.asset?.assetId === single.id);
                    if (single.type === 'FOLDER') onOpenFolder(single.id);
                    else if (asset) onOpenAsset(asset);
                },
            }] : []),
            { key: 'moveTo', label: i18n.t('layout:transfer.moveTo'), icon: <FolderOpenOutlined />, disabled: !canMove, onClick: () => setDialog({ mode: 'move', items }) },
            { key: 'copyTo', label: i18n.t('layout:transfer.copyTo'), icon: <CopyOutlined />, disabled: !canCopy, onClick: () => setDialog({ mode: 'copy', items }) },
            { type: 'divider' as const },
            { key: 'cut', label: i18n.t('layout:transfer.cut'), icon: <ScissorOutlined />, extra: 'Ctrl+X', disabled: !canMove, onClick: () => copyToClipboard('cut', items) },
            { key: 'copy', label: i18n.t('layout:transfer.copy'), icon: <CopyOutlined />, extra: 'Ctrl+C', disabled: !canCopy, onClick: () => copyToClipboard('copy', items) },
            ...(single?.type === 'FOLDER' ? [{
                key: 'paste',
                label: i18n.t('layout:transfer.paste'),
                icon: <SnippetsOutlined />,
                extra: 'Ctrl+V',
                disabled: !canPaste || !clipboardStore.items.length || clipboardStore.items.some((i) => i.id === single.id),
                onClick: () => void paste(single.id),
            }] : []),
        ];
    };

    const toolbar = selectedItems.length > 0 ? (
        <SelectionToolbar
            count={selectedItems.length}
            canMove={canMove}
            canCopy={canCopy}
            canDownload={canCopy}
            canTrash={folderStore.can(Action.TRASH)}
            onDownload={() => void download(selectedItems)}
            onTrash={() => trash(selectedItems)}
            onMove={() => setDialog({ mode: 'move', items: selectedItems })}
            onCopy={() => setDialog({ mode: 'copy', items: selectedItems })}
            onClear={selection.clear}
        />
    ) : null;

    const breadcrumb = crumbs.length > 1
        ? <DropBreadcrumb crumbs={crumbs} onOpen={onOpenFolder} dropProps={dropProps} />
        : null;

    const overlays = (
        <>
            {menu && (
                <Dropdown
                    open
                    trigger={['click']}
                    menu={{ items: menuItems(menu.keys), onClick: () => setMenu(null) }}
                    onOpenChange={(open) => { if (!open) setMenu(null); }}
                >
                    <div className="pointer-events-none fixed h-px w-px" style={{ left: menu.x, top: menu.y }} />
                </Dropdown>
            )}
            {dialog && (
                <MoveCopyDialog
                    mode={dialog.mode}
                    items={dialog.items}
                    treeItems={folderStore.treeItems}
                    projectName={projectName}
                    sourceFolderId={dialog.items.some((i) => i.id === current)
                        ? tree.get(current!)?.parentFolderId ?? null
                        : current}
                    onCancel={() => setDialog(null)}
                    onConfirm={(targetId) => {
                        setDialog(null);
                        void transfer(dialog.mode, dialog.items, targetId);
                    }}
                />
            )}
        </>
    );

    // muc dan trong menu "..." canh nut Chia se: dan vao folder dang mo
    const pasteMenuItem = {
        key: 'paste',
        label: i18n.t('layout:transfer.paste'),
        icon: <SnippetsOutlined />,
        extra: 'Ctrl+V',
        disabled: !canPaste || clipboardStore.projectId !== projectId || !clipboardStore.items.length,
        onClick: () => void paste(current),
    };

    return {
        pasteMenuItem,
        isBusy: (assetId: string | undefined) => busy.has(assetId ?? ''),
        cardItem,
        dropProps,
        toolbar,
        breadcrumb,
        overlays,
        clearSelection: selection.clear,
        confirmTrash: trash,
        openDialog: (mode: TransferMode, items: TransferItem[]) => setDialog({ mode, items }),
    };
}
