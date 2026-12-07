import { type ReactNode, useState } from 'react';
import { Input, Modal, type MenuProps } from 'antd';
import {
    CheckCircleOutlined,
    DeleteOutlined,
    EditOutlined,
    LogoutOutlined,
    TeamOutlined,
    UndoOutlined,
} from '@ant-design/icons';
import dayjs from 'dayjs';
import { ProjectControllerService } from '../../api/api/ProjectControllerService';
import { AccessRole, Action, ProjectStatus, type ProjectDetailDTO } from '../../api/api/index.defs';
import AccessManageModal from '../share/AccessManageModal.tsx';
import CreateProjectModal, { type CreateProjectFormValues } from './CreateProjectModal.tsx';
import uiUtils from '../../utils/uiUtils.tsx';
import i18n from '../../i18n';

interface UseProjectActionsArgs {
    /** project tu get-by-id (co myAccess); null khi chua tai */
    project: ProjectDetailDTO | null;
    onChanged: () => void;
    onLeft: () => void;
    onTrashed?: () => void;
}

const t = (key: string) => i18n.t(`project:actions.${key}`);

// loi server nam trong envelope response (axios reject voi response.data)
const errorMessage = (e: unknown): string =>
    (e as { response?: { data?: { message?: string } } })?.response?.data?.message
    ?? (e as Error)?.message
    ?? t('error');

