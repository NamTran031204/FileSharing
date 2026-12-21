import { useCallback, useMemo, useRef, useState } from 'react';

/** Chon nhieu kieu Google Drive tren danh sach khoa theo thu tu hien thi. */
export function useItemSelection(orderedKeys: string[], scope: string) {
    const [state, setState] = useState<{ scope: string; keys: Set<string> }>({ scope, keys: new Set() });
    const anchor = useRef<string | null>(null);

    // doi folder thi bo chon; muc khong con hien thi khong tinh la dang chon
    const selected = useMemo(
        () => new Set(state.scope === scope ? orderedKeys.filter((key) => state.keys.has(key)) : []),
        [state, scope, orderedKeys],
    );

    const replace = useCallback((keys: Iterable<string>) => setState({ scope, keys: new Set(keys) }), [scope]);

    const select = (key: string, { toggle, range }: { toggle: boolean; range: boolean }) => {
        const from = anchor.current ? orderedKeys.indexOf(anchor.current) : -1;
        if (range && from >= 0) {
            const to = orderedKeys.indexOf(key);
            const span = orderedKeys.slice(Math.min(from, to), Math.max(from, to) + 1);
            replace(toggle ? [...selected, ...span] : span);
            return;
        }
        anchor.current = key;
        if (!toggle) {
            replace([key]);
            return;
        }
        const next = new Set(selected);
        if (!next.delete(key)) next.add(key);
        replace(next);
    };

    return {
        selected,
        select,
        replace,
        selectAll: () => replace(orderedKeys),
        clear: () => replace([]),
    };
}
