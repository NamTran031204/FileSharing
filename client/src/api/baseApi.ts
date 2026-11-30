import {LangUtil} from '../utils/lang.util';
export const API_BASE = import.meta.env.VITE_API_BASE;

export interface CommonResponse<T> {
    isSuccessful: boolean;
    data: T;
    code: string;
    message: string;
}

export interface PageRequest<T> {
    maxResultCount: number;
    skipCount: number;
    sorting: string;
    filter: T;
}

export interface PageResult<T> {
    totalCount: number;
    data: T[];
}

const ACCESS_TOKEN_KEY = 'accessToken';
const REFRESH_TOKEN_KEY = 'refreshToken';

// TODO(cleanup): bo sau vai ban phat hanh - xoa token cu con sot trong localStorage (token nay gio nam o cookie httpOnly)
try {
    localStorage.removeItem(ACCESS_TOKEN_KEY);
    localStorage.removeItem(REFRESH_TOKEN_KEY);
} catch {
    // localStorage bi chan thi bo qua
}

const SAFE_METHODS = ['GET', 'HEAD', 'OPTIONS'];

let csrf: Promise<string> | null = null;

// lay token CSRF (cache theo tab); loi thi bo cache de lan sau thu lai
export const getCsrf = (): Promise<string> => (csrf ??= fetch(`${API_BASE}/auth/csrf`, {credentials: 'include'})
    .then((r) => {
        if (!r.ok) throw new ApiError(String(r.status), `CSRF failed: HTTP ${r.status}`, r.status);
        return r.json();
    })
    .then((r) => r.data.token as string)
    .catch((e) => {
        csrf = null;
        throw e;
    }));

export const resetCsrf = () => {
    csrf = null;
};

export const isCsrfError = (headers: {get(name: string): string | null | undefined}) =>
    headers.get('X-CSRF-Error') === 'invalid';

// het phien: tai lai trang ve /loginv2 de bo sach state trong bo nho
export const signOut = () => {
    if (location.pathname !== '/loginv2') location.replace('/loginv2');
};

export class ApiError extends Error {
    code: string;
    httpStatus?: number;

    constructor(code: string, message: string, httpStatus?: number) {
        super(message);
        this.name = 'ApiError';
        this.code = code;
        this.httpStatus = httpStatus;
    }
}

// credentials, Accept-Language, X-XSRF-TOKEN; 403 kem X-CSRF-Error thi lay token moi, gui lai 1 lan
async function send(path: string, init: RequestInit = {}, csrfRetried = false): Promise<Response> {
    const method = (init.method ?? 'GET').toUpperCase();
    const headers = new Headers(init.headers);
    if (!headers.has('Content-Type') && typeof init.body === 'string') {
        headers.set('Content-Type', 'application/json');
    }
    if (!headers.has('Accept-Language')) {
        headers.set('Accept-Language', LangUtil.getLang());
    }
    if (!SAFE_METHODS.includes(method)) {
        headers.set('X-XSRF-TOKEN', await getCsrf());
    }

    const res = await fetch(`${API_BASE}${path}`, {...init, headers, credentials: 'include'});

    if (res.status === 403 && isCsrfError(res.headers) && !csrfRetried) {
        resetCsrf();
        return send(path, init, true);
    }
    return res;
}

let refreshing: Promise<boolean> | null = null;

const withLock = <T>(fn: () => Promise<T>): Promise<T> =>
    navigator.locks ? (navigator.locks.request('fs-auth-refresh', fn) as Promise<T>) : fn();

/**
 * Xin cap cookie moi. Single-flight trong tab, khoa giua cac tab bang Web Locks.
 * true: da co cap moi; false: chi khi server tra 401; 5xx hoac loi mang thi nem ra, khong dang xuat.
 */
export const refreshSession = (): Promise<boolean> => (refreshing ??= withLock(async () => {
    const res = await send('/auth/refresh-token', {method: 'POST'});
    if (res.ok) return true;
    if (res.status === 401) return false;
    throw new ApiError(String(res.status), `Refresh failed: HTTP ${res.status}`, res.status);
}).finally(() => {
    refreshing = null;
}));

/**
 * fetch kem cookie. 401 (tru /auth/*): refresh 1 lan roi gui lai 1 lan;
 * van 401 thi phat auth:unauthorized, tru khi silent. refreshSession nem loi thi nem tiep, khong phat su kien.
 * Body gui lai duoc vi la chuoi JSON hoac FormData.
 */
export async function authFetch(path: string, init?: RequestInit, opts?: { silent?: boolean }): Promise<Response> {
    const res = await send(path, init);
    if (res.status !== 401 || path.startsWith('/auth/')) {
        return res;
    }
    const refreshed = await refreshSession();
    const final = refreshed ? await send(path, init) : res;
    if (final.status === 401 && !opts?.silent) {
        window.dispatchEvent(new CustomEvent('auth:unauthorized'));
    }
    return final;
}

async function requestRaw<T>(path: string, init?: RequestInit, opts?: { silent?: boolean }): Promise<T> {
    const res = await authFetch(path, init, opts);

    if (!res.ok) {
        const errorData = await res.json().catch(() => ({}));
        // ACCESS_DENIED: App hien man "Ban can quyen truy cap"
        if (errorData.code === '5701') {
            window.dispatchEvent(new CustomEvent('access:denied'));
        }
        // PROJECT_NOT_FOUND: App hien man "Tai nguyen khong ton tai"
        if (errorData.code === '5301') {
            window.dispatchEvent(new CustomEvent('resource:not-found'));
        }
        throw new ApiError(
            errorData.code || 'UNKNOWN_ERROR',
            errorData.message || `HTTP ${res.status}`,
            res.status
        );
    }

    return res.json();
}

async function request<T>(path: string, init?: RequestInit, opts?: { silent?: boolean }): Promise<T> {
    const response = await requestRaw<CommonResponse<T>>(path, init, opts);

    if (!response.isSuccessful) {
        throw new ApiError(response.code, response.message);
    }

    return response.data;
}

const baseApi = {
    // silent: 401 sau khi refresh hong khong phat auth:unauthorized (chi bootstrap dung)
    get: <T>(path: string, signal?: AbortSignal, opts?: { silent?: boolean }) =>
        request<T>(path, {signal}, opts),
    post: <T>(path: string, body: unknown, signal?: AbortSignal) =>
        request<T>(path, {method: "POST", body: JSON.stringify(body), signal}),
    put: <T>(path: string, body: unknown, signal?: AbortSignal) =>
        request<T>(path, {method: "PUT", body: JSON.stringify(body), signal}),
    delete: <T>(path: string, signal?: AbortSignal) =>
        request<T>(path, {method: "DELETE", signal}),

    getRaw: <T>(path: string, signal?: AbortSignal) =>
        requestRaw<CommonResponse<T>>(path, {signal}),

    postRaw: <T>(path: string, body: unknown, signal?: AbortSignal) =>
        requestRaw<CommonResponse<T>>(path, {method: "POST", body: JSON.stringify(body), signal}),

    putRaw: <T>(path: string, body: unknown, signal?: AbortSignal) =>
        requestRaw<CommonResponse<T>>(path, {method: "PUT", body: JSON.stringify(body), signal}),

    deleteRaw: <T>(path: string, signal?: AbortSignal) =>
        requestRaw<CommonResponse<T>>(path, {method: "DELETE", signal}),
};

export default baseApi;

export const GetFileUrl = (fileId: string) => {
    return API_BASE + '/file/avatar-image/' + fileId;
}
