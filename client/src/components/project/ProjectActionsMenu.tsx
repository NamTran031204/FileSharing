import { useState } from 'react';
import { Button, Dropdown } from 'antd';
import { MoreOutlined } from '@ant-design/icons';
import { ProjectControllerService } from '../../api/api/ProjectControllerService';
import { type ProjectDetailDTO } from '../../api/api/index.defs';
import { useProjectActions } from './useProjectActions.tsx';
import i18n from '../../i18n';

interface ProjectActionsMenuProps {
    projectId: string;
    onChanged: () => void;
    onLeft: () => void;
}

// menu "..." tren the project: tai get-by-id khi mo menu de lay myAccess/status moi nhat
const ProjectActionsMenu = ({ projectId, onChanged, onLeft }: ProjectActionsMenuProps) => {
    const [project, setProject] = useState<ProjectDetailDTO | null>(null);
    const [loading, setLoading] = useState(false);
    const { items, modals } = useProjectActions({ project, onChanged, onLeft });

    const load = async () => {
        setLoading(true);
        try {
            const res = await ProjectControllerService.getById({ projectId });
            setProject(res.data ?? null);
        } catch {
            setProject(null);
        } finally {
            setLoading(false);
        }
    };

    const menuItems = loading
        ? [{ key: 'loading', label: i18n.t('project:actions.loading'), disabled: true }]
        : items;

    return (
        <div onClick={(e) => e.stopPropagation()} onKeyDown={(e) => e.stopPropagation()}>
            <Dropdown
                trigger={['click']}
                menu={{ items: menuItems }}
                onOpenChange={(open) => { if (open) void load(); }}
            >
                <Button
                    type="text"
                    shape="circle"
                    icon={<MoreOutlined />}
                    aria-label={i18n.t('project:actions.menuLabel')}
                />
            </Dropdown>
            {modals}
        </div>
    );
};

export default ProjectActionsMenu;
