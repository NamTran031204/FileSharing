import type { DragEvent } from 'react';
import type { TransferItem, TransferMode } from '../api/itemTransferApi';

// MIME rieng de phan biet voi keo file tu he dieu hanh (types chua 'Files')
const MIME = 'application/x-filesharing-items';

// dragover khong doc duoc dataTransfer nen giu danh sach dang keo o day
let dragged: TransferItem[] = [];

export const itemKey = (type: TransferItem['type'], id: string) => `${type}:${id}`;

export const fromKey = (key: string): TransferItem => {
    const at = key.indexOf(':');
    return { type: key.slice(0, at) as TransferItem['type'], id: key.slice(at + 1) };
};

export function startItemDrag(e: DragEvent, items: TransferItem[], label: string) {
    dragged = items;
    e.dataTransfer.effectAllowed = 'copyMove';
    // Firefox chi bat dau keo khi co setData
    e.dataTransfer.setData(MIME, JSON.stringify(items));
    if (items.length > 1) {
        const badge = document.createElement('div');
        badge.textContent = label;
        badge.className = 'fixed -top-96 rounded-full bg-primary px-4 py-2 text-sm font-semibold text-white';
        document.body.appendChild(badge);
        e.dataTransfer.setDragImage(badge, 0, 0);
        setTimeout(() => badge.remove(), 0);
    }
}

export const endItemDrag = () => {
    dragged = [];
};

/**
 * Prop cho mot dich tha. Highlight bang data-drop-active de khong phai render lai.
 * accepts: tu choi dich khong hop le (chinh no, con chau, khong co quyen).
 */
export function dropTargetProps(
    accepts: (items: TransferItem[]) => boolean,
    onDrop: (items: TransferItem[], mode: TransferMode) => void,
) {
    const ours = (e: DragEvent) => e.dataTransfer.types.includes(MIME) && accepts(dragged);
    const clear = (e: DragEvent<HTMLElement>) => delete e.currentTarget.dataset.dropActive;
    return {
        onDragOver: (e: DragEvent<HTMLElement>) => {
            if (!ours(e)) return;
            e.preventDefault();
            e.stopPropagation();
            e.dataTransfer.dropEffect = e.ctrlKey || e.altKey ? 'copy' : 'move';
            e.currentTarget.dataset.dropActive = 'true';
        },
        onDragLeave: (e: DragEvent<HTMLElement>) => {
            if (!e.currentTarget.contains(e.relatedTarget as Node | null)) clear(e);
        },
        onDrop: (e: DragEvent<HTMLElement>) => {
            clear(e);
            if (!ours(e)) return;
            e.preventDefault();
            e.stopPropagation();
            onDrop(dragged, e.ctrlKey || e.altKey ? 'copy' : 'move');
            endItemDrag();
        },
    };
}

export const DROP_ACTIVE_CLASS = 'data-[drop-active=true]:ring-2 data-[drop-active=true]:ring-primary data-[drop-active=true]:bg-accent/20';
