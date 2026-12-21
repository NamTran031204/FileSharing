import { makeAutoObservable } from 'mobx';
import type { TransferItem } from '../api/itemTransferApi';

/** Clipboard noi bo cho Ctrl+C/X/V, chi dung trong mot project; giu nguyen khi chuyen folder. */
export default class ClipboardStore {
    mode: 'copy' | 'cut' = 'copy';
    projectId: string | null = null;
    items: TransferItem[] = [];

    constructor() {
        makeAutoObservable(this);
    }

    set(mode: 'copy' | 'cut', projectId: string, items: TransferItem[]) {
        this.mode = mode;
        this.projectId = projectId;
        this.items = items;
    }

    clear() {
        this.projectId = null;
        this.items = [];
    }
}
