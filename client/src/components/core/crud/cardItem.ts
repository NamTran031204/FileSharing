import type { HTMLAttributes, KeyboardEvent, MouseEvent } from 'react';

/** Trang thai chon/keo tha cua mot the. Khong truyen thi the giu hanh vi cu: click la mo. */
export interface CardItemState {
    itemKey: string;
    selected: boolean;
    /** file dang xu ly: khong chon, khong keo; van mo duoc bang double-click */
    locked?: boolean;
    /** dang cho dan sau Ctrl+X */
    cut: boolean;
    onSelect: (mods: { toggle: boolean; range: boolean }) => void;
    /** draggable, onDragStart, onDrop, onContextMenu... */
    rootProps?: HTMLAttributes<HTMLDivElement>;
}

const touch = () => window.matchMedia('(pointer: coarse)').matches;

export const cardInteractions = (item: CardItemState | undefined, open?: () => void) => ({
    role: 'button',
    tabIndex: 0,
    'aria-pressed': item?.selected,
    'data-item-key': item?.itemKey,
    ...item?.rootProps,
    onClick: (e: MouseEvent) => {
        const mods = { toggle: e.ctrlKey || e.metaKey, range: e.shiftKey };
        // cam ung khong co double-click: cham la mo, chon bang checkbox
        if (!item || (touch() && !mods.toggle && !mods.range)) {
            open?.();
            return;
        }
        item.onSelect(mods);
    },
    onDoubleClick: item ? () => open?.() : undefined,
    onKeyDown: (e: KeyboardEvent) => {
        if (e.target !== e.currentTarget) return;
        if (e.key === 'Enter') open?.();
        if (e.key === ' ' && item) {
            e.preventDefault();
            item.onSelect({ toggle: true, range: false });
        }
    },
});

export const cardStateClass = (item: CardItemState | undefined) =>
    `select-none ${item?.selected ? 'ring-2 ring-primary' : ''} ${item?.cut ? 'opacity-50' : ''}`;
