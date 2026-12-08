import {GoogleOAuthProvider} from '@react-oauth/google';
import {ConfigProvider} from 'antd';
import {useTranslation} from 'react-i18next';
import App from './App.tsx';
import {Provider, rootStore} from './store';
import ModalProvider from './core/context/ModalProvider';
import {LangUtil, type Lang} from './utils/lang.util';

const FONT_THEME = {token: {fontFamily: 'var(--font-sans)', fontFamilyCode: 'var(--font-sans)'}};

// message.* va Modal.confirm tinh render ngoai cay UI nen phai gan theme rieng
ConfigProvider.config({holderRender: (children) => <ConfigProvider theme={FONT_THEME}>{children}</ConfigProvider>});

const Root = () => {
    // doi ngon ngu -> remount cay UI (key) de moi i18n.t() duoc danh gia lai; store nam ngoai cay nen giu nguyen
    const {i18n} = useTranslation();
    return (
        <ConfigProvider theme={FONT_THEME} locale={LangUtil.getAntLocale(i18n.language as Lang)}>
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
