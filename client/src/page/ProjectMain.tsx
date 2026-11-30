import {
    FileSearchOutlined,
    FilterOutlined,
    PlusOutlined,
    SearchOutlined,
    SortAscendingOutlined,
} from '@ant-design/icons';
import {Button, Empty, Input, Skeleton, Space, Tabs, message} from 'antd';
import {observer} from 'mobx-react-lite';
import {useEffect, useMemo, useState} from 'react';
import {useNavigate} from 'react-router-dom';
import {ProjectControllerService} from '../api/api/ProjectControllerService';
import {type ProjectDetailDTO, type ProjectEntity, type ProjectStatus} from '../api/api/index.defs';
import {useProjectActions} from '../components/project/useProjectActions.tsx';
import CreateProjectModal, {type CreateProjectFormValues} from '../components/project/CreateProjectModal.tsx';
import ProjectActionsMenu from '../components/project/ProjectActionsMenu.tsx';
import ProjectOverviewCard, {type ProjectOverviewCardProps} from '../components/project/ProjectOverviewCard.tsx';
import CommonLayout from "../layout/CommonLayout.tsx";
import {useStore} from '../store';
import i18n from '../i18n';

const PAGE_SIZE = 24;

const formatProjectDate = (value?: Date) => {
    if (!value) {
        return '';
    }

    return new Date(value).toLocaleDateString();
};

const toCardStatus = (status?: ProjectStatus): 'ACTIVE' | 'COMPLETED' | 'ARCHIVED' => {
    if (status === 'ACTIVE' || status === 'ARCHIVED') return status;
    return 'COMPLETED';
};

const mapProjectToCard = (project: ProjectEntity): ProjectOverviewCardProps => {
    const collaborators = project.collaborators ?? [];
    const members = collaborators.slice(0, 3).map((member, index) => ({
        id: member.userId || `${project.projectId || project.projectCode || 'project'}-${index}`,
        email: member.email,
    }));

    const startDate = formatProjectDate(project.startDate);
    const endDate = formatProjectDate(project.endDate);
    const timeline = startDate && endDate ? `${startDate} - ${endDate}` : startDate || endDate || 'N/A';

    return {
        projectId: project.projectId,
        title: project.projectName || i18n.t('layout:projectMain.untitledProject'),
        code: project.projectCode || project.projectId || 'N/A',
        category: project.category,
        ownerEmail: project.ownerEmail || 'unknown@domain.local',
        description: project.description || i18n.t('layout:projectMain.noDescription'),
        status: toCardStatus(project.status),
        folderCount: project.stats?.folderCount ?? 0,
        videoCount: project.stats?.assetCount ?? 0,
        revisionCount: project.stats?.totalVersions ?? 0,
        pendingCount: project.stats?.pendingReviews ?? 0,
        timeline,
        updatedAt: formatProjectDate(project.updatedAt) || 'N/A',
        members,
        extraMembers: Math.max(0, collaborators.length - members.length),
        ownerId: project.ownerId,
    };
};

const TRASH_DAYS = 30;

// 1 dong thung rac: hook chi can projectId/projectName nen khong goi get-by-id
const TrashRow = ({project, onChanged}: {project: ProjectEntity; onChanged: () => void}) => {
    const {modals, openRestore, openDelete} = useProjectActions({
        project: project as unknown as ProjectDetailDTO,
        onChanged,
        onLeft: onChanged,
    });
    // khong co trashedAt thi job khong tu xoa, khong hien so ngay con lai
    const daysLeft = project.trashedAt
        ? Math.max(0, TRASH_DAYS - Math.floor((Date.now() - new Date(project.trashedAt).getTime()) / 86400000))
        : null;

    return (
        <div className="flex flex-col gap-3 rounded-2xl border border-border/30 bg-card p-5 md:flex-row md:items-center md:justify-between">
            <div>
                <div className="text-lg font-bold text-foreground">{project.projectName}</div>
                <div className="text-sm text-muted-foreground">
                    {i18n.t('project:trash.trashedOn', {date: formatProjectDate(project.trashedAt)})}
                    {daysLeft !== null && <>{' · '}{i18n.t('project:trash.daysLeft', {count: daysLeft})}</>}
                </div>
            </div>
            <Space>
                <Button onClick={openRestore}>{i18n.t('project:trash.restore')}</Button>
                <Button danger onClick={openDelete}>{i18n.t('project:trash.deleteForever')}</Button>
            </Space>
            {modals}
        </div>
    );
};

