import {action, computed, makeObservable, observable, runInAction} from 'mobx';
import type {FolderEntity, FolderTreeItemDTO, ProjectEntity, UserDto, UserGrantedRole} from '../api/api/index.defs';
import type {UserRole} from '../api/enums';
import baseApi, {ApiError} from '../api/baseApi';

export interface UserSessionDto {
    userId?: string;
    email?: string;
    publicUserName?: string;
    userGrantedRoles?: UserGrantedRole[];
    roles?: UserRole[];
    // quyen admin hieu luc (Admin.User.GetPaged, ...) va co phia quan tri; backend tinh, FE khong tu suy ra
    permissions?: string[];
    adminSide?: boolean;
    enabled?: boolean;
    emailVerified?: boolean;
    lastLoginAt?: string;
    createdAt?: string;
    updatedAt?: string;
}

export interface ProjectSessionInfo {
    projectId?: string;
    projectName?: string;
}

export interface FolderSessionInfo {
    folderId?: string;
    folderName?: string;
    folderPath?: string;
}

export class AppSessionDto {
    isLogined: boolean;
    user?: UserSessionDto;
    permissionGranted?: Record<string, boolean>;
    setting?: Record<string, unknown>;
    currentProject?: ProjectSessionInfo;
    currentFolder?: FolderSessionInfo;
    projectTree?: FolderTreeItemDTO[];

    constructor() {
        // dang nhap = da nap duoc user (token nam o cookie httpOnly, JS khong doc duoc)
        this.isLogined = false;
    }

    isGrantedRole(role: UserGrantedRole) {
        if (!this.user?.userGrantedRoles?.length) {
            return false;
        }
        return this.user.userGrantedRoles.includes(role);
    }
}

class SessionStore {
    appSession: AppSessionDto = new AppSessionDto();
    // true khi da thu nap user hien tai xong (thanh cong hoac loi); ProtectedRoute co roles doi co nay
    userLoaded = false;

    constructor() {
        makeObservable(this, {
            appSession: observable,
            userLoaded: observable,
            loadCurrentUser: action,
            isLogined: computed,
            user: computed,
            currentProject: computed,
            currentFolder: computed,
            currentProjectId: computed,
            currentFolderId: computed,
            currentProjectName: computed,
            currentFolderName: computed,
            currentFolderPath: computed,
            currentProjectTree: computed,
            setSession: action,
            setCurrentProject: action,
            setCurrentFolder: action,
            setProjectTree: action,
            clearSession: action,
        });
    }

    get isLogined() {
        return !!this.appSession.user;
    }

    get user() {
        return this.appSession.user;
    }

    get currentProject() {
        return this.appSession.currentProject;
    }

    get currentFolder() {
        return this.appSession.currentFolder;
    }

    get currentProjectId() {
        return this.appSession.currentProject?.projectId ?? '';
    }

    get currentFolderId() {
        return this.appSession.currentFolder?.folderId ?? '';
    }

    get currentProjectName() {
        return this.appSession.currentProject?.projectName ?? '';
    }

    get currentFolderName() {
        return this.appSession.currentFolder?.folderName ?? '';
    }

    /**
     * folderPath của folder hiện tại — dùng làm baseFolderPath khi gọi create-tree.
     * Trả về undefined nếu đang ở root (không có folder nào được chọn).
     */
    get currentFolderPath() {
        return this.appSession.currentFolder?.folderPath;
    }

    get currentProjectTree() {
        return this.appSession.projectTree ?? [];
    }

    setSession(session: AppSessionDto) {
        if (session?.user?.userGrantedRoles || session?.user?.permissions) {
            session.permissionGranted = {};
            // gop role lan permission vao cung 1 map, la shape checkPermissionUser va admin-core dang dung
            [...(session.user.userGrantedRoles ?? []), ...(session.user.permissions ?? [])].forEach((name) => {
                session.permissionGranted![name] = true;
            });
        }

        session.isLogined = !!session.user;

        this.appSession = session;
    }

    setCurrentProject(project?: Pick<ProjectEntity, 'projectId' | 'projectName'>) {
        if (!project) {
            this.appSession.currentProject = undefined;
            this.appSession.projectTree = [];
            return;
        }
        this.appSession.currentProject = {
            projectId: project.projectId,
            projectName: project.projectName,
        };
        this.appSession.projectTree = [];
    }

    setCurrentFolder(folder?: Pick<FolderEntity, 'folderId' | 'folderName' | 'folderPath'>) {
        if (!folder) {
            this.appSession.currentFolder = undefined;
            return;
        }
        this.appSession.currentFolder = {
            folderId: folder.folderId,
            folderName: folder.folderName,
            folderPath: folder.folderPath,
        };
    }

    setProjectTree(tree?: FolderTreeItemDTO[]) {
        this.appSession.projectTree = tree ?? [];
    }

    clearSession() {
        this.appSession = new AppSessionDto();
        this.userLoaded = false;
    }

    /**
     * Nap user hien tai (GET /api/users) vao session de co roles -> permissionGranted.
     * Goi boi SessionBootstrap (App.tsx) khi chua co user, va sau khi dang nhap. Di qua baseApi voi silent
     * (khong qua apiClient) de 401 sau refresh hong chi la "chua dang nhap": user rong, khong phat auth:unauthorized
     * (neu phat thi /proof/* va /loginv2 tai lai vo han). Loi khac thi bo qua: guard FE chi la UX, backend van la chot chan that.
     */
    async loadCurrentUser() {
        try {
            const dto = await baseApi.get<UserDto>('/users', undefined, {silent: true});
            if (dto) {
                const prev = this.appSession;
                const session = new AppSessionDto();
                session.user = {
                    userId: dto.userId,
                    email: dto.email,
                    publicUserName: dto.publicUserName,
                    userGrantedRoles: dto.roles,
                    permissions: dto.permissions,
                    adminSide: dto.adminSide,
                    enabled: dto.enabled,
                    emailVerified: dto.emailVerified,
                    lastLoginAt: dto.lastLoginAt?.toString(),
                    createdAt: dto.createdAt?.toString(),
                    updatedAt: dto.updatedAt?.toString(),
                };
                // giu ngu canh project/folder dang chon
                session.currentProject = prev.currentProject;
                session.currentFolder = prev.currentFolder;
                session.projectTree = prev.projectTree;
                runInAction(() => this.setSession(session));
            }
        } catch (error) {
            if (error instanceof ApiError && error.httpStatus === 401) {
                // chua dang nhap hoac refresh hong: bo user cu, khong phai loi
                runInAction(() => {
                    this.appSession = new AppSessionDto();
                });
            } else {
                console.error('Load current user failed:', error);
            }
        } finally {
            runInAction(() => {
                this.userLoaded = true;
            });
        }
    }
}

export default SessionStore;
