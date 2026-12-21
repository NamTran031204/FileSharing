import { useHotkeys } from 'react-hotkeys-hook';

interface FileHotkeys {
    onCopy: () => void;
    onCut: () => void;
    onPaste: () => void;
    onSelectAll: () => void;
    onEscape: () => void;
    /** co muc dang chon; khong thi de Ctrl+C sao chep van ban nhu binh thuong */
    hasSelection: boolean;
}

// khong chay khi dang mo modal; o nhap lieu da duoc react-hotkeys-hook bo qua san
const noModal = () => ![...document.querySelectorAll<HTMLElement>('.ant-modal-wrap, .ant-drawer-open')]
    .some((el) => el.style.display !== 'none');

export function useFileHotkeys({ onCopy, onCut, onPaste, onSelectAll, onEscape, hasSelection }: FileHotkeys) {
    const run = (handler: () => void, guard = true) => (e: KeyboardEvent) => {
        if (!guard || !noModal()) return;
        e.preventDefault();
        handler();
    };
    useHotkeys('mod+c', run(onCopy, hasSelection), [onCopy, hasSelection]);
    useHotkeys('mod+x', run(onCut, hasSelection), [onCut, hasSelection]);
    useHotkeys('mod+v', run(onPaste), [onPaste]);
    useHotkeys('mod+a', run(onSelectAll), [onSelectAll]);
    useHotkeys('escape', run(onEscape), [onEscape]);
}