const ProjectMain = observer(function ProjectMain() {
    const navigate = useNavigate();
    const {sessionStore} = useStore();
    const [searchKeyword, setSearchKeyword] = useState('');
    const [isCreateProjectOpen, setIsCreateProjectOpen] = useState(false);
    const [isCreatingProject, setIsCreatingProject] = useState(false);
    const [projects, setProjects] = useState<ProjectOverviewCardProps[]>([]);
    const [isLoadingProjects, setIsLoadingProjects] = useState(false);
    const [tab, setTab] = useState<'projects' | 'trash'>('projects');
    const [trashed, setTrashed] = useState<ProjectEntity[]>([]);
    const [isLoadingTrash, setIsLoadingTrash] = useState(false);

    const loadTrash = async () => {
        try {
            setIsLoadingTrash(true);
            const response = await ProjectControllerService.getPage({
                body: {
                    maxResultCount: PAGE_SIZE,
                    skipCount: 0,
                    sorting: 'trashedAt desc',
                    filter: {status: 'ARCHIVED' as ProjectStatus},
                },
            });
            if (!response?.isSuccessful) throw new Error(response?.message);
            setTrashed(response.data?.data ?? []);
        } catch (error) {
            console.error('Failed to load trash:', error);
            message.error(i18n.t('layout:projectMain.khongTheTaiDanhSach'));
            setTrashed([]);
        } finally {
            setIsLoadingTrash(false);
        }
    };

    const reloadAll = () => {
        void loadProjects();
        void loadTrash();
    };

    const loadProjects = async () => {
        try {
            setIsLoadingProjects(true);

            const response = await ProjectControllerService.getPage({
                body: {
                    maxResultCount: PAGE_SIZE,
                    skipCount: 0,
                    sorting: 'updatedAt desc',
                    filter: {},
                },
            });

            if (!response?.isSuccessful) {
                throw new Error(response?.message || i18n.t('layout:projectMain.cannotLoadProjects'));
            }

            const items = response.data?.data ?? [];
            setProjects(items.map(mapProjectToCard));
        } catch (error) {
            console.error('Failed to load projects:', error);
            message.error(i18n.t('layout:projectMain.khongTheTaiDanhSach'));
            setProjects([]);
        } finally {
            setIsLoadingProjects(false);
        }
    };

    useEffect(() => {
        void loadProjects();
        void loadTrash();
    }, []);

    const filteredProjects = useMemo(() => {
        const normalizedKeyword = searchKeyword.trim().toLowerCase();

        if (!normalizedKeyword) {
            return projects;
        }

        return projects.filter((project) => {
            const searchableText = [project.title, project.code, project.description, project.ownerEmail]
                .join(' ')
                .toLowerCase();

            return searchableText.includes(normalizedKeyword);
        });
    }, [projects, searchKeyword]);

    const handleCreateProject = async (values: CreateProjectFormValues) => {
        setIsCreatingProject(true);

        try {
            const response = await ProjectControllerService.createNew({
                body: {
                    projectName: values.projectName,
                    projectCode: values.projectCode,
                    description: values.description,
                    startDate: values.startDate?.toDate(),
                    endDate: values.endDate?.toDate(),
                    status: values.projectStatus as ProjectStatus | undefined,
                },
            });

            if (!response?.isSuccessful) {
                throw new Error(response?.message || i18n.t('layout:projectMain.createProjectFailed'));
            }

            message.success(i18n.t('layout:projectMain.taoProjectThanhCong'));
            setIsCreateProjectOpen(false);
            await loadProjects();
        } catch (error) {
            console.error('Create project failed:', error);
            message.error(i18n.t('layout:projectMain.taoProjectThatBai'));
        } finally {
            setIsCreatingProject(false);
        }
    };

    return (
        <>
            <CommonLayout>
                <main className="flex-1 overflow-y-auto bg-background">
                    <div className="mx-auto max-w-7xl px-6 py-8 md:px-8 md:py-10">
                        <div className="mb-10 flex flex-col gap-4 md:flex-row md:items-end md:justify-between">
                            <div>
                                <h1 className="text-4xl font-extrabold tracking-tighter text-foreground">{i18n.t('layout:projectMain.projectList')}</h1>
                                <p className="mt-1 text-sm font-medium text-muted-foreground">
                                    {i18n.t('layout:projectMain.youHave')} <span className="font-semibold text-primary">{i18n.t('project:trash.activeCount', {count: projects.length})}</span>
                                </p>
                            </div>

                            <Button
                                type="primary"
                                icon={<PlusOutlined/>}
                                onClick={() => setIsCreateProjectOpen(true)}
                                className="h-11 rounded-lg px-5 font-bold"
                            >
                                {i18n.t('layout:projectMain.addProject')}
                            </Button>
                        </div>

                        <Tabs
                            activeKey={tab}
                            onChange={(key) => setTab(key as 'projects' | 'trash')}
                            items={[
                                {key: 'projects', label: i18n.t('project:trash.tabProjects')},
                                {key: 'trash', label: i18n.t('project:trash.tabTrash')},
                            ]}
                        />

                        {tab === 'trash' && (
                            <section className="space-y-5">
                                {isLoadingTrash && <Skeleton active paragraph={{rows: 3}}/>}
                                {!isLoadingTrash && trashed.map((p) => (
                                    <TrashRow key={p.projectId} project={p} onChanged={reloadAll}/>
                                ))}
                                {!isLoadingTrash && trashed.length === 0 && (
                                    <div className="rounded-2xl border border-border/30 bg-card px-6 py-16">
                                        <Empty description={i18n.t('project:trash.empty')}/>
                                    </div>
                                )}
                            </section>
                        )}

                        {tab === 'projects' && <>
                        <section className="mb-8 rounded-2xl border border-border/40 bg-card p-5">
                            <div className="flex flex-col gap-4 md:flex-row md:items-center">
                                <div className="flex-1">
                                    <Input
                                        size="large"
                                        value={searchKeyword}
                                        onChange={(event) => setSearchKeyword(event.target.value)}
                                        prefix={<SearchOutlined className="text-muted-foreground"/>}
                                        placeholder={i18n.t('layout:projectMain.searchByProjectNameCode')}
                                        className="rounded-xl"
                                    />
                                </div>

                                <Space>
                                    <Button icon={<FilterOutlined/>}>{i18n.t('layout:projectMain.filter')}</Button>
                                    <Button icon={<SortAscendingOutlined/>}>{i18n.t('layout:projectMain.sort')}</Button>
                                </Space>
                            </div>
                        </section>

                        <section className="space-y-5">
                            {!isLoadingProjects &&
                                filteredProjects.map((project) => (
                                    <ProjectOverviewCard
                                        key={project.code}
                                        {...project}
                                        actions={project.projectId ? (
                                            <ProjectActionsMenu
                                                projectId={project.projectId}
                                                onChanged={reloadAll}
                                                onLeft={reloadAll}
                                            />
                                        ) : undefined}
                                        onClick={() => {
                                            const projectId = project.projectId;
                                            if (!projectId) return;
                                            // Lưu project hiện tại vào session store
                                            sessionStore.setCurrentProject({
                                                projectId,
                                                projectName: project.title,
                                            });
                                            // Xóa folder session khi chuyển project
                                            sessionStore.setCurrentFolder(undefined);
                                            navigate(`/projects/${projectId}`);
                                        }}
                                    />
                                ))}

                            {isLoadingProjects && (
                                <div className="rounded-2xl border border-border/30 bg-card p-6">
                                    <Skeleton active paragraph={{rows: 3}}/>
                                </div>
                            )}

                            {!isLoadingProjects && filteredProjects.length === 0 && (
                                <div className="rounded-2xl border border-border/30 bg-card px-6 py-16">
                                    <Empty
                                        image={<FileSearchOutlined className="text-5xl text-muted-foreground"/>}
                                        description={
                                            <span className="text-sm text-muted-foreground">
                                                {i18n.t('layout:projectMain.noProjectsFoundForCurrent')}
                                            </span>
                                        }
                                    >
                                        <Button type="link" className="font-semibold" onClick={() => setSearchKeyword('')}>
                                            Clear all filters
                                        </Button>
                                    </Empty>
                                </div>
                            )}
                        </section>
                        </>}
                    </div>
                </main>

                <CreateProjectModal
                    open={isCreateProjectOpen}
                    confirmLoading={isCreatingProject}
                    onCancel={() => setIsCreateProjectOpen(false)}
                    onCreate={handleCreateProject}
                />
            </CommonLayout>
        </>
    );
});

export default ProjectMain;
