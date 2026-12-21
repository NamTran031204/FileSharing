import {canPickFolder, isCoarsePointer, useLayoutMode} from '../utils/responsive.util';
import {collectFromFileList} from '../utils/collectUploadEntries';
import ActionDropdown from '../components/core/common/ActionDropdown.tsx';
import {
    CloudUploadOutlined,
    CopyOutlined,
    FolderAddOutlined,
    FolderOpenOutlined,
    GlobalOutlined,
    SafetyOutlined,
    ShareAltOutlined,
    UserOutlined,
    MenuOutlined,
    InfoCircleOutlined,
    CameraOutlined,
    PlusOutlined,
} from '@ant-design/icons';
import {Alert, Button, Modal, Select, Tag, Drawer} from 'antd';
import { observer } from 'mobx-react-lite';
import { useEffect, useMemo, useRef, useState } from 'react';
import { useNavigate, useParams, useSearchParams } from 'react-router-dom';
import {
    Action,
    ProcessingStatus,
    ProjectStatus,
    type FolderDetailDTO,
    type FolderDownloadCheckDTO,
    type FolderEntity,
    type FolderListItemDTO,
    type PeopleResponseDTO,
    type ProjectDetailDTO,
    type ProjectMemberDTO,
    type AssetSummaryDto,
    type FolderTreeItemDTO,
} from '../api/api/index.defs';
import { type ActionDropdownItem } from '../components/core/common/ActionDropdown.tsx';
import { type AssetType } from '../components/assets/AssetCard.tsx';
import FolderTreePanel, { type FolderTreeNode } from '../components/folder/FolderTreePanel.tsx';
import FolderAssetCommonCrudPage from '../components/core/crud/FolderAssetCommonCrudPage';
import UploadDropzone from '../components/upload/UploadDropzone.tsx';
import CreateFolderModal from '../components/folder/CreateFolderModal.tsx';
import type { UploadEntries } from '../utils/collectUploadEntries';
import ContextActionBar from '../components/core/layout/ContextActionBar.tsx';
import FolderInsightPanel, {
    type InsightProcessingItem,
    type InsightSummaryItem,
} from '../components/folder/FolderInsightPanel.tsx';
import ProjectMemberAvatars from '../components/folder/ProjectMemberAvatars.tsx';
import uiUtils from '../utils/uiUtils.tsx';
import { useStore } from '../store';
import { FolderControllerService } from '../api/api/FolderControllerService';
import { ProjectControllerService } from '../api/api/ProjectControllerService';
import { AccessControllerService } from '../api/api/AccessControllerService';
import { useProjectActions } from '../components/project/useProjectActions.tsx';
import AccessManageModal from '../components/share/AccessManageModal.tsx';
import FolderShareModal from '../components/share/FolderShareModal.tsx';
import ProofSelectionsDrawer from '../components/proof/ProofSelectionsDrawer.tsx';
import i18n from '../i18n';
import { API_BASE } from '../api/baseApi';
import FolderDownloadPreviewModal from '../components/folder/FolderDownloadPreviewModal.tsx';
import { useFolderTransfer } from '../hooks/useFolderTransfer';
import { formatBytes } from '../service/folderDownloadTree.util';

const resolveAssetType = (mimeType?: string): AssetType => {
    if (!mimeType) return 'doc';
    if (mimeType.startsWith('video/')) return 'video';
    if (mimeType === 'image/svg+xml') return 'svg';
    if (mimeType.startsWith('image/')) return 'image';
    return 'doc';
};

const formatDuration = (ms?: number): string | undefined => {
    if (!ms) return undefined;
    const totalSeconds = Math.floor(ms / 1000);
    const minutes = Math.floor(totalSeconds / 60);
    const seconds = totalSeconds % 60;
    return `${minutes}:${String(seconds).padStart(2, '0')}`;
};

/** Segmented "Images" gom cả ảnh raster lẫn SVG, khác với resolveAssetType tách riêng 'svg'. */
const matchesTypeFilter = (mimeType: string | undefined, filter: string): boolean => {
    if (filter === 'all') return true;
    const type = resolveAssetType(mimeType);
    if (filter === 'image') return type === 'image' || type === 'svg';
    return type === filter;
};

// khach khong goi duoc members cua project, gom nguoi tu people cua folder (moi nguoi 1 dong)
const peopleToMembers = (people?: PeopleResponseDTO): ProjectMemberDTO[] => {
    const seen = new Set<string>();
    return [...(people?.inherited ?? []), ...(people?.direct ?? []), ...(people?.viaLink ?? [])]
        .filter((p) => !!p.userId && !seen.has(p.userId) && !!seen.add(p.userId))
        .map((p) => ({
            userId: p.userId,
            name: p.publicUserName,
            username: p.email,
            role: p.role
        }));
};

const buildTreeNodes = (items: FolderTreeItemDTO[], projectName: string): FolderTreeNode[] => {
    const nodeMap = new Map<string, FolderTreeNode>();
    const roots: FolderTreeNode[] = [];

    items.forEach((item) => {
        if (!item.folderId) return;
        nodeMap.set(item.folderId, {
            id: item.folderId,
            name: item.folderName ?? '—',
            children: [],
        });
    });

    items.forEach((item) => {
        if (!item.folderId) return;
        const node = nodeMap.get(item.folderId);
        if (!node) return;
        if (item.parentFolderId && nodeMap.has(item.parentFolderId)) {
            nodeMap.get(item.parentFolderId)?.children?.push(node);
            return;
        }
        roots.push(node);
    });

    return [{ id: 'root', name: projectName, children: roots }];
};

