import axios, {type InternalAxiosRequestConfig} from 'axios';
import {API_BASE, getCsrf, refreshSession, resetCsrf} from './baseApi';
import {serviceOptions} from './api/index.defs';
import {LangUtil} from '../utils/lang.util';

const baseUrl = API_BASE.endsWith('/api') ? API_BASE.slice(0, -4) : API_BASE;

const SAFE_METHODS = ['get', 'head', 'options'];

type RetryConfig = InternalAxiosRequestConfig & { _csrfRetry?: boolean; _retry?: boolean };

// chi instance nay gui cookie; axios toan cuc khong bat withCredentials vi con goi MinIO presigned
const apiClient = axios.create({
    baseURL: baseUrl,
    withCredentials: true,
});

apiClient.interceptors.request.use(async (config) => {
    config.headers = config.headers ?? {};
    config.headers['Accept-Language'] = LangUtil.getLang();
    if (!SAFE_METHODS.includes((config.method ?? 'get').toLowerCase())) {
        config.headers['X-XSRF-TOKEN'] = await getCsrf();
    }
    return config;
});

apiClient.interceptors.response.use(
    (response) => response,
    async (error) => {
        const config = error?.config as RetryConfig | undefined;
        const status = error?.response?.status;
        const url = config?.url ?? '';
        // loi CSRF chi nhan biet qua header, khong qua ma 403
        if (config && status === 403 && error.response.headers?.['x-csrf-error'] === 'invalid' && !config._csrfRetry) {
            config._csrfRetry = true;
            resetCsrf();
            return apiClient(config);
        }
        if (status === 401 && !url.includes('/api/auth/')) {
            if (config && !config._retry) {
                config._retry = true;
                // refresh nem loi (5xx, mang) thi tra loi goc, khong dang xuat
                const refreshed = await refreshSession().catch(() => null);
                if (refreshed) {
                    return apiClient(config);
                }
                if (refreshed === false) {
                    window.dispatchEvent(new CustomEvent('auth:unauthorized'));
                }
            } else {
                window.dispatchEvent(new CustomEvent('auth:unauthorized'));
            }
        }
        // ACCESS_DENIED: App hien man "Ban can quyen truy cap"
        if (error?.response?.data?.code === '5701') {
            window.dispatchEvent(new CustomEvent('access:denied'));
        }
        // PROJECT_NOT_FOUND: App hien man "Tai nguyen khong ton tai"
        if (error?.response?.data?.code === '5301') {
            window.dispatchEvent(new CustomEvent('resource:not-found'));
        }
        // dung message da dich cua server (vd 5702 can vai tro COMMENTER) thay "Request failed with status code ..."
        const serverMessage = error?.response?.data?.message;
        if (typeof serverMessage === 'string' && serverMessage) {
            error.message = serverMessage;
        }

        return Promise.reject(error);
    },
);

serviceOptions.axios = apiClient;
serviceOptions.loading = false;
serviceOptions.showError = false;

export default apiClient;
