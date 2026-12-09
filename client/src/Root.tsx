import {GoogleOAuthProvider} from '@react-oauth/google';
import {ConfigProvider, type ThemeConfig} from 'antd';
import {useTranslation} from 'react-i18next';
import App from './App.tsx';
import {Provider, rootStore} from './store';
import ModalProvider from './core/context/ModalProvider';
import {LangUtil, type Lang} from './utils/lang.util';

// kich thuoc control theo wifi (cao 40, bo 8), mau lay tu token trong index.css
const primaryColor = () => getComputedStyle(document.documentElement).getPropertyValue('--color-primary').trim();

const appTheme = (): ThemeConfig => ({
    token: {
        fontFamily: 'var(--font-sans)',
        fontFamilyCode: 'var(--font-sans)',
        colorPrimary: primaryColor(),
        // antd khong suy mau link tu colorPrimary
        colorLink: primaryColor(),
        controlHeight: 40,
        borderRadius: 8,
    },
    components: {
        Button: {fontWeight: 600, primaryShadow: 'none', defaultShadow: 'none'},
        Select: {optionHeight: 40},
    },
});

// message.* va Modal.confirm tinh render ngoai cay UI nen phai gan theme rieng
ConfigProvider.config({holderRender: (children) => <ConfigProvider theme={appTheme()}>{children}</ConfigProvider>});

const Root = () => {
    // doi ngon ngu -> remount cay UI (key) de moi i18n.t() duoc danh gia lai; store nam ngoai cay nen giu nguyen
    const {i18n} = useTranslation();
    return (
        <ConfigProvider theme={appTheme()} locale={LangUtil.getAntLocale(i18n.language as Lang)}>
            <GoogleOAuthProvider key={i18n.language} clientId={import.meta.env.VITE_GOOGLE_CLIENT_ID}>
                <Provider value={rootStore}>
                    <ModalProvider>
                        <App/>
                    </ModalProvider>
                </Provider>
            </GoogleOAuthProvider>
        </ConfigProvider>
    );
};

export default Root;