export function useProjectActions({ project, onChanged, onLeft, onTrashed }: UseProjectActionsArgs) {
    const [editOpen, setEditOpen] = useState(false);
    const [saving, setSaving] = useState(false);
    const [membersOpen, setMembersOpen] = useState(false);
    const [deleteOpen, setDeleteOpen] = useState(false);
    const [deleteName, setDeleteName] = useState('');
    const [deleting, setDeleting] = useState(false);

    const projectId = project?.projectId;
    const ownRole = project?.myAccess?.ownRole;
    const caps = project?.myAccess?.capabilities ?? [];
    const status = project?.status;

    // chay 1 request, bao thanh cong/loi bang toast, thanh cong thi goi done
    const run = async (call: () => Promise<{ isSuccessful?: boolean; message?: string }>, okKey: string, done: () => void) => {
        try {
            const res = await call();
            if (!res?.isSuccessful) throw new Error(res?.message || t('error'));
            uiUtils.showSuccess(t(okKey));
            done();
        } catch (e) {
            uiUtils.showError(errorMessage(e));
        }
    };

    const handleSave = async (values: CreateProjectFormValues) => {
        if (!projectId) return;
        setSaving(true);
        await run(
            () => ProjectControllerService.updateDetail({
                body: {
                    projectId,
                    projectName: values.projectName,
                    projectCode: values.projectCode,
                    description: values.description,
                    startDate: values.startDate?.toDate(),
                    endDate: values.endDate?.toDate(),
                },
            }),
            'updated',
            () => { setEditOpen(false); onChanged(); },
        );
        setSaving(false);
    };

    const setStatus = (next: ProjectStatus, okKey: string) => {
        if (!projectId) return;
        void run(() => ProjectControllerService.status({ projectId, body: { status: next } }), okKey, onChanged);
    };

    const confirmTrash = () => {
        if (!projectId) return;
        Modal.confirm({
            title: t('trashTitle'),
            content: (
                <ul className="m-0 list-disc pl-5">
                    {[1, 2, 3, 4].map((n) => <li key={n}>{t(`trashContent${n}`)}</li>)}
                </ul>
            ),
            okText: t('trashOk'),
            cancelText: t('cancel'),
            okButtonProps: { danger: true },
            onOk: () => run(() => ProjectControllerService.archive({ projectId }), 'trashed', onTrashed ?? onChanged),
        });
    };

    const confirmLeave = () => {
        if (!projectId) return;
        Modal.confirm({
            title: t('leaveTitle'),
            content: t('leaveContent'),
            okText: t('leaveOk'),
            cancelText: t('cancel'),
            okButtonProps: { danger: true },
            onOk: () => run(() => ProjectControllerService.leave({ projectId }), 'left', onLeft),
        });
    };

    const openRestore = () => {
        if (!projectId) return;
        Modal.confirm({
            title: t('restoreTitle'),
            content: t('restoreContent'),
            okText: t('restore'),
            cancelText: t('cancel'),
            onOk: () => run(() => ProjectControllerService.restore({ projectId }), 'restored', onChanged),
        });
    };

    const openDelete = () => {
        setDeleteName('');
        setDeleteOpen(true);
    };

    const handleDelete = async () => {
        if (!projectId) return;
        setDeleting(true);
        await run(() => ProjectControllerService.delete({ projectId }), 'deleted', () => { setDeleteOpen(false); onChanged(); });
        setDeleting(false);
    };

    const canManage = caps.includes(Action.MANAGE_PROJECT);
    const items: MenuProps['items'] = [];
    if (ownRole) {
        if (canManage) items.push({ key: 'edit', icon: <EditOutlined />, label: t('edit'), onClick: () => setEditOpen(true) });
        if (caps.includes(Action.VIEW_PEOPLE)) {
            items.push({ key: 'members', icon: <TeamOutlined />, label: t('members'), onClick: () => setMembersOpen(true) });
        }
        if (canManage && status === ProjectStatus.ACTIVE) {
            items.push({ key: 'complete', icon: <CheckCircleOutlined />, label: t('markCompleted'), onClick: () => setStatus(ProjectStatus.COMPLETED, 'completed') });
        }
        if (canManage && status === ProjectStatus.COMPLETED) {
            items.push({ key: 'reopen', icon: <UndoOutlined />, label: t('reopen'), onClick: () => setStatus(ProjectStatus.ACTIVE, 'reopened') });
        }
        if (ownRole !== AccessRole.OWNER) {
            items.push({ key: 'leave', icon: <LogoutOutlined />, label: t('leave'), onClick: confirmLeave });
        }
        // MANAGER khong co ARCHIVE_PROJECT (chi OWNER) nhung van hien muc disable + tooltip theo spec
        const allowed = caps.includes(Action.ARCHIVE_PROJECT);
        if (status !== ProjectStatus.ARCHIVED && (allowed || ownRole === AccessRole.MANAGER)) {
            if (items.length) items.push({ type: 'divider' });
            items.push({
                key: 'trash',
                icon: <DeleteOutlined />,
                danger: true,
                disabled: !allowed,
                label: allowed ? t('trash') : <span title={t('ownerOnly')}>{t('trash')}</span>,
                onClick: confirmTrash,
            });
        }
    }

    const modals: ReactNode = projectId ? (
        <>
            <CreateProjectModal
                open={editOpen}
                mode="edit"
                confirmLoading={saving}
                initialValues={{
                    projectName: project?.projectName,
                    projectCode: project?.projectCode,
                    description: project?.description,
                    startDate: project?.startDate ? dayjs(project.startDate) : undefined,
                    endDate: project?.endDate ? dayjs(project.endDate) : undefined,
                }}
                onCancel={() => setEditOpen(false)}
                onCreate={handleSave}
            />
            <Modal
                open={deleteOpen}
                title={i18n.t('project:trash.deleteTitle')}
                okText={i18n.t('project:trash.deleteForever')}
                cancelText={t('cancel')}
                okButtonProps={{ danger: true, disabled: deleteName !== project?.projectName, loading: deleting }}
                onOk={() => void handleDelete()}
                onCancel={() => setDeleteOpen(false)}
                destroyOnHidden
            >
                <p>{i18n.t('project:trash.deleteContent')}</p>
                <p className="mb-2">{i18n.t('project:trash.deleteTypeName', { name: project?.projectName })}</p>
                <Input value={deleteName} onChange={(e) => setDeleteName(e.target.value)} />
            </Modal>
            {membersOpen && (
                <AccessManageModal open type="project" id={projectId} onClose={() => setMembersOpen(false)} onChanged={onChanged} />
            )}
        </>
    ) : null;

    return { items, modals, openMembers: () => setMembersOpen(true), openRestore, openDelete };
}
