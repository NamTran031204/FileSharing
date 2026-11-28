import baseApi from '../baseApi';
import type {AuthProvider, UserRole} from "../enums.ts";
import type {MetadataEntity} from "../fileApi/userFileApiResource.ts";

export interface AuthProviderInfo {
    provider: AuthProvider;
    providerId: string | null;
    linkedAt: string;
}

export interface UserRegisterRequestDto {
    email: string;
    password: string;
    confirmPassword: string;
    userName: string;
}

export interface UserRegisterResponseDto {
    userId: string;
    email: string;
    userName: string;
    createdAt: string;
    providers: AuthProvider[];
    roles: UserRole[];
    enabled: boolean;
}

export interface UserLoginRequestDto {
    email: string;
    password: string;
}

export interface GoogleAuthRequestDto {
    credential: string;
}

// token nam o cookie httpOnly do server dat, response khong chua token; login/register Google tra data = null
const authApiResource = {

    register: (data: UserRegisterRequestDto) =>
        baseApi.post<UserRegisterResponseDto>('/auth/register', data),

    login: (data: UserLoginRequestDto) =>
        baseApi.post<null>('/auth/login', data),

    registerWithGoogle: (credential: string) =>
        baseApi.post<null>('/auth/google/register', {credential} as GoogleAuthRequestDto),

    loginWithGoogle: (credential: string) =>
        baseApi.post<null>('/auth/google/login', {credential} as GoogleAuthRequestDto),

    logout: () => baseApi.post<void>('/auth/logout', null),

    checkLegit: (shareToken: string) =>
        baseApi.post<MetadataEntity>(`/auth/check-legit/${shareToken}`, null),

}

export default authApiResource;