const FolderAssetPage = observer(function FolderAssetPage() {
    const { projectId } = useParams<{ projectId: string }>();
    const [searchParams] = useSearchParams();
    const navigate = useNavigate();
    const { folderStore, sessionStore, uploadManagerStore } = useStore();

    const currentFolderId = searchParams.get('folderId') ?? undefined;
    const [treeCollapsed, setTreeCollapsed] = useState(false);
    const [showAdvancedSearch, setShowAdvancedSearch] = useState(false);
    const [searchQuery, setSearchQuery] = useState('');
    const [filterUser, setFilterUser] = useState<string>('all');
    const [filterStatus, setFilterStatus] = useState<string>('all');
    const [typeFilter, setTypeFilter] = useState<string>('all');
    const [insightCollapsed, setInsightCollapsed] = useState(true);
    // man hep: cay thu muc va tom tat la drawer, chi doi phan hien thi
    const layoutMode = useLayoutMode();
    const treeInDrawer = layoutMode === 'phone' || layoutMode === 'tabletPortrait';
    const [treeOpen, setTreeOpen] = useState(false);
    const [insightOpen, setInsightOpen] = useState(false);
    const cameraInputRef = useRef<HTMLInputElement>(null);
    // manage: quan ly thanh vien/quyen (project hoac folder); share: link va quyen tai cua folder
    const [accessModal, setAccessModal] = useState<{ kind: 'manage'; type: 'project' | 'folder'; id: string } | { kind: 'share'; id: string } | null>(null);
    const [proofSelectionsOpen, setProofSelectionsOpen] = useState(false);
    // folder hien tai de lay myAccess (folderStore.folders chi chua folder con)
    const [currentFolder, setCurrentFolder] = useState<FolderDetailDTO | null>(null);
    // project co myAccess; khach chi co grant folder nhan ban rut gon (khong co ownerId/collaborators)
    const [project, setProject] = useState<ProjectDetailDTO | null>(null);
    const [refreshKey, setRefreshKey] = useState(0);

    // ten that tu API; store chi la tam (rong sau khi tai lai trang), khong bao gio hien id
    const loadedName = project?.projectId === projectId ? project?.projectName : undefined;
    const storedName = sessionStore.currentProject?.projectId === projectId ? sessionStore.currentProjectName : '';
    const projectName = loadedName || storedName || i18n.t('layout:folderAssetPage.project');

    useEffect(() => {
        if (loadedName) sessionStore.setCurrentProject({ projectId, projectName: loadedName });
    }, [projectId, loadedName, sessionStore]);

    useEffect(() => {
        if (!projectId) return;
        ProjectControllerService.getById({ projectId })
            .then((res) => setProject(res.data ?? null))
            .catch(() => setProject(null));
    }, [projectId, refreshKey]);

    useEffect(() => {
        if (!currentFolderId) {
            setCurrentFolder(null);
            return;
        }
        let cancelled = false;
        FolderControllerService.getById({ folderId: currentFolderId })
            .then((res) => { if (!cancelled) setCurrentFolder(res.data ?? null); })
            .catch(() => { if (!cancelled) setCurrentFolder(null); });
        return () => { cancelled = true; };
    }, [currentFolderId, refreshKey]);

    // quyen o vi tri dang mo: goc project dung myAccess cua project, trong folder dung myAccess cua folder
    const projectLoaded = !!project && project.projectId === projectId;
    const folderLoaded = !!currentFolder && currentFolder.folderId === currentFolderId;
    const currentAccess = currentFolderId
        ? (folderLoaded ? currentFolder?.myAccess : undefined)
        : (projectLoaded ? project?.myAccess : undefined);

    useEffect(() => {
        folderStore.setMyAccess(currentAccess ?? null);
    }, [currentAccess, folderStore]);

    // thanh vien cho action bar + folder summary. Chi thanh vien (co ownRole o project) goi members;
    // khach co VIEW_PEOPLE o folder thi lay people cua folder; con lai de trong
    const isProjectMember = projectLoaded && !!project?.myAccess?.ownRole;
    const peopleFolderId = !isProjectMember && folderLoaded
        && currentFolder?.myAccess?.capabilities?.includes(Action.VIEW_PEOPLE) ? currentFolderId : undefined;
    const [members, setMembers] = useState<ProjectMemberDTO[]>([]);
    const [membersLoading, setMembersLoading] = useState(false);
    const [membersError, setMembersError] = useState(false);

    useEffect(() => {
        if (!projectId || !projectLoaded) return;
        if (!isProjectMember && !peopleFolderId) {
            setMembers([]);
            setMembersError(false);
            return;
        }
        let cancelled = false;
        setMembersLoading(true);
        setMembersError(false);
        const load = isProjectMember
            ? ProjectControllerService.members({ projectId }).then((res) => res.data ?? [])
            : AccessControllerService.people({ type: 'folder', id: peopleFolderId ?? '' }).then((res) => peopleToMembers(res.data));
        load
            .then((list) => { if (!cancelled) setMembers(list); })
            .catch(() => { if (!cancelled) { setMembers([]); setMembersError(true); } })
            .finally(() => { if (!cancelled) setMembersLoading(false); });
        return () => { cancelled = true; };
    }, [projectId, projectLoaded, isProjectMember, peopleFolderId, refreshKey]);

    const searchSkipRef = useRef(false);
    // chan bam Tai lap khi dang kiem tra hoac dang mo hop xac nhan
    const downloadBusyRef = useRef(false);
    const [downloadPreview, setDownloadPreview] = useState<FolderDownloadCheckDTO | null>(null);

    useEffect(() => {
        if (!projectId) return;
        void folderStore.fetchTree(projectId);
    }, [projectId, folderStore]);

    useEffect(() => {
        if (!projectId) return;
        if (sessionStore.currentProject?.projectId !== projectId) sessionStore.setCurrentProject({ projectId });
        sessionStore.setCurrentFolder(
            currentFolderId
                ? ({ folderId: currentFolderId } as FolderEntity)
                : undefined
        );
        if (searchQuery) searchSkipRef.current = true;
        setSearchQuery('');
        folderStore.setKeyword('');
        folderStore.setPage(1);
        void folderStore.fetchFolders(projectId, currentFolderId);
        void folderStore.fetchAssetsPage(projectId, currentFolderId);

        if (currentFolderId) {
            folderStore.subscribeToFolderSSE(currentFolderId);
        } else {
            folderStore.unsubscribeFromFolderSSE();
        }

        return () => {
            folderStore.unsubscribeFromFolderSSE();
        };
    }, [projectId, currentFolderId, folderStore, sessionStore]); // eslint-disable-line react-hooks/exhaustive-deps

    useEffect(() => {
        if (searchSkipRef.current) {
            searchSkipRef.current = false;
            return;
        }
        if (!projectId) return;
        const timer = setTimeout(() => {
            folderStore.setKeyword(searchQuery);
            folderStore.setPage(1);
            void folderStore.fetchFolders(projectId, currentFolderId);
            void folderStore.fetchAssetsPage(projectId, currentFolderId);
        }, 400);
        return () => clearTimeout(timer);
    }, [searchQuery]); // eslint-disable-line react-hooks/exhaustive-deps

    const handleAssetClick = (summary: AssetSummaryDto) => {
        const assetId = summary.asset?.assetId;
        if (!assetId) return;
        const mimeType = summary.latestVersion?.mimeType ?? '';
        if (mimeType.startsWith('video/')) {
            navigate(`/review/video?assetId=${assetId}`);
        } else if (mimeType.startsWith('image/')) {
            navigate(`/review/image-v2?assetId=${assetId}`);
        }
    };

    const handleFolderClick = (folder: FolderListItemDTO) => {
        if (!folder.folderId || !projectId) return;
        navigate(`/projects/${projectId}?folderId=${folder.folderId}`);
    };

    const handleBreadcrumbFolderClick = (folderId: string) => {
        if (!projectId) return;
        navigate(`/projects/${projectId}?folderId=${folderId}`);
    };

    const handleGoToRoot = () => {
        if (!projectId) return;
        navigate(`/projects/${projectId}`);
    };

    const handleTreeSelect = (id: string | number) => {
        if (id === 'root') {
            handleGoToRoot();
            return;
        }
        if (!projectId) return;
        navigate(`/projects/${projectId}?folderId=${id}`);
    };

    const handleRefresh = () => {
        if (!projectId) return;
        void folderStore.fetchFolders(projectId, currentFolderId);
        void folderStore.fetchAssetsPage(projectId, currentFolderId);
    };

    const handleBackToParent = () => {
        const parentFolderId = breadcrumbFolders.at(-1)?.parentFolderId;
        if (parentFolderId) {
            handleBreadcrumbFolderClick(parentFolderId);
            return;
        }
        handleGoToRoot();
    };

    const handleCopyLink = async () => {
        try {
            await navigator.clipboard.writeText(window.location.href);
            uiUtils.showSuccess(i18n.t('layout:folderAssetPage.daSaoChepLinkFolder'));
        } catch {
            uiUtils.showError(i18n.t('layout:folderAssetPage.trinhDuyetChanClipboardHay'));
        }
    };

    const handleAccessChanged = () => {
        if (!projectId) return;
        void folderStore.fetchTree(projectId);
        void folderStore.fetchFolders(projectId, currentFolderId);
        setRefreshKey((k) => k + 1);
    };

    const projectActions = useProjectActions({
        project,
        onChanged: handleAccessChanged,
        onLeft: () => navigate('/projects'),
        onTrashed: () => navigate('/projects'),
    });

    const handleMutationSuccess = () => {
        if (!projectId) return;
        void folderStore.fetchFolders(projectId, currentFolderId);
        void folderStore.fetchAssetsPage(projectId, currentFolderId);
        void folderStore.fetchTree(projectId);
    };

    const handleUploadPicked = (entries: UploadEntries) => {
        if (!projectId) return;
        uploadManagerStore.enqueue(entries, { projectId, parentFolderId: currentFolderId });
        folderStore.closeModal();
    };

    // upload chạy nền: mỗi đợt xong thì làm mới folder đang mở
    const finishedCount = uploadManagerStore.finishedCount;
    const seenFinishedCount = useRef(finishedCount);
    useEffect(() => {
        if (seenFinishedCount.current === finishedCount) return;
        seenFinishedCount.current = finishedCount;
        handleMutationSuccess();
    });

    const breadcrumbFolders = useMemo((): FolderTreeItemDTO[] => {
        if (!currentFolderId) return [];
        const map = new Map(folderStore.treeItems.map((i) => [i.folderId!, i]));
        const current = map.get(currentFolderId);
        if (!current) return [];
        const ancestors = (current.ancestorIds ?? [])
            .map((id) => map.get(id))
            .filter((item): item is FolderTreeItemDTO => item !== undefined);
        return [...ancestors, current];
    }, [folderStore.treeItems, currentFolderId]);

    const treeData = useMemo(
        () => buildTreeNodes(folderStore.treeItems, projectName),
        [folderStore.treeItems, projectName]
    );

    const isLoading = folderStore.isFolderLoading || folderStore.isLoading;

    const currentFolderName = breadcrumbFolders.at(-1)?.folderName ?? projectName;

    const pathLabel = [i18n.t('layout:folderAssetPage.projects'), projectName, ...breadcrumbFolders.slice(0, -1).map((f) => f.folderName ?? '—')].join(
        ' / '
    );

    const visibleAssets = useMemo(
        () => folderStore.assets.filter((summary) => matchesTypeFilter(summary.latestVersion?.mimeType, typeFilter)),
        [folderStore.assets, typeFilter]
    );

    const totalBytes = useMemo(
        () => folderStore.assets.reduce((sum, summary) => sum + (summary.latestVersion?.fileSize ?? 0), 0),
        [folderStore.assets]
    );

    const processingItems = useMemo<InsightProcessingItem[]>(
        () =>
            folderStore.assets
                .filter((summary) => {
                    const status = summary.latestVersion?.processingStatus;
                    return status === ProcessingStatus.PENDING || status === ProcessingStatus.PROCESSING;
                })
                .map((summary, index) => ({
                    key: summary.asset?.assetId ?? `processing-${index}`,
                    name: summary.asset?.assetName ?? summary.latestVersion?.fileName ?? '—',
                    status: summary.latestVersion?.processingStatus ?? ProcessingStatus.PENDING,
                })),
        [folderStore.assets]
    );

    const summaryItems: InsightSummaryItem[] = [
        { label: i18n.t('layout:folderAssetPage.folders'), value: folderStore.folders.length },
        { label: i18n.t('layout:folderAssetPage.files'), value: folderStore.assets.length },
        { label: i18n.t('layout:folderAssetPage.totalSize'), value: formatBytes(totalBytes) },
        { label: i18n.t('layout:folderAssetPage.processing'), value: processingItems.length },
    ];

    const transfer = useFolderTransfer({
        projectId,
        projectName,
        currentFolderId,
        folders: folderStore.folders,
        assets: visibleAssets,
        crumbs: [
            { id: null, name: projectName },
            ...breadcrumbFolders.map((f) => ({ id: f.folderId ?? null, name: f.folderName ?? '—' })),
        ],
        onOpenFolder: (id) => (id ? handleBreadcrumbFolderClick(id) : handleGoToRoot()),
        onOpenAsset: handleAssetClick,
        onChanged: handleMutationSuccess,
    });

    // badge: globe khi folder hoac to tien co link, nguoi khi folder co grant truc tiep
    const chainHasLink = breadcrumbFolders.some((f) => f.hasLink);
    const accessBadges = currentFolderId ? (
        <>
            {chainHasLink && (
                <Tag icon={<GlobalOutlined />} className="m-0 rounded-md border-0 font-semibold">
                    {i18n.t('access:badge.link')}
                </Tag>
            )}
            {breadcrumbFolders.at(-1)?.hasDirectGrants && (
                <Tag icon={<UserOutlined />} className="m-0 rounded-md border-0 font-semibold">
                    {i18n.t('access:badge.direct')}
                </Tag>
            )}
        </>
    ) : null;

    const openShare = () => {
        if (!projectId) return;
        // trong folder: modal Chia se (link) can MANAGE_ACCESS; o goc project khong co link nen mo quan ly thanh vien
        if (!folderStore.can(currentFolderId ? Action.MANAGE_ACCESS : Action.VIEW_PEOPLE)) {
            uiUtils.showInfor(i18n.t('access:shareModal.noPermission'));
            return;
        }
        setAccessModal(currentFolderId
            ? { kind: 'share', id: currentFolderId }
            : { kind: 'manage', type: 'project', id: projectId });
    };

    // tai ca folder (hoac ca project o goc) dang zip: kiem truoc qua API roi de trinh duyet tu tai, khong giu zip trong RAM
    const confirmDownload = () => {
        if (!projectId) return;
        const query = new URLSearchParams({ projectId });
        if (currentFolderId) query.set('folderId', currentFolderId);
        const link = document.createElement('a');
        link.href = `${API_BASE}/folder/download-zip?${query.toString()}`;
        link.target = '_blank';
        link.rel = 'noopener';
        document.body.appendChild(link);
        link.click();
        document.body.removeChild(link);
        setDownloadPreview(null);
    };

    const handleDownload = async () => {
        if (!projectId || downloadBusyRef.current) return;
        if (!folderStore.can(Action.DOWNLOAD)) {
            uiUtils.showInfor(i18n.t('layout:folderAssetPage.downloadNoPermission'));
            return;
        }
        downloadBusyRef.current = true;
        let confirmOpened = false;
        try {
            const res = await FolderControllerService.check({ body: { projectId, folderId: currentFolderId } });
            const info = res?.data;
            if (!res?.isSuccessful || !info) {
                throw new Error(res?.message ?? i18n.t('layout:folderAssetPage.downloadFailed'));
            }
            if (!info.fileCount) {
                uiUtils.showInfor(i18n.t('layout:folderAssetPage.downloadEmpty'));
                return;
            }
            setDownloadPreview(info);
            confirmOpened = true;
        } catch (error) {
            uiUtils.showError(error instanceof Error ? error.message : i18n.t('layout:folderAssetPage.downloadFailed'));
        } finally {
            if (!confirmOpened) downloadBusyRef.current = false;
        }
    };

    const downloadPreviewModal = (
        <FolderDownloadPreviewModal
            open={downloadPreview !== null}
            info={downloadPreview}
            onOk={confirmDownload}
            onCancel={() => setDownloadPreview(null)}
            afterClose={() => {
                downloadBusyRef.current = false;
            }}
        />
    );

    const contextBar = (
        <ContextActionBar
            title={currentFolderName}
            pathLabel={pathLabel}
            // danh sach thanh vien that se do tu ProjectControllerService.members — xem note "right" ben duoi
            participants={[]}
            onBack={currentFolderId ? handleBackToParent : undefined}
            onShare={openShare}
            onTranslate={() => uiUtils.showInfor(i18n.t('layout:folderAssetPage.dichTenFileVaBinh'))}
            onDownload={() => void handleDownload()}
            onCopyLink={handleCopyLink}
            onRefresh={handleRefresh}
            refreshLoading={isLoading}
            moreItems={[
                transfer.pasteMenuItem,
                {
                    key: 'move',
                    label: i18n.t('layout:folderAssetPage.moveTo'),
                    disabled: !currentFolderId || !folderStore.can(Action.EDIT),
                    onClick: () => {
                        if (currentFolderId) transfer.openDialog('move', [{ type: 'FOLDER', id: currentFolderId }]);
                    },
                },
                {
                    key: 'rename',
                    label: i18n.t('layout:folderAssetPage.rename'),
                    disabled: !currentFolderId || !folderStore.can(Action.EDIT),
                    onClick: () => {
                        if (!currentFolderId) return;
                        folderStore.openEditFolderModal(currentFolderId);
                    },
                },
                ...(currentFolderId && folderStore.can(Action.VIEW_PEOPLE)
                    ? [{
                        key: 'manageAccess',
                        label: i18n.t('layout:folderAssetPage.quanLyQuyenTruyCap'),
                        onClick: () => setAccessModal({ kind: 'manage', type: 'folder', id: currentFolderId }),
                    }]
                    : []),
                ...(currentFolderId && folderStore.can(Action.MANAGE_ACCESS)
                    ? [{
                        key: 'share',
                        label: i18n.t('layout:folderAssetPage.chiaSeFolder'),
                        onClick: () => setAccessModal({ kind: 'share', id: currentFolderId }),
                    }]
                    : []),
                { type: 'divider' },
                {
                    key: 'archive',
                    label: i18n.t('layout:folderAssetPage.archive'),
                    danger: true,
                    onClick: () => uiUtils.showInfor(i18n.t('layout:folderAssetPage.luuTruFolderChuaNoi')),
                },
                ...(projectActions.items?.length ? [{ type: 'divider' as const }, ...projectActions.items] : []),
            ]}
            right={
                <>
                    {accessBadges}
                    {currentFolderId && folderStore.can(Action.VIEW_PROOF_SELECTIONS) && (
                        <Button onClick={() => setProofSelectionsOpen(true)}>
                            {i18n.t('layout:folderAssetPage.luaChonCuaKhach')}
                        </Button>
                    )}
                    <ProjectMemberAvatars
                        members={members}
                        loading={membersLoading}
                        error={membersError}
                        variant="stack"
                    />
                    {currentFolderId && (
                        <Tag color="purple" className="m-0 rounded-md border-0 font-semibold">
                            {i18n.t('layout:folderAssetPage.liveStatus')}
                        </Tag>
                    )}
                </>
            }
        />
    );

    // permission la ten capability; quyen o folder con khong thap hon vi tri dang mo (ke thua chi cong)
    const folderActions: ActionDropdownItem<FolderListItemDTO>[] = [
        {
            title: 'manageAccess',
            titleCustom: i18n.t('layout:folderAssetPage.quanLyQuyenTruyCap'),
            icon: <SafetyOutlined className="text-base" />,
            permission: Action.VIEW_PEOPLE,
            onClick: (record?: FolderListItemDTO) => {
                if (record?.folderId) setAccessModal({ kind: 'manage', type: 'folder', id: record.folderId });
            },
        },
        {
            title: 'share',
            titleCustom: i18n.t('layout:folderAssetPage.chiaSeFolder'),
            icon: <ShareAltOutlined className="text-base" />,
            permission: Action.MANAGE_ACCESS,
            onClick: (record?: FolderListItemDTO) => {
                if (record?.folderId) setAccessModal({ kind: 'share', id: record.folderId });
            },
        },
        {
            title: 'moveTo',
            titleCustom: i18n.t('layout:transfer.moveTo'),
            icon: <FolderOpenOutlined className="text-base" />,
            permission: Action.EDIT,
            onClick: (record) => {
                if (record?.folderId) transfer.openDialog('move', [{ type: 'FOLDER', id: record.folderId }]);
            },
        },
        {
            title: 'copyTo',
            titleCustom: i18n.t('layout:transfer.copyTo'),
            icon: <CopyOutlined className="text-base" />,
            permission: Action.DOWNLOAD,
            onClick: (record) => {
                if (record?.folderId) transfer.openDialog('copy', [{ type: 'FOLDER', id: record.folderId }]);
            },
        },
        {
            title: 'edit',
            titleCustom: i18n.t('layout:folderAssetPage.sua'),
            permission: Action.EDIT,
            onClick: (record) => {
                if (!record?.folderId) return;
                folderStore.openEditFolderModal(record.folderId);
            },
        },
        {
            title: 'remove',
            titleCustom: i18n.t('layout:folderAssetPage.xoa'),
            permission: Action.TRASH,
            isDanger: true,
            onClick: (record) => {
                if (record?.folderId) transfer.confirmTrash([{ type: 'FOLDER', id: record.folderId }]);
            },
        },
    ];

    const assetActions: ActionDropdownItem<AssetSummaryDto>[] = [
        {
            title: 'moveTo',
            titleCustom: i18n.t('layout:transfer.moveTo'),
            icon: <FolderOpenOutlined className="text-base" />,
            permission: Action.EDIT,
            disableIf: (record) => transfer.isBusy(record.asset?.assetId),
            onClick: (record) => {
                const id = record?.asset?.assetId;
                if (id) transfer.openDialog('move', [{ type: 'ASSET', id }]);
            },
        },
        {
            title: 'copyTo',
            titleCustom: i18n.t('layout:transfer.copyTo'),
            icon: <CopyOutlined className="text-base" />,
            permission: Action.DOWNLOAD,
            disableIf: (record) => transfer.isBusy(record.asset?.assetId),
            onClick: (record) => {
                const id = record?.asset?.assetId;
                if (id) transfer.openDialog('copy', [{ type: 'ASSET', id }]);
            },
        },
        {
            title: 'edit',
            titleCustom: i18n.t('layout:folderAssetPage.sua'),
            permission: Action.EDIT,
            onClick: (record) => {
                const assetId = record?.asset?.assetId;
                if (!assetId) return;
                folderStore.openEditAssetModal(assetId);
            },
        },
        {
            title: 'remove',
            titleCustom: i18n.t('layout:folderAssetPage.xoa'),
            permission: Action.TRASH,
            isDanger: true,
            onClick: (record) => {
                const assetId = record?.asset?.assetId;
                if (assetId) transfer.confirmTrash([{ type: 'ASSET', id: assetId }]);
            },
        },
    ];

    const newActions: ActionDropdownItem<unknown>[] = [
        {
            title: 'newFolder',
            permission: Action.UPLOAD,
            titleCustom: i18n.t('layout:folderAssetPage.newFolder'),
            icon: <FolderAddOutlined className="text-base text-primary" />,
            onClick: () => folderStore.openCreateFolderModal(),
        },
        ...(isCoarsePointer() ? [{
            title: 'capture',
            permission: Action.UPLOAD,
            titleCustom: i18n.t('layout:folderAssetPage.capture'),
            icon: <CameraOutlined className="text-base text-primary" />,
            onClick: () => cameraInputRef.current?.click(),
        }] : []),
        {
            title: 'uploadFile',
            permission: Action.UPLOAD,
            titleCustom: i18n.t('layout:folderAssetPage.uploadFile'),
            icon: <CloudUploadOutlined className="text-base text-primary" />,
            onClick: () => folderStore.openUploadAssetModal(),
        },
        // iOS va mot so trinh duyet di dong khong chon duoc folder
        ...(canPickFolder() ? [
            {
                title: 'uploadFolder',
                permission: Action.UPLOAD,
                titleCustom: i18n.t('layout:folderAssetPage.uploadFolder'),
                icon: <FolderOpenOutlined className="text-base text-primary" />,
                onClick: () => folderStore.openUploadFolderModal(),
            },
        ] : []),
    ];

    // ActionDropdown trong FolderAssetBody khong nhan canAccess nen loc theo capability truoc khi truyen
    const allowed = <T,>(actions: ActionDropdownItem<T>[]) =>
        actions.filter((a) => !a.permission || folderStore.can(a.permission));

    const trashBanner = project?.status === ProjectStatus.ARCHIVED ? (
        <Alert
            type="warning"
            showIcon
            title={i18n.t('project:trash.banner')}
            action={
                <Button size="small" onClick={projectActions.openRestore}>
                    {i18n.t('project:trash.restore')}
                </Button>
            }
        />
    ) : null;

    const searchPanel = showAdvancedSearch ? (
        <div className="flex shrink-0 items-end gap-4 rounded-xl border border-border bg-card px-6 py-5">
            <div className="flex flex-col gap-1">
                <label className="text-[11px] font-semibold uppercase tracking-wide text-muted-foreground">
                    {i18n.t('layout:folderAssetPage.user')}
                </label>
                <Select
                    value={filterUser}
                    onChange={setFilterUser}
                    className="min-w-40"
                    options={[{ value: 'all', label: i18n.t('layout:folderAssetPage.allUsers') }]}
                />
            </div>
            <div className="flex flex-col gap-1">
                <label className="text-[11px] font-semibold uppercase tracking-wide text-muted-foreground">
                    {i18n.t('layout:folderAssetPage.status')}
                </label>
                <Select
                    value={filterStatus}
                    onChange={setFilterStatus}
                    className="min-w-40"
                    options={[
                        { value: 'all', label: i18n.t('layout:folderAssetPage.all') },
                        { value: 'private', label: i18n.t('layout:folderAssetPage.private') },
                        { value: 'public', label: i18n.t('layout:folderAssetPage.public') },
                    ]}
                />
            </div>
            <Button
                type="primary"
                onClick={handleRefresh}
            >
                {i18n.t('layout:folderAssetPage.search')}
            </Button>
        </div>
    ) : null;

    const narrowTools = layoutMode === 'desktop' ? null : (
        <div className="flex shrink-0 items-center gap-2">
            {treeInDrawer && (
                <Button size="large" icon={<MenuOutlined />} aria-label={i18n.t('folder:folderTreePanel.folderTree')} onClick={() => setTreeOpen(true)} />
            )}
            <div className="flex-1" />
            {currentFolderId && folderStore.can(Action.VIEW_PROOF_SELECTIONS) && layoutMode !== 'tabletLandscape' && (
                <Button size="large" onClick={() => setProofSelectionsOpen(true)}>
                    {i18n.t('layout:folderAssetPage.luaChonCuaKhach')}
                </Button>
            )}
            <Button size="large" icon={<InfoCircleOutlined />} aria-label={i18n.t('folder:folderInsightPanel.folderSummary')} onClick={() => setInsightOpen(true)} />
        </div>
    );

    const contentTop = narrowTools || trashBanner || searchPanel || transfer.breadcrumb || transfer.toolbar ? (
        <>
            {narrowTools}
            {trashBanner}
            {searchPanel}
            {transfer.breadcrumb}
            {transfer.toolbar}
        </>
    ) : null;

    return (
        <>
            {downloadPreviewModal}
            {transfer.overlays}
            <FolderAssetCommonCrudPage<FolderListItemDTO, AssetSummaryDto>
                sidebarCollapsed
                topBarSlot={contextBar}
                folderTreeSlot={treeInDrawer ? undefined : (
                    <FolderTreePanel
                        treeData={treeData}
                        activeId={currentFolderId ?? 'root'}
                        onSelect={handleTreeSelect}
                        collapsed={treeCollapsed}
                        onToggleCollapse={() => setTreeCollapsed((value) => !value)}
                        searchValue={searchQuery}
                        onSearchChange={setSearchQuery}
                        typeFilter={typeFilter}
                        onTypeFilterChange={setTypeFilter}
                        advancedOpen={showAdvancedSearch}
                        onToggleAdvanced={() => setShowAdvancedSearch((value) => !value)}
                        newActions={allowed(newActions)}
                        dropProps={transfer.dropProps}
                    />
                )}
                asideSlot={
                    <FolderInsightPanel
                        summaryItems={summaryItems}
                        processingItems={processingItems}
                        members={members}
                        membersLoading={membersLoading}
                        membersError={membersError}
                        collapsed={insightCollapsed}
                        onToggle={() => setInsightCollapsed((value) => !value)}
                        onManageMembers={isProjectMember && project?.myAccess?.capabilities?.includes(Action.VIEW_PEOPLE) ? projectActions.openMembers : undefined}
                    />
                }
                folders={folderStore.folders}
                assets={visibleAssets}
                isLoadingFolders={folderStore.isFolderLoading}
                isLoadingAssets={folderStore.isLoading}
                mapFolderToCard={(folder) => ({
                    name: folder.folderName ?? '—',
                    itemCount: folder.stats?.assetCount ?? 0,
                    visibilityBadge: chainHasLink || folder.hasLink || folder.hasDirectGrants ? (
                        <span className="inline-flex items-center gap-1">
                            {(chainHasLink || folder.hasLink) && (
                                <GlobalOutlined className="text-xs text-primary" aria-label={i18n.t('access:badge.link')} />
                            )}
                            {folder.hasDirectGrants && (
                                <UserOutlined className="text-xs text-muted-foreground" aria-label={i18n.t('access:badge.direct')} />
                            )}
                        </span>
                    ) : undefined,
                })}
                mapAssetToCard={(summary) => {
                    const version = summary.latestVersion;
                    return {
                        name: summary.asset?.assetName ?? version?.fileName ?? '—',
                        sizeLabel: formatBytes(version?.fileSize),
                        versionLabel: version?.versionNumber != null ? `v${version.versionNumber}` : 'v?',
                        type: resolveAssetType(version?.mimeType),
                        durationLabel: formatDuration(version?.mediaInfo?.durationMs),
                        thumbnailUrl: (version as Record<string, unknown>)?.thumbnailUrl as string | undefined,
                        processingStatus: version?.processingStatus,
                    };
                }}
                folderActions={allowed(folderActions)}
                assetActions={allowed(assetActions)}
                onFolderClick={handleFolderClick}
                onAssetClick={handleAssetClick}
                folderItem={(folder) => transfer.cardItem('FOLDER', folder.folderId ?? '')}
                assetItem={(asset) => transfer.cardItem('ASSET', asset.asset?.assetId ?? '')}
                onClearSelection={transfer.clearSelection}
                getFolderKey={(folder) => folder.folderId ?? ''}
                getAssetKey={(asset) => asset.asset?.assetId ?? ''}
                emptyFoldersText={searchQuery ? i18n.t('layout:folderAssetPage.noFoldersMatchYourSearch') : i18n.t('layout:folderAssetPage.noSubFoldersHere')}
                emptyAssetsText={
                    searchQuery || typeFilter !== 'all'
                        ? i18n.t('layout:folderAssetPage.noAssetsMatchYourSearch')
                        : i18n.t('layout:folderAssetPage.noAssetsInThisFolder')
                }
                emptyAssetsAction={folderStore.can(Action.UPLOAD) &&
                    <Button
                        type="primary"
                        icon={<CloudUploadOutlined />}
                        onClick={() => folderStore.openUploadAssetModal()}
                    >
                        {i18n.t('layout:folderAssetPage.uploadFile')}
                    </Button>
                }
                contentTop={contentTop}
            />

            {projectActions.modals}

            {treeInDrawer && (
                <>
                    <Drawer open={treeOpen} onClose={() => setTreeOpen(false)} placement="left" width={300} styles={{ body: { padding: 0 } }}>
                        <FolderTreePanel
                            treeData={treeData}
                            activeId={currentFolderId ?? 'root'}
                            onSelect={(id) => {
                                setTreeOpen(false);
                                handleTreeSelect(id);
                            }}
                            collapsed={false}
                            onToggleCollapse={() => setTreeOpen(false)}
                            searchValue={searchQuery}
                            onSearchChange={setSearchQuery}
                            typeFilter={typeFilter}
                            onTypeFilterChange={setTypeFilter}
                            advancedOpen={showAdvancedSearch}
                            onToggleAdvanced={() => {
                                setTreeOpen(false);
                                setShowAdvancedSearch((value) => !value);
                            }}
                            newActions={[]}
                        />
                    </Drawer>
                    {allowed(newActions).length > 0 && (
                        <ActionDropdown
                            actions={allowed(newActions)}
                            trigger={
                                <Button type="primary" icon={<PlusOutlined />} aria-label={i18n.t('folder:folderTreePanel.new')}
                                    className="fixed! right-4 z-30 size-14! rounded-2xl! shadow-lg bottom-6 phone:bottom-[calc(4.5rem+env(safe-area-inset-bottom))]" />
                            }
                        />
                    )}
                </>
            )}
            {layoutMode !== 'desktop' && (
                <Drawer
                    open={insightOpen}
                    onClose={() => setInsightOpen(false)}
                    placement={layoutMode === 'phone' ? 'bottom' : 'right'}
                    width={340}
                    height="70%"
                >
                    <FolderInsightPanel
                        inDrawer
                        summaryItems={summaryItems}
                        processingItems={processingItems}
                        members={members}
                        membersLoading={membersLoading}
                        membersError={membersError}
                        collapsed={false}
                        onToggle={() => setInsightOpen(false)}
                        onManageMembers={isProjectMember && project?.myAccess?.capabilities?.includes(Action.VIEW_PEOPLE) ? projectActions.openMembers : undefined}
                    />
                </Drawer>
            )}
            <input
                ref={cameraInputRef}
                type="file"
                accept="image/*,video/*"
                capture="environment"
                hidden
                onChange={(e) => {
                    if (e.target.files?.length) handleUploadPicked(collectFromFileList(e.target.files));
                    e.target.value = '';
                }}
            />

            {accessModal?.kind === 'manage' && (
                <AccessManageModal
                    open
                    type={accessModal.type}
                    id={accessModal.id}
                    onClose={() => setAccessModal(null)}
                    onChanged={handleAccessChanged}
                />
            )}
            {accessModal?.kind === 'share' && (
                <FolderShareModal
                    open
                    folderId={accessModal.id}
                    onClose={() => setAccessModal(null)}
                    onSaved={handleAccessChanged}
                />
            )}

            {currentFolderId && (
                <ProofSelectionsDrawer
                    open={proofSelectionsOpen}
                    folderId={currentFolderId}
                    onClose={() => setProofSelectionsOpen(false)}
                />
            )}

            {folderStore.isCreateFolderOpen && projectId && (
                <CreateFolderModal
                    projectId={projectId}
                    parentFolderId={currentFolderId}
                    onClose={() => folderStore.closeModal()}
                    onCreated={handleMutationSuccess}
                />
            )}

            <Modal
                open={folderStore.isUploadAssetOpen || folderStore.isUploadFolderOpen}
                onCancel={() => folderStore.closeModal()}
                footer={null}
                width={900}
                className="[&_.ant-modal-content]:bg-card"
                title={
                    <span className="text-lg font-semibold text-foreground">
                        {folderStore.isUploadFolderOpen ? i18n.t('layout:folderAssetPage.uploadFolder') : i18n.t('layout:folderAssetPage.uploadFile')}
                    </span>
                }
                destroyOnHidden
            >
                <UploadDropzone
                    mode={folderStore.isUploadFolderOpen ? 'folder' : 'files'}
                    onPicked={handleUploadPicked}
                />
            </Modal>
        </>
    );
});

export default FolderAssetPage;
