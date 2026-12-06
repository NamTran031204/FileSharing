import type { Entry } from '../api/api/index.defs';

export const formatBytes = (bytes?: number): string => {
    if (!bytes || bytes === 0) return '—';
    const units = ['B', 'KB', 'MB', 'GB'];
    let value = bytes;
    let unitIndex = 0;
    while (value >= 1024 && unitIndex < units.length - 1) {
        value /= 1024;
        unitIndex++;
    }
    return `${value.toFixed(1)} ${units[unitIndex]}`;
};

export interface DownloadTreeNode {
    key: string;
    name: string;
    isDirectory: boolean;
    locked: boolean;
    size?: number;
    children?: DownloadTreeNode[];
}

// ghep path dang "A/B/c.jpg" (thu muc ket thuc bang "/") thanh cay long nhau, thu muc truoc file, cung loai xep theo ten
export const buildDownloadTree = (entries: Entry[] = []): DownloadTreeNode[] => {
    const roots: DownloadTreeNode[] = [];
    const dirs = new Map<string, DownloadTreeNode>();

    const attach = (parentKey: string, node: DownloadTreeNode) => {
        const parent = dirs.get(parentKey);
        if (parent) parent.children!.push(node);
        else roots.push(node);
    };

    const sortNodes = (nodes: DownloadTreeNode[]) => {
        nodes.sort((a, b) => Number(b.isDirectory) - Number(a.isDirectory) || a.name.localeCompare(b.name));
        nodes.forEach((n) => n.children && sortNodes(n.children));
    };

    // thu muc dung truoc de cha luon co san khi gan file
    const ordered = [...entries].sort((a, b) => Number(!!b.directory) - Number(!!a.directory));
    for (const e of ordered) {
        const path = e.path ?? '';
        const parts = path.split('/').filter(Boolean);
        if (!parts.length) continue;
        const key = parts.join('/');
        const parentKey = parts.slice(0, -1).join('/');
        const node: DownloadTreeNode = {
            key,
            name: parts[parts.length - 1],
            isDirectory: !!e.directory,
            locked: !!e.locked,
            size: e.size === undefined ? undefined : Number(e.size),
            children: e.directory ? [] : undefined,
        };
        if (node.isDirectory) dirs.set(key, node);
        attach(parentKey, node);
    }
    sortNodes(roots);
    return roots;
};
