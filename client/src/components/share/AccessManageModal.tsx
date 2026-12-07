import { DeleteOutlined } from '@ant-design/icons';
import { Button, Input, Modal, Select, Spin, Tooltip } from 'antd';
import { type ReactNode, useEffect, useRef, useState } from 'react';
import { AccessControllerService } from '../../api/api/AccessControllerService';
import { FolderControllerService } from '../../api/api/FolderControllerService';
import { ProjectControllerService } from '../../api/api/ProjectControllerService';
import {
    AccessRole,
    Action,
    ProjectStatus,
    SourceType,
    type MyAccessDTO,
    type PeopleResponseDTO,
    type Person,
} from '../../api/api/index.defs';
import UserAvatar from '../core/common/UserAvatar';
import uiUtils from '../../utils/uiUtils.tsx';
import i18n from '../../i18n';

export type AccessTarget = 'project' | 'folder';

interface AccessManageModalProps {
    open: boolean;
    type: AccessTarget;
    id: string;
    onClose: () => void;
    /** goi mot lan khi dong modal neu co thay doi, de trang cha tai lai badge/quyen */
    onChanged?: () => void;
}

const ROLE_ORDER = [AccessRole.VIEWER, AccessRole.COMMENTER, AccessRole.EDITOR, AccessRole.MANAGER, AccessRole.OWNER];
const rank = (role?: AccessRole | null) => (role ? ROLE_ORDER.indexOf(role) : -1);
// project cap toi MANAGER, folder cap toi EDITOR
const scopeRoles = (type: AccessTarget) => ROLE_ORDER.slice(0, type === 'project' ? 4 : 3);
const PAGE_SIZE = 5;

const t = (key: string, options?: Record<string, unknown>) => i18n.t(`access:shareModal.${key}`, options);
const roleLabel = (role?: AccessRole | null) => (role ? i18n.t(`access:role.${role}`) : '');
const displayName = (p: Person) => p.publicUserName || p.email || p.userId || '';

