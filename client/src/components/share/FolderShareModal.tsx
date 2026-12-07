import { CopyOutlined, GlobalOutlined, LockOutlined } from '@ant-design/icons';
import { Button, Checkbox, Modal, Select, Spin, Tooltip } from 'antd';
import { useEffect, useRef, useState } from 'react';
import { AccessControllerService } from '../../api/api/AccessControllerService';
import { FolderControllerService } from '../../api/api/FolderControllerService';
import {
    AccessRole,
    Action,
    ShareTokenTime,
    type LinkRequestDTO,
    type LinkSettingsDTO,
    type MyAccessDTO,
} from '../../api/api/index.defs';
import uiUtils from '../../utils/uiUtils.tsx';
import { LangUtil } from '../../utils/lang.util';
import i18n from '../../i18n';

interface FolderShareModalProps {
    open: boolean;
    folderId: string;
    onClose: () => void;
    /** goi mot lan sau khi luu (hoac dong sau khi luu do dang) de trang cha tai lai */
    onSaved?: () => void;
}

type LinkRole = 'VIEWER' | 'COMMENTER' | 'NONE';

interface Draft {
    anyone: boolean;
    role: LinkRole;
    proofOn: boolean;
    viewExpiry?: ShareTokenTime;
    proofExpiry?: ShareTokenTime;
    regenView: boolean;
    regenProof: boolean;
    viewersCanDownload: boolean;
}

const RANGES = [ShareTokenTime.UNLIMITED, ShareTokenTime.ONE_DAY, ShareTokenTime.ONE_WEEK, ShareTokenTime.ONE_MONTH, ShareTokenTime.ONE_YEAR];

const t = (key: string, options?: Record<string, unknown>) => i18n.t(`access:shareModal.${key}`, options);
const roleLabel = (role: LinkRole) => (role === 'NONE' ? t('linkRoleNone') : i18n.t(`access:role.${role}`));

const errorMessage = (e: unknown): string =>
    (e as { response?: { data?: { message?: string } } })?.response?.data?.message ?? t('actionError');

// khi chon "Chi nguoi duoc them" cac truong cua link khong con y nghia nen khong tinh la thay doi
const normalize = (d: Draft) => (d.anyone ? d : { anyone: false, viewersCanDownload: d.viewersCanDownload });
const sameDraft = (a: Draft, b: Draft) => JSON.stringify(normalize(a)) === JSON.stringify(normalize(b));

// trang thai nhap ban dau tu du lieu server
const draftFrom = (link: LinkSettingsDTO | undefined, viewersCanDownload: boolean): Draft => {
    const anyone = !!link && link.enabled !== false;
    return {
        anyone,
        role: !anyone ? 'VIEWER' : link?.role === AccessRole.COMMENTER ? 'COMMENTER' : link?.role === AccessRole.VIEWER ? 'VIEWER' : 'NONE',
        proofOn: !!link?.allowProofSelection,
        regenView: false,
        regenProof: false,
        viewersCanDownload,
    };
};

/**
 * Modal "Chia se" cua folder: truy cap chung, link xem, link chon anh, cong tac tai.
 * Moi thay doi nam tren giao dien den khi bam Luu; Luu gui toi da 2 request (link, settings).
 */
