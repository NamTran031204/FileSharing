// viet tay (khong chay gen-api): POST api/project/{projectId}/items/move|copy
import { authFetch, type CommonResponse } from './baseApi';

export type TransferMode = 'move' | 'copy';

export interface TransferItem {
    type: 'ASSET' | 'FOLDER';
    id: string;
    /** chi de hien trong thong bao, khong gui len server */
    name?: string;
}

export interface TransferResult extends TransferItem {
    status: 'OK' | 'SKIPPED' | 'FAILED';
    errorCode?: string;
    message?: string;
    newId?: string;
    skippedCount?: number;
}

export const transferApi = async (
    mode: TransferMode,
    projectId: string,
    items: TransferItem[],
    targetFolderId: string | null,
): Promise<TransferResult[]> => {
    const res = await authFetch(`/project/${encodeURIComponent(projectId)}/items/${mode}`, {
        method: 'POST',
        body: JSON.stringify({ items: items.map(({ type, id }) => ({ type, id })), targetFolderId }),
    });
    const body = (await res.json().catch(() => null)) as CommonResponse<{ results: TransferResult[] }> | null;
    if (!res.ok || !body?.isSuccessful || !body.data) {
        throw new Error(body?.message ?? `HTTP ${res.status}`);
    }
    return body.data.results;
};