// thong bao loi tu envelope server (axios reject voi response.data)
const errorMessage = (e: unknown): string =>
    (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? t('actionError');

const sourceLabel = (p: Person) => {
    if (p.source === SourceType.OWNER) return t('fromOwner');
    if (p.source === SourceType.FOLDER) return t('fromFolder', { folderName: p.folderName ?? '' });
    return t('fromProject');
};

const PersonRow = ({ person, muted, right }: { person: Person; muted?: boolean; right: ReactNode }) => (
    <li className={`flex items-center gap-3 ${muted ? 'opacity-60' : ''}`}>
        <UserAvatar name={person.publicUserName} email={person.email} size={28} />
        <div className="min-w-0 flex-1">
            <p className="m-0 truncate text-sm text-foreground">{displayName(person)}</p>
            {person.publicUserName && <p className="m-0 truncate text-xs text-muted-foreground">{person.email}</p>}
        </div>
        {right}
    </li>
);

/**
 * Modal quan ly thanh vien (project) / quyen truy cap (folder): danh sach thanh vien gop, o moi email,
 * cong tac tai. Moi thao tac ghi ngay; trang cha chi tai lai mot lan khi dong modal.
 */
const AccessManageModal = ({ open, type, id, onClose, onChanged }: AccessManageModalProps) => {
    const [loading, setLoading] = useState(false);
    const [busy, setBusy] = useState(false);
    const [myAccess, setMyAccess] = useState<MyAccessDTO>();
    const [people, setPeople] = useState<PeopleResponseDTO>();
    const [email, setEmail] = useState('');
    const [inviteRole, setInviteRole] = useState<AccessRole>(AccessRole.VIEWER);
    const [reloadKey, setReloadKey] = useState(0);
    const [status, setStatus] = useState<ProjectStatus>();
    const [visibleCount, setVisibleCount] = useState(PAGE_SIZE);
    // cong tac tai hien gia tri hieu luc; luu o day de doi ngay khong cho tai lai
    const [viewersCanDownload, setViewersCanDownload] = useState(true);
    const changed = useRef(false);

    useEffect(() => {
        if (!open) return;
        let cancelled = false;
        setLoading(true);
        const detail = type === 'project'
            ? ProjectControllerService.getById({ projectId: id }).then((res) => res.data)
            : FolderControllerService.getById({ folderId: id }).then((res) => res.data);
        Promise.all([detail, AccessControllerService.people({ type, id })])
            .then(([data, peopleRes]) => {
                if (cancelled) return;
                setMyAccess(data?.myAccess);
                setStatus(type === 'project' ? (data as { status?: ProjectStatus } | undefined)?.status : undefined);
                setViewersCanDownload(data?.myAccess?.viewersCanDownload ?? true);
                setPeople(peopleRes.data);
            })
            .catch(() => { if (!cancelled) uiUtils.showError(t('loadError')); })
            .finally(() => { if (!cancelled) setLoading(false); });
        return () => { cancelled = true; };
    }, [open, type, id, reloadKey]);

    const can = (action: Action) => !!myAccess?.capabilities?.includes(action);
    const myRank = rank(myAccess?.ownRole);
    const canManage = can(Action.MANAGE_ACCESS);

    const run = async (fn: () => Promise<unknown>, successMessage: string): Promise<boolean> => {
        setBusy(true);
        try {
            await fn();
            uiUtils.showSuccess(successMessage);
            changed.current = true;
            setReloadKey((k) => k + 1);
            return true;
        } catch (e) {
            uiUtils.showError(errorMessage(e));
            return false;
        } finally {
            setBusy(false);
        }
    };

    const handleClose = () => {
        if (changed.current) onChanged?.();
        changed.current = false;
        onClose();
    };

    const handleInvite = async () => {
        const value = email.trim();
        if (!/^\S+@\S+\.\S+$/.test(value)) {
            uiUtils.showError(t('inviteEmailInvalid'));
            return;
        }
        const ok = await run(
            () => AccessControllerService.grants2({ type, id, body: { email: value, role: inviteRole } }),
            t('invited', { email: value }),
        );
        if (ok) setEmail('');
    };

    const handleChangeRole = (person: Person, role: AccessRole) =>
        void run(() => AccessControllerService.grants({ type, id, userId: person.userId ?? '', body: { role } }), t('roleChanged'));

    const handleRemove = (person: Person) =>
        Modal.confirm({
            title: t('removeConfirm', { name: displayName(person) }),
            okText: t('remove'),
            okButtonProps: { danger: true },
            onOk: () => run(() => AccessControllerService.grants1({ type, id, userId: person.userId ?? '' }), t('removed')),
        });

    const handleDownloadChange = async (value: boolean) => {
        const ok = await run(
            () => AccessControllerService.settings({ type, id, body: { viewersCanDownload: value } }),
            t('settingsSaved'),
        );
        if (ok) setViewersCanDownload(value);
    };

    const roleOptions = (roles: AccessRole[]) =>
        roles.map((role) => ({
            value: role,
            label: roleLabel(role),
            // khong cap vuot vai tro cua minh; MANAGER can MANAGE_ACCESS
            disabled: rank(role) > myRank || (role === AccessRole.MANAGER && !canManage),
        }));

    const direct = people?.direct ?? [];
    const inherited = people?.inherited ?? [];
    const members = [
        ...direct.map((person) => ({ person, inheritedRow: false })),
        ...inherited.map((person) => ({ person, inheritedRow: true })),
    ];
    const visible = members.slice(0, visibleCount);
    const headingKey = type === 'project' ? 'membersInProject' : 'membersInFolder';

    return (
        <Modal
            open={open}
            title={type === 'project' ? t('titleProject') : t('manageTitleFolder')}
            onCancel={handleClose}
            footer={null}
            width={600}
            centered
            destroyOnHidden
        >
            <Spin spinning={loading}>
                <div className="flex max-h-[calc(80vh-7rem)] flex-col gap-4 pt-2">
                    <p className="m-0 text-xs font-semibold uppercase tracking-wide text-muted-foreground">{t(headingKey)}</p>

                    {can(Action.INVITE) && (
                        <div className="flex gap-2">
                            <Input
                                value={email}
                                onChange={(e) => setEmail(e.target.value)}
                                onPressEnter={() => void handleInvite()}
                                placeholder={t('invitePlaceholder')}
                                aria-label={t('invitePlaceholder')}
                                disabled={busy}
                            />
                            <Select
                                value={inviteRole}
                                onChange={setInviteRole}
                                options={roleOptions(scopeRoles(type))}
                                className="min-w-40"
                                aria-label={t('inviteRole')}
                                disabled={busy}
                            />
                            <Button type="primary" onClick={() => void handleInvite()} loading={busy} disabled={!email.trim()}>
                                {t('invite')}
                            </Button>
                        </div>
                    )}

                    {type === 'project' && status === ProjectStatus.COMPLETED && myRank >= rank(AccessRole.EDITOR) && (
                        <p className="m-0 text-sm text-muted-foreground">{t('completedHint')}</p>
                    )}

                    <div className="min-h-0 flex-1 overflow-y-auto pr-1">
                        {members.length === 0 && <p className="m-0 text-sm text-muted-foreground">{t('directEmpty')}</p>}
                        <ul className="m-0 flex list-none flex-col gap-3 p-0">
                            {visible.map(({ person, inheritedRow }) => {
                                if (inheritedRow) {
                                    return (
                                        <PersonRow
                                            key={`inherited-${person.userId}-${person.folderId ?? person.source}`}
                                            person={person}
                                            muted
                                            right={
                                                <div className="flex flex-col items-end">
                                                    <span className="text-xs text-foreground">{roleLabel(person.role)}</span>
                                                    <span className="text-[11px] text-muted-foreground">{sourceLabel(person)}</span>
                                                </div>
                                            }
                                        />
                                    );
                                }
                                const editable = canManage && person.role !== AccessRole.OWNER && rank(person.role) <= myRank;
                                return (
                                    <PersonRow
                                        key={`direct-${person.userId}`}
                                        person={person}
                                        right={editable ? (
                                            <div className="flex items-center gap-1">
                                                <Select
                                                    size="small"
                                                    value={person.role}
                                                    onChange={(role: AccessRole) => handleChangeRole(person, role)}
                                                    options={roleOptions(scopeRoles(type))}
                                                    className="min-w-36"
                                                    aria-label={t('changeRole', { name: displayName(person) })}
                                                    disabled={busy}
                                                />
                                                <Tooltip title={t('remove')}>
                                                    <Button
                                                        size="small"
                                                        type="text"
                                                        danger
                                                        icon={<DeleteOutlined />}
                                                        aria-label={t('remove')}
                                                        disabled={busy}
                                                        onClick={() => handleRemove(person)}
                                                    />
                                                </Tooltip>
                                            </div>
                                        ) : (
                                            <span className="text-xs text-muted-foreground">{roleLabel(person.role)}</span>
                                        )}
                                    />
                                );
                            })}
                        </ul>
                        {visibleCount < members.length && (
                            <Button type="link" className="mt-2 px-0" onClick={() => setVisibleCount((n) => n + PAGE_SIZE)}>
                                {t('showMore')}
                            </Button>
                        )}
                    </div>

                    {can(Action.MANAGE_SETTINGS) && (
                        <section className="flex flex-wrap items-center justify-between gap-3 border-t border-border pt-4">
                            <span className="text-sm text-foreground">{t('downloadQuestion')}</span>
                            <Select
                                value={viewersCanDownload ? 'yes' : 'no'}
                                onChange={(v: string) => void handleDownloadChange(v === 'yes')}
                                options={[
                                    { value: 'yes', label: t('yes') },
                                    { value: 'no', label: t('no') },
                                ]}
                                className="min-w-36"
                                aria-label={t('downloadQuestion')}
                                disabled={busy}
                            />
                        </section>
                    )}
                </div>
            </Spin>
        </Modal>
    );
};

export default AccessManageModal;