const FolderShareModal = ({ open, folderId, onClose, onSaved }: FolderShareModalProps) => {
    const [loading, setLoading] = useState(false);
    const [saving, setSaving] = useState(false);
    const [myAccess, setMyAccess] = useState<MyAccessDTO>();
    const [link, setLink] = useState<LinkSettingsDTO>();
    const [initial, setInitial] = useState<Draft>();
    const [draft, setDraft] = useState<Draft>();
    const [reloadKey, setReloadKey] = useState(0);
    // link vua luu, khac rong thi hien modal lay link thay cho modal chia se
    const [ready, setReady] = useState<{ viewUrl?: string; proofUrl?: string }>();
    // da co phan nao luu thanh cong (ke ca khi luu do dang) de trang cha tai lai khi dong
    const savedAny = useRef(false);

    useEffect(() => {
        if (!open) return;
        let cancelled = false;
        setLoading(true);
        Promise.all([FolderControllerService.getById({ folderId }), AccessControllerService.people({ type: 'folder', id: folderId })])
            .then(([detail, peopleRes]) => {
                if (cancelled) return;
                const access = detail.data?.myAccess;
                const next = draftFrom(peopleRes.data?.link, access?.viewersCanDownload ?? true);
                setMyAccess(access);
                setLink(peopleRes.data?.link);
                setInitial(next);
                setDraft(next);
            })
            .catch(() => { if (!cancelled) uiUtils.showError(t('loadError')); })
            .finally(() => { if (!cancelled) setLoading(false); });
        return () => { cancelled = true; };
    }, [open, folderId, reloadKey]);

    const dirty = !!draft && !!initial && !sameDraft(draft, initial);
    const set = (patch: Partial<Draft>) => setDraft((d) => (d ? { ...d, ...patch } : d));

    const close = () => {
        if (savedAny.current) onSaved?.();
        savedAny.current = false;
        onClose();
    };

    const requestClose = () => {
        if (!dirty) {
            close();
            return;
        }
        Modal.confirm({
            title: t('discardTitle'),
            content: t('discardContent'),
            okText: t('discard'),
            okButtonProps: { danger: true },
            onOk: close,
        });
    };

    const changeRole = (role: LinkRole) => {
        if (!draft || !initial) return;
        // ve Xem/Nhan xet tu "Khong": o chon anh tro ve gia tri luc mo modal; giua Xem va Nhan xet giu nguyen
        set(draft.role === 'NONE' && role !== 'NONE' ? { role, proofOn: initial.proofOn } : { role });
    };

    const confirmRegenerate = (proof: boolean) =>
        Modal.confirm({
            title: t('regenerateAndRevoke'),
            content: proof ? t('regenerateProofConfirm') : t('regenerateConfirm'),
            onOk: () => set(proof ? { regenProof: true } : { regenView: true }),
        });

    const confirmRevoke = () =>
        Modal.confirm({
            title: t('revokeLink'),
            content: t('revokeConfirm'),
            okButtonProps: { danger: true },
            onOk: () => set({ anyone: false, regenView: false, regenProof: false }),
        });

    const copy = async (url: string) => {
        try {
            await navigator.clipboard.writeText(url);
            uiUtils.showSuccess(t('copied'));
        } catch {
            uiUtils.showError(t('clipboardBlocked'));
        }
    };

    const save = async () => {
        if (!draft || !initial) return;
        setSaving(true);
        const failures: string[] = [];
        let saved: typeof ready;
        const linkChanged = draft.anyone !== initial.anyone
            || (draft.anyone && (draft.role !== initial.role || draft.proofOn !== initial.proofOn
                || draft.viewExpiry !== undefined || draft.proofExpiry !== undefined || draft.regenView || draft.regenProof));
        if (linkChanged) {
            const body: LinkRequestDTO = draft.anyone
                ? {
                    enabled: true,
                    role: draft.role === 'NONE' ? '' : draft.role,
                    allowProofSelection: draft.role === 'NONE' ? true : draft.proofOn,
                    expiry: draft.viewExpiry,
                    proofExpiry: draft.proofExpiry,
                    regenerate: draft.regenView,
                    regenerateProof: draft.regenProof,
                }
                : { enabled: false };
            try {
                const { data } = await AccessControllerService.link({ id: folderId, body });
                if (body.enabled) {
                    saved = {
                        viewUrl: body.role && data?.token ? `${origin}/s/${data.token}` : undefined,
                        proofUrl: body.allowProofSelection && data?.proofToken ? `${origin}/proof/${data.proofToken}` : undefined,
                    };
                }
                savedAny.current = true;
            } catch (e) {
                failures.push(`${t('saveFailedLink')}: ${errorMessage(e)}`);
            }
        }
        if (draft.viewersCanDownload !== initial.viewersCanDownload) {
            try {
                await AccessControllerService.settings({
                    type: 'folder',
                    id: folderId,
                    body: { viewersCanDownload: draft.viewersCanDownload },
                });
                savedAny.current = true;
            } catch (e) {
                failures.push(`${t('saveFailedSettings')}: ${errorMessage(e)}`);
            }
        }
        setSaving(false);
        if (failures.length > 0) {
            uiUtils.showError(failures.join('; '));
            // nap lai de giao dien khop voi phan da luu duoc; modal giu mo
            setReloadKey((k) => k + 1);
            return;
        }
        uiUtils.showSuccess(t('saved'));
        // chua dong ngay: trang cha go component khi onClose, nen modal lay link phai nam o day
        if (saved) setReady(saved);
        else close();
    };

    const can = (action: Action) => !!myAccess?.capabilities?.includes(action);
    const origin = window.location.origin;
    // link da luu thi moi sao chep duoc; thay doi chua luu lam link tuong ung khong sao chep duoc
    const savedView = !!initial?.anyone && initial.role !== 'NONE';
    const viewUrl = link?.token && !draft?.regenView ? `${origin}/s/${link.token}` : undefined;
    const viewCopyable = savedView && !!viewUrl && !!draft?.anyone && draft.role !== 'NONE';
    const proofUrl = link?.proofToken && !draft?.regenProof ? `${origin}/proof/${link.proofToken}` : undefined;
    const proofCopyable = !!initial?.anyone && (initial.role === 'NONE' || initial.proofOn) && !!proofUrl
        && !!draft?.anyone && (draft.role === 'NONE' || draft.proofOn);

    const expiryText = (draftValue: ShareTokenTime | undefined, current?: Date) => {
        if (draftValue !== undefined) return t('expiryPending', { range: t(`range.${draftValue}`) });
        return current ? t('expiresAt', { date: new Date(current).toLocaleString(LangUtil.getDateLocale()) }) : t('noExpiry');
    };

    const showView = !!draft?.anyone && draft.role !== 'NONE';
    const showProof = !!draft?.anyone && (draft.role === 'NONE' || draft.proofOn);

    if (ready) {
        const rows = [
            { title: t('viewLinkTitle'), url: ready.viewUrl, copyText: t('copyViewLink') },
            { title: t('proofLinkTitle'), url: ready.proofUrl, copyText: t('copyProofLink') },
        ];
        return (
            <Modal
                open={open}
                title={t('linkReadyTitle')}
                onCancel={close}
                width={600}
                centered
                destroyOnHidden
                footer={<Button onClick={close}>{t('close')}</Button>}
            >
                <div className="flex flex-col gap-3 pt-2">
                    {rows.map(({ title, url, copyText }) => url && (
                        <div key={title} className="flex flex-col gap-2 rounded-lg border border-border bg-card p-3">
                            <p className="m-0 text-sm font-semibold text-foreground">{title}</p>
                            <div className="flex items-center gap-2">
                                <span className="min-w-0 flex-1 truncate text-xs text-muted-foreground">{url}</span>
                                <Button type="primary" icon={<CopyOutlined />} onClick={() => void copy(url)}>{copyText}</Button>
                            </div>
                        </div>
                    ))}
                </div>
            </Modal>
        );
    }

    return (
        <Modal
            open={open}
            title={t('titleFolder')}
            onCancel={requestClose}
            width={600}
            centered
            destroyOnHidden
            footer={[
                <Button key="close" onClick={requestClose} disabled={saving}>{t('close')}</Button>,
                <Button key="save" type="primary" onClick={() => void save()} loading={saving} disabled={!dirty}>{t('save')}</Button>,
            ]}
        >
            <Spin spinning={loading}>
                {draft && (
                    <div className="flex max-h-[calc(80vh-9rem)] flex-col gap-5 overflow-y-auto pr-1 pt-2">
                        <section className="flex flex-col gap-3 rounded-xl border border-border p-4">
                            <p className="m-0 text-xs font-semibold uppercase tracking-wide text-muted-foreground">{t('generalAccess')}</p>
                            <div className="flex flex-wrap items-center gap-2">
                                {draft.anyone ? <GlobalOutlined className="text-primary" /> : <LockOutlined className="text-muted-foreground" />}
                                <Select
                                    value={draft.anyone ? 'anyone' : 'restricted'}
                                    onChange={(v: string) => set({ anyone: v === 'anyone', regenView: false, regenProof: false })}
                                    options={[
                                        { value: 'restricted', label: t('restricted') },
                                        { value: 'anyone', label: t('anyoneWithLink') },
                                    ]}
                                    className="min-w-48"
                                    aria-label={t('generalAccess')}
                                    disabled={saving}
                                />
                                {draft.anyone && (
                                    <Select
                                        value={draft.role}
                                        onChange={changeRole}
                                        options={(['VIEWER', 'COMMENTER', 'NONE'] as LinkRole[]).map((r) => ({ value: r, label: roleLabel(r) }))}
                                        className="min-w-44"
                                        aria-label={t('linkRole')}
                                        disabled={saving}
                                    />
                                )}
                            </div>

                            {draft.anyone && (
                                <Tooltip title={draft.role === 'NONE' ? t('proofLockedHint') : undefined}>
                                    <span className="w-fit">
                                        <Checkbox
                                            checked={draft.role === 'NONE' ? true : draft.proofOn}
                                            disabled={saving || draft.role === 'NONE'}
                                            onChange={(e) => set({ proofOn: e.target.checked })}
                                        >
                                            {t('allowProofSelection')}
                                        </Checkbox>
                                    </span>
                                </Tooltip>
                            )}

                            {showView && (
                                <div className="flex flex-col gap-2 rounded-lg border border-border bg-card p-3">
                                    <p className="m-0 text-sm font-semibold text-foreground">{t('viewLinkTitle')}</p>
                                    <div className="flex items-center gap-2">
                                        <span className="min-w-0 flex-1 truncate text-xs text-muted-foreground">
                                            {viewUrl ?? t('linkAfterSave')}
                                        </span>
                                        <Button icon={<CopyOutlined />} disabled={!viewCopyable} onClick={() => viewUrl && void copy(viewUrl)}>
                                            {t('copyViewLink')}
                                        </Button>
                                    </div>
                                    <div className="flex flex-wrap items-center gap-3">
                                        <Select
                                            placeholder={t('expiry')}
                                            value={null}
                                            onChange={(v: ShareTokenTime) => set({ viewExpiry: v })}
                                            options={RANGES.map((r) => ({ value: r, label: t(`range.${r}`) }))}
                                            className="min-w-40"
                                            aria-label={t('expiry')}
                                            disabled={saving}
                                        />
                                        <span className="text-xs text-muted-foreground">{expiryText(draft.viewExpiry, link?.expiresAt)}</span>
                                    </div>
                                    <div className="flex flex-wrap gap-2">
                                        <Button danger disabled={saving || draft.regenView} onClick={() => confirmRegenerate(false)}>
                                            {t('regenerateAndRevoke')}
                                        </Button>
                                        <Button danger type="text" disabled={saving} onClick={confirmRevoke}>
                                            {t('revokeLink')}
                                        </Button>
                                    </div>
                                </div>
                            )}

                            {showProof && (
                                <div className="flex flex-col gap-2 rounded-lg border border-border bg-card p-3">
                                    <p className="m-0 text-sm font-semibold text-foreground">{t('proofLinkTitle')}</p>
                                    <div className="flex items-center gap-2">
                                        <span className="min-w-0 flex-1 truncate text-xs text-muted-foreground">
                                            {proofUrl ?? t('linkAfterSave')}
                                        </span>
                                        <Button icon={<CopyOutlined />} disabled={!proofCopyable} onClick={() => proofUrl && void copy(proofUrl)}>
                                            {t('copyProofLink')}
                                        </Button>
                                    </div>
                                    <div className="flex flex-wrap items-center gap-3">
                                        <Select
                                            placeholder={t('expiry')}
                                            value={null}
                                            onChange={(v: ShareTokenTime) => set({ proofExpiry: v })}
                                            options={RANGES.map((r) => ({ value: r, label: t(`range.${r}`) }))}
                                            className="min-w-40"
                                            aria-label={t('expiry')}
                                            disabled={saving}
                                        />
                                        <span className="text-xs text-muted-foreground">{expiryText(draft.proofExpiry, link?.proofExpiresAt)}</span>
                                    </div>
                                    <div className="flex flex-wrap gap-2">
                                        <Button danger disabled={saving || draft.regenProof} onClick={() => confirmRegenerate(true)}>
                                            {t('regenerateAndRevoke')}
                                        </Button>
                                    </div>
                                </div>
                            )}
                        </section>

                        {can(Action.MANAGE_SETTINGS) && (
                            <section className="flex flex-wrap items-center justify-between gap-3 border-t border-border pt-4">
                                <span className="text-sm text-foreground">{t('downloadQuestion')}</span>
                                <Select
                                    value={draft.viewersCanDownload ? 'yes' : 'no'}
                                    onChange={(v: string) => set({ viewersCanDownload: v === 'yes' })}
                                    options={[
                                        { value: 'yes', label: t('yes') },
                                        { value: 'no', label: t('no') },
                                    ]}
                                    className="min-w-36"
                                    aria-label={t('downloadQuestion')}
                                    disabled={saving}
                                />
                            </section>
                        )}
                    </div>
                )}
            </Spin>
        </Modal>
    );
};

export default FolderShareModal;
