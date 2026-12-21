import {
  LogoutOutlined,
  PlusOutlined,
  UserOutlined,
} from '@ant-design/icons';
import { Button, Drawer } from 'antd';
import LanguageSwitcher from './LanguageSwitcher.tsx';
import {useLayoutMode} from '../../../utils/responsive.util';
import { observer } from 'mobx-react-lite';
import { useNavigate, useLocation } from 'react-router-dom';
import CreateProjectModal, {type CreateProjectFormValues} from "../../project/CreateProjectModal.tsx";
import {useState} from "react";
import uiUtils from "../../../utils/uiUtils.tsx";
import authApiResource from "../../../api/authApi/authApiResource";
import {signOut} from "../../../api/baseApi";
import {ProjectControllerService} from "../../../api/api/ProjectControllerService";
import type {ProjectStatus} from "../../../api/api/index.defs";
import {useStore} from "../../../store";
import i18n from '../../../i18n';
import {checkPermissionUser} from '../../../utils/auth.utils';
import {ADMIN_MENU, USER_MENU} from './sidebarMenu';

interface AppSidebarProps {
  /** true = sidebar chi hien icon (72px), hover de mo rong de len content. Mac dinh false giu nguyen UI hien tai. */
  collapsed?: boolean;
}

/**
 * AppSidebar - Sidebar chung cho toan bo ung dung
 * Navy-Purple background, fixed width
 */
