import type {ReactNode} from 'react';
import {ConfigProvider, type ThemeConfig} from 'antd';
import CommonLayout from '../../layout/CommonLayout.tsx';
import {GlobalModalManager} from '@plugin-core/modal/GlobalModalManager';

// Kich thuoc control theo wifi (cao 40, bo 8); mau lay tu token trong index.css
const adminTheme = (): ThemeConfig => ({
    token: {
        colorPrimary: getComputedStyle(document.documentElement).getPropertyValue('--color-primary').trim(),
        controlHeight: 40,
        borderRadius: 8,
    },
    components: {
        Button: {fontWeight: 600, primaryShadow: 'none', defaultShadow: 'none'},
        Select: {optionHeight: 40},
    },
});

/** Layout chung cac trang /admin: CommonLayout (sidebar quan tri nam o AppSidebar) + vung noi dung; mount GlobalModalManager 1 lan cho modal cua admin-core. */
const AdminLayout = ({children}: {children: ReactNode}) => (
    <ConfigProvider theme={adminTheme()}>
        <CommonLayout>
            <div className="flex flex-1 min-h-0">
                <div className="flex-1 min-w-0 overflow-y-auto p-6">{children}</div>
            </div>
            <GlobalModalManager/>
        </CommonLayout>
    </ConfigProvider>
);

export default AdminLayout;
