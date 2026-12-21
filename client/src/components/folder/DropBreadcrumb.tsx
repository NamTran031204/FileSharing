import type { HTMLAttributes } from 'react';
import { DROP_ACTIVE_CLASS } from '../../utils/itemDnd';

export interface DropCrumb {
    id: string | null;
    name: string;
}

interface DropBreadcrumbProps {
    crumbs: DropCrumb[];
    onOpen: (id: string | null) => void;
    dropProps: (id: string | null) => HTMLAttributes<HTMLElement>;
}

/** Duong dan folder, moi cap nhan tha de keo item nguoc len tren. */
const DropBreadcrumb = ({ crumbs, onOpen, dropProps }: DropBreadcrumbProps) => (
    <nav className="flex flex-wrap items-center gap-1 text-sm font-semibold text-muted-foreground">
        {crumbs.map((crumb, index) => (
            <span key={crumb.id ?? 'root'} className="flex items-center gap-1">
                {index > 0 && <span>/</span>}
                <button
                    type="button"
                    className={`cursor-pointer rounded-md px-2 py-1 hover:text-primary ${index === crumbs.length - 1 ? 'text-foreground' : ''} ${DROP_ACTIVE_CLASS}`}
                    onClick={() => onOpen(crumb.id)}
                    {...dropProps(crumb.id)}
                >
                    {crumb.name}
                </button>
            </span>
        ))}
    </nav>
);

export default DropBreadcrumb;