const AppSidebar = observer(({ collapsed = false }: AppSidebarProps) => {
  const navigate = useNavigate();
  const location = useLocation();
  const {sessionStore} = useStore();
  const [isHovering, setIsHovering] = useState(false);
  const [isMeOpen, setIsMeOpen] = useState(false);
  const layoutMode = useLayoutMode();
  const isPhone = layoutMode === 'phone';
  // duoi 1280px sidebar luon thu gon, khong mo rong khi hover/cham
  const compact = layoutMode !== 'desktop';
  const isCollapsed = collapsed || compact;

  // isExpanded: dang hien day du label (mo rong that su, hoac dang thu gon nhung hover)
  const isExpanded = !isCollapsed || (!compact && isHovering);
  const isOverlay = isCollapsed && isExpanded;
  // label luon render voi be rong co dinh (hang khong doi chieu cao khi sidebar co/gian), chi fade
  const labelClass = `w-44 shrink-0 text-left transition-opacity duration-200 ${isExpanded ? 'opacity-100' : 'opacity-0'}`;

  const {userLoaded, appSession} = sessionStore;
  const adminSide = appSession.user?.adminSide === true;
  // phia user/quan tri chon 1 danh sach; muc quan tri loc theo permission (SA nhan du catalogue tu backend)
  const menuItems = (adminSide
      ? ADMIN_MENU.filter((m) => checkPermissionUser(appSession, m.permission))
      : USER_MENU
  ).map((m) => {
    const Icon = m.icon;
    return {
      key: m.key,
      icon: <Icon />,
      label: i18n.t(m.labelKey),
      isActive: m.activePrefixes
          ? m.activePrefixes.some((p) => location.pathname.startsWith(p))
          : location.pathname === m.key,
    };
  });

  const handleItemClick = (key: string) => {
    navigate(key);
  };

  // server thu hoi phien + xoa cookie roi tai lai ve /loginv2; loi mang thi bao loi va o lai trang
  const handleLogout = async () => {
    try {
      await authApiResource.logout();
      signOut();
    } catch {
      uiUtils.showError(i18n.t('core:appSidebar.logoutFailed'));
    }
  };

    const [isCreateProjectOpen, setIsCreateProjectOpen] = useState(false);
    const [isCreatingProject, setIsCreatingProject] = useState(false);

    const handleOpenCreateProject = () => {
        setIsCreateProjectOpen(true);
    };

    const handleCloseCreateProject = () => {
        setIsCreateProjectOpen(false);
    };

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
                throw new Error(response?.message || i18n.t('core:appSidebar.createProjectFailed'));
            }

            const createdProject = response.data;

            uiUtils.showSuccess(i18n.t('core:appSidebar.taoProjectThanhCong'));
            setIsCreateProjectOpen(false);

            if (createdProject?.projectId) {
                sessionStore.setCurrentProject({
                    projectId: createdProject.projectId,
                    projectName: createdProject.projectName,
                });
                sessionStore.setCurrentFolder(undefined);
                navigate(`/projects/${createdProject.projectId}`);
            }
        } catch (error) {
            console.error('Create project failed:', error);
            uiUtils.showError(i18n.t('core:appSidebar.taoProjectThatBai'));
        } finally {
            setIsCreatingProject(false);
        }
    };

  // bottom nav cua dien thoai: 4 muc dau, phan con lai nam trong "Toi"
  const bottomItems = menuItems.filter((m) => ['/home', '/dashboard', '/projects', '/shared-with-me'].includes(m.key));
  const bottomClass = (active: boolean) =>
      `flex min-h-14 flex-col items-center justify-center gap-1 px-0.5 text-[10px] font-semibold ${active ? 'bg-accent/20 text-primary-dark shadow-[inset_0_3px_0_var(--color-primary)]' : 'text-muted-foreground'}`;

  return (
      <>
          {/* phia quan tri khong thiet ke lai cho dien thoai */}
          {isPhone && !adminSide && userLoaded && (
              <nav data-bottom-nav className="fixed inset-x-0 bottom-0 z-40 grid grid-cols-5 border-t border-border/40 bg-card pb-[env(safe-area-inset-bottom)]">
                  {bottomItems.map((item) => (
                      <button key={item.key} type="button" onClick={() => handleItemClick(item.key)} className={bottomClass(item.isActive)}>
                          <span className="text-xl leading-none">{item.icon}</span>
                          <span className="w-full truncate">{item.key === '/shared-with-me' ? i18n.t('core:appSidebar.sharedShort')
                              : item.key === '/dashboard' ? i18n.t('core:appSidebar.dashboardShort') : item.label}</span>
                      </button>
                  ))}
                  <button type="button" onClick={() => setIsMeOpen(true)} className={bottomClass(location.pathname === '/profile')}>
                      <span className="text-xl leading-none"><UserOutlined /></span>
                      <span>{i18n.t('core:appSidebar.me')}</span>
                  </button>
              </nav>
          )}
          <Drawer
              open={isPhone && isMeOpen}
              onClose={() => setIsMeOpen(false)}
              placement="bottom"
              height="auto"
              title={i18n.t('core:appSidebar.me')}
          >
              <div className="flex flex-col gap-3">
                  <Button size="large" block icon={<UserOutlined />} onClick={() => { setIsMeOpen(false); navigate('/profile'); }}>
                      {i18n.t('core:appSidebar.profile')}
                  </Button>
                  <Button size="large" block type="primary" icon={<PlusOutlined />} onClick={() => { setIsMeOpen(false); handleOpenCreateProject(); }}>
                      {i18n.t('core:appSidebar.newProject')}
                  </Button>
                  <div className="flex justify-center"><LanguageSwitcher /></div>
                  <Button size="large" block danger icon={<LogoutOutlined />} onClick={handleLogout}>
                      {i18n.t('core:appSidebar.logout')}
                  </Button>
              </div>
          </Drawer>

          {/* Div giu cho trong flex layout: width co dinh theo trang thai nghi, KHONG doi khi hover */}
          <div
              className={`${isPhone ? 'hidden' : 'block'} relative h-full shrink-0 transition-[width] duration-200 ${isCollapsed ? 'w-[72px]' : 'w-64'}`}
              onMouseEnter={() => isCollapsed && setIsHovering(true)}
              onMouseLeave={() => isCollapsed && setIsHovering(false)}
          >
              <aside
                  className={`
                    flex flex-col absolute inset-y-0 left-0 px-3 py-6 gap-4 bg-background border-none overflow-hidden
                    transition-[width,box-shadow] duration-200
                    ${isExpanded ? 'w-64' : 'w-[72px]'}
                    ${isCollapsed ? 'z-30' : 'z-0'}
                    ${isOverlay ? 'canvas-shadow' : ''}
                  `}
              >
                  {/* Branding */}
                  <div className="flex flex-col gap-1 mb-4 pl-[17px]">
                      <span className="text-lg font-black text-primary-dark">
                          A<span className={`transition-opacity duration-200 ${isExpanded ? 'opacity-100' : 'opacity-0'}`}>SSET</span>
                      </span>
                  </div>

                  {/* Navigation */}
                  <nav className="flex flex-col gap-1">
                      {/* chua nap user thi render skeleton, tranh nhay menu sai phia */}
                      {!userLoaded && [0, 1, 2, 3].map((i) => (
                          <div key={i} className="h-11 rounded-lg bg-accent/20 animate-pulse"/>
                      ))}
                      {userLoaded && menuItems.map((item) => {
                          const isActive = item.isActive;

                          return (
                              <button
                                  key={item.key}
                                  onClick={() => handleItemClick(item.key)}
                                  title={isExpanded ? undefined : item.label}
                                  className={`
                    flex items-center py-3 rounded-lg overflow-hidden
                    font-inter text-sm tracking-wide uppercase font-semibold
                    transition-colors duration-200
                    ${isActive
                                      ? 'text-primary-dark font-bold border-r-4 border-primary bg-accent/20'
                                      : 'text-muted-foreground hover:text-primary-dark hover:bg-accent/10'
                                  }
                  `}
                              >
                                  <span className="flex w-12 shrink-0 justify-center text-xl">{item.icon}</span>
                                  <span className={labelClass}>{item.label}</span>
                              </button>
                          );
                      })}
                  </nav>

                  {/* Bottom Actions */}
                  <div className="mt-auto">
                      {/* New Project Button */}
                      {!adminSide && <Button
                          type="primary"
                          onClick={handleOpenCreateProject}
                          title={isExpanded ? undefined : i18n.t('core:appSidebar.newProject')}
                          className="w-full justify-start! gap-0! px-0! overflow-hidden"
                      >
                          {/* 46px + border 1px cua Button: tam icon trung voi icon menu */}
                          <span className="flex w-[46px] shrink-0 justify-center"><PlusOutlined /></span>
                          <span className={labelClass}>{i18n.t('core:appSidebar.newProject')}</span>
                      </Button>}

                      {/* Logout */}
                      <div className="mt-4 pt-4 border-t border-border/30">
                          <button
                              onClick={handleLogout}
                              title={isExpanded ? undefined : i18n.t('core:appSidebar.logout')}
                              className="flex items-center py-2 text-muted-foreground hover:text-destructive transition-colors w-full overflow-hidden"
                          >
                              <span className="flex w-12 shrink-0 justify-center"><LogoutOutlined /></span>
                              <span className={`${labelClass} text-xs font-bold uppercase tracking-wider`}>{i18n.t('core:appSidebar.logout')}</span>
                          </button>
                      </div>
                  </div>
              </aside>
          </div>

          <CreateProjectModal
              open={isCreateProjectOpen}
              confirmLoading={isCreatingProject}
              onCancel={handleCloseCreateProject}
              onCreate={handleCreateProject}
          />
      </>
  );
});

export default AppSidebar;
