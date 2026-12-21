import type { HTMLAttributes, KeyboardEvent, MouseEvent, PointerEvent } from 'react';

/** Trang thai chon/keo tha cua mot the. Khong truyen thi the giu hanh vi cu: click la mo. */
export interface CardItemState {
    itemKey: string;
    selected: boolean;
    /** file dang xu ly: khong chon, khong keo; van mo duoc bang double-click */
    locked?: boolean;
    /** dang cho dan sau Ctrl+X */
    cut: boolean;
    /** dang co muc duoc chon: tren cam ung cham la chon/bo chon */
    selecting?: boolean;
    onSelect: (mods: { toggle: boolean; range: boolean }) => void;
    /** draggable, onDragStart, onDrop, onContextMenu... */
    rootProps?: HTMLAttributes<HTMLDivElement>;
}

const touch = () => window.matchMedia('(pointer: coarse)').matches;

// nhan giu tren cam ung; chi co mot ngon tay nhan giu cung luc nen de o cap module
let pressTimer: number | undefined;
let pressStart = { x: 0, y: 0 };
let longPressed = false;
const cancelPress = () => window.clearTimeout(pressTimer);

export const cardInteractions = (item: CardItemState | undefined, open?: () => void) => ({
    onPointerDown: (e: PointerEvent) => {
        longPressed = false;
        cancelPress();
        if (!item || item.locked || e.pointerType === 'mouse') return;
        pressStart = { x: e.clientX, y: e.clientY };
        pressTimer = window.setTimeout(() => {
            longPressed = true;
            item.onSelect({ toggle: true, range: false });
        }, 500);
    },
    onPointerMove: (e: PointerEvent) => {
        if (Math.hypot(e.clientX - pressStart.x, e.clientY - pressStart.y) > 10) cancelPress();
    },
    onPointerUp: cancelPress,
    onPointerCancel: cancelPress,
    role: 'button',
    tabIndex: 0,
    'aria-pressed': item?.selected,
    'data-item-key': item?.itemKey,
    ...item?.rootProps,
    onClick: (e: MouseEvent) => {
        // click sinh ra sau khi nhan giu thi bo qua
        if (longPressed) {
            longPressed = false;
            return;
        }
        const mods = { toggle: e.ctrlKey || e.metaKey, range: e.shiftKey };
        // cam ung khong co double-click: cham la mo, chon bang checkbox
        if (item && touch() && item.selecting && !item.locked) {
            item.onSelect({ toggle: true, range: false });
            return;
        }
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
    `select-none [-webkit-touch-callout:none] ${item?.selected ? 'ring-2 ring-primary' : ''} ${item?.cut ? 'opacity-50' : ''}`;
