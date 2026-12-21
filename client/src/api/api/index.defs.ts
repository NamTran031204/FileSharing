/** Generate by swagger-axios-codegen */
/* eslint-disable */
// @ts-nocheck
import axiosStatic, { type AxiosInstance, type AxiosRequestConfig } from 'axios';

export interface IRequestOptions extends AxiosRequestConfig {
  /**
   * show loading status
   */
  loading?: boolean;
  /**
   * display error message
   */
  showError?: boolean;
  /**
   * data security, extended fields are encrypted using the specified algorithm
   */
  security?: Record<string, 'md5' | 'sha1' | 'aes' | 'des'>;
  /**
   * indicates whether Authorization credentials are required for the request
   * @default true
   */
  withAuthorization?: boolean;
}

export interface IRequestConfig {
  method?: any;
  headers?: any;
  url?: any;
  data?: any;
  params?: any;
}

// Add options interface
export interface ServiceOptions {
  axios?: AxiosInstance;
  /** only in axios interceptor config*/
  loading: boolean;
  showError: boolean;
}

// Add default options
export const serviceOptions: ServiceOptions = {};

// Instance selector
export function axios(configs: IRequestConfig, resolve: (p: any) => void, reject: (p: any) => void): Promise<any> {
  if (serviceOptions.axios) {
    return serviceOptions.axios
      .request(configs)
      .then((res) => {
        resolve(res.data);
      })
      .catch((err) => {
        reject(err);
      });
  } else {
    throw new Error('please inject yourself instance like axios  ');
  }
}

export function getConfigs(method: string, contentType: string, url: string, options: any): IRequestConfig {
  const configs: IRequestConfig = {
    loading: serviceOptions.loading,
    showError: serviceOptions.showError,
    ...options,
    method,
    url
  };
  configs.headers = {
    ...options.headers,
    'Content-Type': contentType
  };
  return configs;
}

export const basePath = '';

export interface IList<T> extends Array<T> {}
export interface List<T> extends Array<T> {}
export interface IDictionary<TValue> {
  [key: string]: TValue;
}
export interface Dictionary<TValue> extends IDictionary<TValue> {}

export interface IListResult<T> {
  items?: T[];
}

export class ListResultDto<T> implements IListResult<T> {
  items?: T[];
}

export interface IPagedResult<T> extends IListResult<T> {
  totalCount?: number;
  items?: T[];
}

export class PagedResultDto<T = any> implements IPagedResult<T> {
  totalCount?: number;
  items?: T[];
}

// customer definition
// empty

export interface UpdateUserRequestDto {
  /**  */
  publicUserName?: string;

  /**  */
  password?: string;
}

export interface CommonResponseUserDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: UserDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface UserDto {
  /**  */
  userId?: string;

  /**  */
  email?: string;

  /**  */
  publicUserName?: string;

  /**  */
  roles?: UserGrantedRole[];

  /**  */
  enabled?: boolean;

  /**  */
  emailVerified?: boolean;

  /**  */
  providers?: AuthProvider[];

  /**  */
  createdAt?: Date;

  /**  */
  updatedAt?: Date;

  /**  */
  lastLoginAt?: Date;

  /**  */
  permissions?: string[];

  /**  */
  adminSide?: boolean;
}

export interface AdminAssignRolesDto {
  /**  */
  sa?: boolean;

  /**  */
  adminRoleIds?: string[];
}

export interface AdminRoleRef {
  /**  */
  id?: string;

  /**  */
  code?: string;

  /**  */
  name?: string;
}

export interface AdminUserRowDto {
  /**  */
  userId?: string;

  /**  */
  email?: string;

  /**  */
  publicUserName?: string;

  /**  */
  roles?: UserGrantedRole[];

  /**  */
  enabled?: boolean;

  /**  */
  emailVerified?: boolean;

  /**  */
  providers?: AuthProvider[];

  /**  */
  createdAt?: Date;

  /**  */
  lastLoginAt?: Date;

  /**  */
  adminRoles?: AdminRoleRef[];

  /**  */
  adminSide?: boolean;
}

export interface CommonResponseAdminUserRowDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AdminUserRowDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface AdminSettingUpdateRequestDto {
  /**  */
  values?: object;

  /**  */
  clear?: string[];
}

export interface AdminSettingItemDto {
  /**  */
  key?: string;

  /**  */
  group?: string;

  /**  */
  type?: string;

  /**  */
  apply?: string;

  /**  */
  secret?: boolean;

  /**  */
  value?: string;

  /**  */
  maskedSet?: boolean;

  /**  */
  defaultValue?: string;

  /**  */
  overridden?: boolean;

  /**  */
  min?: string;

  /**  */
  max?: string;

  /**  */
  options?: string[];

  /**  */
  updatedAt?: Date;

  /**  */
  updatedBy?: string;
}

export interface CommonResponseListAdminSettingItemDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AdminSettingItemDto[];

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface AdminSmtpUpdateDto {
  /**  */
  enabled?: boolean;

  /**  */
  host?: string;

  /**  */
  port?: number;

  /**  */
  security?: string;

  /**  */
  username?: string;

  /**  */
  password?: string;

  /**  */
  fromAddress?: string;

  /**  */
  fromDisplayName?: string;

  /**  */
  rateLimitPerSecond?: number;
}

export interface AdminSmtpConfigDto {
  /**  */
  enabled?: boolean;

  /**  */
  host?: string;

  /**  */
  port?: number;

  /**  */
  security?: string;

  /**  */
  username?: string;

  /**  */
  hasPassword?: boolean;

  /**  */
  passwordUnreadable?: boolean;

  /**  */
  fromAddress?: string;

  /**  */
  fromDisplayName?: string;

  /**  */
  rateLimitPerSecond?: number;
}

export interface CommonResponseAdminSmtpConfigDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AdminSmtpConfigDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface AdminRoleUpsertDto {
  /**  */
  code?: string;

  /**  */
  name?: string;

  /**  */
  description?: string;

  /**  */
  permissions?: string[];
}

export interface AdminRoleDetailDto {
  /**  */
  id?: string;

  /**  */
  code?: string;

  /**  */
  name?: string;

  /**  */
  description?: string;

  /**  */
  userCount?: string;

  /**  */
  permissions?: string[];
}

export interface CommonResponseAdminRoleDetailDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AdminRoleDetailDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface AdminEmailTemplateUpdateDto {
  /**  */
  subject?: string;

  /**  */
  body?: string;
}

export interface AdminEmailTemplateDto {
  /**  */
  code?: string;

  /**  */
  locale?: string;

  /**  */
  subject?: string;

  /**  */
  body?: string;

  /**  */
  overridden?: boolean;

  /**  */
  variables?: string[];

  /**  */
  updatedAt?: Date;

  /**  */
  updatedBy?: string;
}

export interface CommonResponseAdminEmailTemplateDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AdminEmailTemplateDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface AccessSettingsRequestDTO {
  /**  */
  viewersCanDownload?: boolean;
}

export interface CommonResponseVoid {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: object;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface GrantRoleRequestDTO {
  /**  */
  role?: string;
}

export interface LinkRequestDTO {
  /**  */
  enabled?: boolean;

  /**  */
  role?: string;

  /**  */
  allowDownload?: boolean;

  /**  */
  allowProofSelection?: boolean;

  /**  */
  expiry?: ShareTokenTime;

  /**  */
  proofExpiry?: ShareTokenTime;

  /**  */
  regenerateProof?: boolean;

  /**  */
  regenerate?: boolean;
}

export interface CommonResponseLinkSettingsDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: LinkSettingsDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface LinkSettingsDTO {
  /**  */
  enabled?: boolean;

  /**  */
  token?: string;

  /**  */
  role?: AccessRole;

  /**  */
  allowDownload?: boolean;

  /**  */
  allowProofSelection?: boolean;

  /**  */
  expiresAt?: Date;

  /**  */
  proofToken?: string;

  /**  */
  proofExpiresAt?: Date;
}

export interface PartUrlBatchRequestDto {
  /**  */
  partNumbers?: number[];
}

export interface CommonResponsePartUrlBatchResponseDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: PartUrlBatchResponseDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface PartUrlBatchResponseDto {
  /**  */
  sessionId?: string;

  /**  */
  urls?: object;

  /**  */
  urlExpiresAt?: Date;

  /**  */
  expiresAt?: Date;
}

export interface CompleteUploadSessionRequestDto {
  /**  */
  parts?: CompletedPartDto[];
}

export interface CompletedPartDto {
  /**  */
  partNumber?: number;

  /**  */
  etag?: string;

  /**  */
  md5?: string;
}

export interface CommonResponseUploadResourceResponseDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: UploadResourceResponseDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface UploadResourceResponseDto {
  /**  */
  sessionId?: string;

  /**  */
  assetId?: string;

  /**  */
  fileId?: string;

  /**  */
  versionNumber?: number;

  /**  */
  objectName?: string;

  /**  */
  fileName?: string;

  /**  */
  fileSize?: string;

  /**  */
  etag?: string;

  /**  */
  mimeType?: string;

  /**  */
  mediaType?: MediaType;

  /**  */
  uploadStatus?: UploadStatus;

  /**  */
  processingStatus?: ProcessingStatus;

  /**  */
  completedAt?: Date;
}

export interface ReviewSessionDecisionDTO {
  /**  */
  decision?: ReviewSessionStatus;

  /**  */
  note?: string;
}

export interface CommonResponseReviewSessionEntity {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ReviewSessionEntity;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface ReviewMetrics {
  /**  */
  totalAnnotations?: number;

  /**  */
  openAnnotations?: number;

  /**  */
  resolvedAnnotations?: number;

  /**  */
  totalComments?: number;
}

export interface ReviewSessionEntity {
  /**  */
  isTrash?: boolean;

  /**  */
  trashedAt?: Date;

  /**  */
  createdBy?: string;

  /**  */
  createdByEmail?: string;

  /**  */
  updateBy?: string;

  /**  */
  updateByEmail?: string;

  /**  */
  isActive?: boolean;

  /**  */
  createdAt?: Date;

  /**  */
  updatedAt?: Date;

  /**  */
  reviewSessionId?: string;

  /**  */
  projectId?: string;

  /**  */
  assetId?: string;

  /**  */
  versionNumber?: number;

  /**  */
  title?: string;

  /**  */
  description?: string;

  /**  */
  dueDate?: Date;

  /**  */
  status?: ReviewSessionStatus;

  /**  */
  statusHistory?: ReviewStatusHistory[];

  /**  */
  reviewers?: ReviewerInfo[];

  /**  */
  metrics?: ReviewMetrics;

  /**  */
  completedAt?: Date;
}

export interface ReviewStatusHistory {
  /**  */
  status?: ReviewSessionStatus;

  /**  */
  changedBy?: string;

  /**  */
  changedByEmail?: string;

  /**  */
  changedAt?: Date;

  /**  */
  note?: string;
}

export interface ReviewerInfo {
  /**  */
  userId?: string;

  /**  */
  email?: string;

  /**  */
  role?: ReviewerRole;

  /**  */
  invitedAt?: Date;

  /**  */
  lastViewedAt?: Date;

  /**  */
  hasCommented?: boolean;
}

export interface ReviewSessionCreateDTO {
  /**  */
  projectId?: string;

  /**  */
  assetId?: string;

  /**  */
  versionNumber?: number;

  /**  */
  title?: string;

  /**  */
  description?: string;

  /**  */
  dueDate?: Date;

  /**  */
  reviewerIds?: string[];
}

export interface ProofSubmitRequestDto {
  /**  */
  assetIds?: string[];

  /**  */
  note?: string;
}

export interface CommonResponseProofSubmitResponseDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ProofSubmitResponseDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface ProofSubmitResponseDto {
  /**  */
  selectionId?: string;

  /**  */
  count?: number;

  /**  */
  submittedAt?: Date;
}

export interface ProofSessionCreateRequestDto {
  /**  */
  guestName?: string;
}

export interface CommonResponseProofSessionResponseDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ProofSessionResponseDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface ProofSessionResponseDto {
  /**  */
  guestKey?: string;

  /**  */
  guestName?: string;
}

export interface ProjectStatusUpdateDTO {
  /**  */
  status?: ProjectStatus;
}

export interface AccessSettings {
  /**  */
  viewersCanDownload?: boolean;
}

export interface CommonResponseProjectEntity {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ProjectEntity;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface ProjectCollaborator {
  /**  */
  userId?: string;

  /**  */
  addedAt?: Date;

  /**  */
  role?: AccessRole;

  /**  */
  addedBy?: string;
}

export interface ProjectEntity {
  /**  */
  isTrash?: boolean;

  /**  */
  trashedAt?: Date;

  /**  */
  createdBy?: string;

  /**  */
  createdByEmail?: string;

  /**  */
  updateBy?: string;

  /**  */
  updateByEmail?: string;

  /**  */
  isActive?: boolean;

  /**  */
  createdAt?: Date;

  /**  */
  updatedAt?: Date;

  /**  */
  projectId?: string;

  /**  */
  projectName?: string;

  /**  */
  projectCode?: string;

  /**  */
  description?: string;

  /**  */
  ownerId?: string;

  /**  */
  ownerEmail?: string;

  /**  */
  category?: string;

  /**  */
  startDate?: Date;

  /**  */
  endDate?: Date;

  /**  */
  collaborators?: ProjectCollaborator[];

  /**  */
  stats?: ProjectStats;

  /**  */
  status?: ProjectStatus;

  /**  */
  statusBeforeTrash?: ProjectStatus;

  /**  */
  storagePurgedAt?: Date;

  /**  */
  settings?: AccessSettings;
}

export interface ProjectStats {
  /**  */
  folderCount?: number;

  /**  */
  assetCount?: number;

  /**  */
  totalVersions?: number;

  /**  */
  pendingReviews?: number;
}

export interface Item {
  /**  */
  type?: ItemType;

  /**  */
  id?: string;
}

export interface TransferRequestDto {
  /**  */
  items?: Item[];

  /**  */
  targetFolderId?: string;
}

export interface CommonResponseTransferResponseDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: TransferResponseDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface TransferResponseDto {
  /**  */
  results?: TransferResultDto[];
}

export interface TransferResultDto {
  /**  */
  type?: ItemType;

  /**  */
  id?: string;

  /**  */
  status?: TransferStatus;

  /**  */
  errorCode?: string;

  /**  */
  message?: string;

  /**  */
  newId?: string;

  /**  */
  skippedCount?: number;
}

export interface ProjectCollaboratorDTO {
  /**  */
  projectId?: string;

  /**  */
  email?: string;

  /**  */
  userId?: string;

  /**  */
  role?: string;
}

export interface ProjectCreateUpdateDTO {
  /**  */
  projectName?: string;

  /**  */
  projectCode?: string;

  /**  */
  description?: string;

  /**  */
  projectId?: string;

  /**  */
  startDate?: Date;

  /**  */
  endDate?: Date;

  /**  */
  collaborators?: ProjectCollaboratorDTO[];

  /**  */
  status?: ProjectStatus;
}

export interface PageRequestDtoProjectFilterDTO {
  /**  */
  maxResultCount?: number;

  /**  */
  skipCount?: number;

  /**  */
  sorting?: string;

  /**  */
  filter?: ProjectFilterDTO;
}

export interface ProjectFilterDTO {
  /**  */
  email?: string;

  /**  */
  userId?: string;

  /**  */
  keyword?: string;

  /**  */
  startDate?: Date;

  /**  */
  endDate?: Date;

  /**  */
  status?: ProjectStatus;
}

export interface CommonResponsePageResultProjectEntity {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: PageResultProjectEntity;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface PageResultProjectEntity {
  /**  */
  totalCount?: string;

  /**  */
  data?: ProjectEntity[];
}

export interface ProjectCheckInputDTO {
  /**  */
  projectName?: string;

  /**  */
  projectCode?: string;
}

export interface CommonResponseProjectCheckResponseDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ProjectCheckResponseDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface ProjectCheckResponseDTO {
  /**  */
  isSuccess?: boolean;

  /**  */
  message?: string;
}

export interface CommonResponseString {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: string;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface CommonResponseBoolean {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: boolean;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface CommonResponseLong {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: string;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface MyNotificationFilterDTO {
  /**  */
  isRead?: boolean;
}

export interface PageRequestDtoMyNotificationFilterDTO {
  /**  */
  maxResultCount?: number;

  /**  */
  skipCount?: number;

  /**  */
  sorting?: string;

  /**  */
  filter?: MyNotificationFilterDTO;
}

export interface CommonResponsePageResultNotificationResponseDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: PageResultNotificationResponseDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface NotificationResponseDTO {
  /**  */
  notificationId?: string;

  /**  */
  type?: NotificationType;

  /**  */
  title?: string;

  /**  */
  message?: string;

  /**  */
  link?: string;

  /**  */
  isRead?: boolean;

  /**  */
  readAt?: Date;

  /**  */
  createdAt?: Date;

  /**  */
  actorName?: string;
}

export interface PageResultNotificationResponseDTO {
  /**  */
  totalCount?: string;

  /**  */
  data?: NotificationResponseDTO[];
}

export interface FolderUpdateRequestDTO {
  /**  */
  folderId?: string;

  /**  */
  folderName?: string;

  /**  */
  description?: string;

  /**  */
  parentFolderId?: string;

  /**  */
  isActive?: boolean;
}

export interface CommonResponseFolderEntity {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: FolderEntity;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface FolderEntity {
  /**  */
  isTrash?: boolean;

  /**  */
  trashedAt?: Date;

  /**  */
  createdBy?: string;

  /**  */
  createdByEmail?: string;

  /**  */
  updateBy?: string;

  /**  */
  updateByEmail?: string;

  /**  */
  isActive?: boolean;

  /**  */
  createdAt?: Date;

  /**  */
  updatedAt?: Date;

  /**  */
  folderId?: string;

  /**  */
  projectId?: string;

  /**  */
  parentFolderId?: string;

  /**  */
  folderName?: string;

  /**  */
  description?: string;

  /**  */
  ancestorIds?: string[];

  /**  */
  level?: number;

  /**  */
  stats?: FolderStats;

  /**  */
  settings?: AccessSettings;
}

export interface FolderStats {
  /**  */
  assetCount?: number;

  /**  */
  subfoldersCount?: number;

  /**  */
  pendingReviewsCount?: number;
}

export interface CommonResponseFolderArchiveResponseDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: FolderArchiveResponseDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface FolderArchiveResponseDTO {
  /**  */
  archivedFolderIds?: string[];

  /**  */
  archivedAssetIds?: string[];
}

export interface FolderFilterRequestDTO {
  /**  */
  projectId?: string;

  /**  */
  parentFolderId?: string;

  /**  */
  folderName?: string;

  /**  */
  isActive?: boolean;

  /**  */
  isTrash?: boolean;
}

export interface PageRequestDtoFolderFilterRequestDTO {
  /**  */
  maxResultCount?: number;

  /**  */
  skipCount?: number;

  /**  */
  sorting?: string;

  /**  */
  filter?: FolderFilterRequestDTO;
}

export interface CommonResponsePageResultFolderListItemDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: PageResultFolderListItemDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface FolderListItemDTO {
  /**  */
  isTrash?: boolean;

  /**  */
  trashedAt?: Date;

  /**  */
  createdBy?: string;

  /**  */
  createdByEmail?: string;

  /**  */
  updateBy?: string;

  /**  */
  updateByEmail?: string;

  /**  */
  isActive?: boolean;

  /**  */
  createdAt?: Date;

  /**  */
  updatedAt?: Date;

  /**  */
  folderId?: string;

  /**  */
  projectId?: string;

  /**  */
  parentFolderId?: string;

  /**  */
  folderName?: string;

  /**  */
  description?: string;

  /**  */
  ancestorIds?: string[];

  /**  */
  level?: number;

  /**  */
  stats?: FolderStats;

  /**  */
  settings?: AccessSettings;

  /**  */
  myRole?: AccessRole;

  /**  */
  hasLink?: boolean;

  /**  */
  hasDirectGrants?: boolean;
}

export interface PageResultFolderListItemDTO {
  /**  */
  totalCount?: string;

  /**  */
  data?: FolderListItemDTO[];
}

export interface FolderDownloadRequestDTO {
  /**  */
  projectId?: string;

  /**  */
  folderId?: string;
}

export interface CommonResponseFolderDownloadCheckDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: FolderDownloadCheckDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface Entry {
  /**  */
  path?: string;

  /**  */
  directory?: boolean;

  /**  */
  locked?: boolean;

  /**  */
  size?: string;
}

export interface FolderDownloadCheckDTO {
  /**  */
  rootName?: string;

  /**  */
  fileCount?: number;

  /**  */
  totalBytes?: string;

  /**  */
  skippedCount?: number;

  /**  */
  entries?: Entry[];
}

export interface SelectionDownloadRequestDTO {
  /**  */
  projectId?: string;

  /**  */
  assetIds?: string[];

  /**  */
  folderIds?: string[];
}

export interface FolderTreeCreateRequestDTO {
  /**  */
  projectId?: string;

  /**  */
  parentFolderId?: string;

  /**  */
  rootFolderName?: string;

  /**  */
  folders?: FolderTreeNodeDTO[];
}

export interface FolderTreeNodeDTO {
  /**  */
  clientFolderKey?: string;

  /**  */
  folderName?: string;

  /**  */
  relativeFolderPath?: string;

  /**  */
  parentRelativeFolderPath?: string;

  /**  */
  level?: number;
}

export interface CommonResponseFolderTreeCreateResponseDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: FolderTreeCreateResponseDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface FolderTreeCreateResponseDTO {
  /**  */
  folderUploadSessionId?: string;

  /**  */
  projectId?: string;

  /**  */
  rootFolderId?: string;

  /**  */
  createdFolders?: FolderTreeMappingDTO[];

  /**  */
  existingFolders?: FolderTreeMappingDTO[];

  /**  */
  folderMappings?: FolderTreeMappingDTO[];
}

export interface FolderTreeMappingDTO {
  /**  */
  clientFolderKey?: string;

  /**  */
  relativeFolderPath?: string;

  /**  */
  folderId?: string;

  /**  */
  parentFolderId?: string;

  /**  */
  status?: string;
}

export interface FolderCreateRequestDTO {
  /**  */
  projectId?: string;

  /**  */
  parentFolderId?: string;

  /**  */
  folderName?: string;

  /**  */
  description?: string;
}

export interface MetadataUpdateRequestDto {
  /**  */
  fileName?: string;

  /**  */
  timeToLive?: number;

  /**  */
  isTrash?: boolean;

  /**  */
  publicPermission?: ObjectPermission;

  /**  */
  visibility?: ObjectVisibility;

  /**  */
  userFilePermissions?: UserFilePermission[];
}

export interface UserFilePermission {
  /**  */
  userId?: string;

  /**  */
  email?: string;

  /**  */
  permissionList?: ObjectPermission[];
}

export interface CommonResponseMetadataEntity {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: MetadataEntity;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface MediaInfo {
  /**  */
  durationMs?: number;

  /**  */
  width?: number;

  /**  */
  height?: number;

  /**  */
  frameRate?: number;

  /**  */
  codec?: string;

  /**  */
  colorSpace?: string;

  /**  */
  hasAlpha?: string;
}

export interface MetadataEntity {
  /**  */
  fileId?: string;

  /**  */
  fileName?: string;

  /**  */
  objectName?: string;

  /**  */
  assetId?: string;

  /**  */
  projectId?: string;

  /**  */
  downloadFileName?: string;

  /**  */
  versionNumber?: number;

  /**  */
  mediaType?: MediaType;

  /**  */
  changeNote?: string;

  /**  */
  mimeType?: string;

  /**  */
  fileSize?: string;

  /**  */
  compressionAlgo?: string;

  /**  */
  uploadId?: string;

  /**  */
  shareToken?: string;

  /**  */
  thumbnailUrl?: string;

  /**  */
  status?: UploadStatus;

  /**  */
  processingStatus?: ProcessingStatus;

  /**  */
  processingError?: string;

  /**  */
  currentJobId?: string;

  /**  */
  processingAttemptId?: string;

  /**  */
  processingStartAt?: Date;

  /**  */
  processingCompleteAt?: Date;

  /**  */
  mediaInfo?: MediaInfo;

  /**  */
  ownerId?: string;

  /**  */
  ownerEmail?: string;

  /**  */
  timeToLive?: number;

  /**  */
  isActive?: boolean;

  /**  */
  isTrash?: boolean;

  /**  */
  trashedAt?: Date;

  /**  */
  renditionCount?: number;

  /**  */
  creationTimestamp?: Date;

  /**  */
  modificationTimestamp?: Date;
}

export interface EmailSenderRequestDto {
  /**  */
  toEmail?: string;

  /**  */
  objectPermission?: ObjectPermission[];

  /**  */
  uploadLink?: string;

  /**  */
  objectName?: string;

  /**  */
  type?: EmailType;

  /**  */
  locale?: string;

  /**  */
  dedupKey?: string;
}

export interface PageRequestDtoUserFileFilterPageRequestDto {
  /**  */
  maxResultCount?: number;

  /**  */
  skipCount?: number;

  /**  */
  sorting?: string;

  /**  */
  filter?: UserFileFilterPageRequestDto;
}

export interface UserFileFilterPageRequestDto {
  /**  */
  mimeType?: string;

  /**  */
  status?: UploadStatus;

  /**  */
  isActive?: boolean;

  /**  */
  isTrash?: boolean;

  /**  */
  isIncludeSharedFile?: boolean;

  /**  */
  creationTimestampStartDate?: Date;

  /**  */
  creationTimestampEndDate?: Date;
}

export interface CommonResponsePageResultMetadataEntity {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: PageResultMetadataEntity;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface PageResultMetadataEntity {
  /**  */
  totalCount?: string;

  /**  */
  data?: MetadataEntity[];
}

export interface AbortUploadRequestDto {
  /**  */
  uploadId?: string;

  /**  */
  objectName?: string;
}

export interface CompleteUploadRequest {
  /**  */
  objectName?: string;

  /**  */
  uploadId?: string;

  /**  */
  assetId?: string;

  /**  */
  parts?: PartInfo[];
}

export interface PartInfo {
  /**  */
  partNumber?: number;

  /**  */
  etag?: string;
}

export interface MetadataDTO {
  /**  */
  fileName?: string;

  /**  */
  objectName?: string;

  /**  */
  mimeType?: string;

  /**  */
  fileSize?: string;

  /**  */
  compressionAlgo?: string;

  /**  */
  timeToLive?: number;
}

export interface CommonResponseInitiateUploadResponseDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: InitiateUploadResponseDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface InitiateUploadResponseDto {
  /**  */
  uploadId?: string;

  /**  */
  partUrl?: object;
}

export interface DownloadFileRequestDto {
  /**  */
  fileId?: string;

  /**  */
  objectName?: string;

  /**  */
  downloadFileName?: string;
}

export interface CommonResponseDownloadFileResponseDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: DownloadFileResponseDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface DownloadFileResponseDto {
  /**  */
  url?: string;

  /**  */
  fileSize?: string;

  /**  */
  fileName?: string;

  /**  */
  mimeType?: string;

  /**  */
  contentType?: string;
}

export interface MediaInfoDto {
  /**  */
  durationMs?: number;

  /**  */
  width?: number;

  /**  */
  height?: number;

  /**  */
  frameRate?: number;

  /**  */
  codec?: string;

  /**  */
  colorSpace?: string;

  /**  */
  hasAlpha?: string;
}

export interface VersionUpdateRequestDto {
  /**  */
  assetId?: string;

  /**  */
  versionNumber?: number;

  /**  */
  downloadFileName?: string;

  /**  */
  visibility?: ObjectVisibility;

  /**  */
  publicPermission?: ObjectPermission;

  /**  */
  processingStatus?: ProcessingStatus;

  /**  */
  processingError?: string;

  /**  */
  mediaInfo?: MediaInfoDto;
}

export interface PageRequestDtoVersionFilterRequestDto {
  /**  */
  maxResultCount?: number;

  /**  */
  skipCount?: number;

  /**  */
  sorting?: string;

  /**  */
  filter?: VersionFilterRequestDto;
}

export interface VersionFilterRequestDto {
  /**  */
  assetId?: string;

  /**  */
  includeTrash?: boolean;

  /**  */
  status?: UploadStatus;

  /**  */
  processingStatus?: ProcessingStatus;
}

export interface AssetCreateRequestDto {
  /**  */
  projectId?: string;

  /**  */
  folderId?: string;

  /**  */
  description?: string;

  /**  */
  fileName?: string;

  /**  */
  mimeType?: string;

  /**  */
  fileSize?: string;

  /**  */
  mediaType?: MediaType;

  /**  */
  compressionAlgo?: string;

  /**  */
  timeToLive?: number;

  /**  */
  assetId?: string;

  /**  */
  changeNote?: string;

  /**  */
  assetStatus?: AssetStatus;
}

export interface AssetCreateResponseDto {
  /**  */
  asset?: AssetEntity;

  /**  */
  version?: MetadataEntity;

  /**  */
  upload?: UploadSessionInitResponseDto;
}

export interface AssetEntity {
  /**  */
  isTrash?: boolean;

  /**  */
  trashedAt?: Date;

  /**  */
  createdBy?: string;

  /**  */
  createdByEmail?: string;

  /**  */
  updateBy?: string;

  /**  */
  updateByEmail?: string;

  /**  */
  isActive?: boolean;

  /**  */
  createdAt?: Date;

  /**  */
  updatedAt?: Date;

  /**  */
  assetId?: string;

  /**  */
  assetName?: string;

  /**  */
  description?: string;

  /**  */
  projectId?: string;

  /**  */
  folderId?: string;

  /**  */
  ownerId?: string;

  /**  */
  ownerEmail?: string;

  /**  */
  mediaType?: MediaType;

  /**  */
  versionCount?: number;

  /**  */
  assetStatus?: AssetStatus;

  /**  */
  latestReviewSessionId?: string;

  /**  */
  shareToken?: string;

  /**  */
  shareExpiry?: Date;
}

export interface CommonResponseAssetCreateResponseDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AssetCreateResponseDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface UploadSessionInitResponseDto {
  /**  */
  sessionId?: string;

  /**  */
  uploadMode?: UploadMode;

  /**  */
  partSize?: string;

  /**  */
  partCount?: number;

  /**  */
  declaredSize?: string;

  /**  */
  urls?: object;

  /**  */
  urlExpiresAt?: Date;

  /**  */
  expiresAt?: Date;

  /**  */
  hardExpiresAt?: Date;
}

export interface AssetUpdateRequestDto {
  /**  */
  assetId?: string;

  /**  */
  assetName?: string;

  /**  */
  description?: string;

  /**  */
  shareExpiry?: Date;

  /**  */
  regenerateShareToken?: boolean;
}

export interface CommonResponseAssetEntity {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AssetEntity;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface AssetMoveRequestDto {
  /**  */
  assetId?: string;

  /**  */
  targetFolderId?: string;
}

export interface AssetFilterRequestDto {
  /**  */
  projectId?: string;

  /**  */
  folderId?: string;

  /**  */
  mediaType?: MediaType;

  /**  */
  assetStatus?: AssetStatus;

  /**  */
  ownerId?: string;

  /**  */
  keyword?: string;

  /**  */
  isActive?: boolean;

  /**  */
  isTrash?: boolean;
}

export interface PageRequestDtoAssetFilterRequestDto {
  /**  */
  maxResultCount?: number;

  /**  */
  skipCount?: number;

  /**  */
  sorting?: string;

  /**  */
  filter?: AssetFilterRequestDto;
}

export interface AssetSummaryDto {
  /**  */
  asset?: AssetEntity;

  /**  */
  latestVersion?: MetadataEntity;
}

export interface CommonResponsePageResultAssetSummaryDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: PageResultAssetSummaryDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface PageResultAssetSummaryDto {
  /**  */
  totalCount?: string;

  /**  */
  data?: AssetSummaryDto[];
}

export interface AnnotationIdDTO {
  /**  */
  annotationId?: string;
}

export interface AnnotationBody {
  /**  */
  body?: string;

  /**  */
  userMentions?: UserMention[];
}

export interface AnnotationTimeCode {
  /**  */
  startMs?: string;

  /**  */
  endMs?: string;
}

export interface AnnotationsEntity {
  /**  */
  isTrash?: boolean;

  /**  */
  trashedAt?: Date;

  /**  */
  createdBy?: string;

  /**  */
  createdByEmail?: string;

  /**  */
  updateBy?: string;

  /**  */
  updateByEmail?: string;

  /**  */
  isActive?: boolean;

  /**  */
  createdAt?: Date;

  /**  */
  updatedAt?: Date;

  /**  */
  annotationId?: string;

  /**  */
  assetId?: string;

  /**  */
  versionNumber?: number;

  /**  */
  commentBody?: AnnotationBody;

  /**  */
  authorId?: string;

  /**  */
  mediaType?: MediaType;

  /**  */
  timeCode?: AnnotationTimeCode;

  /**  */
  frameNumber?: number;

  /**  */
  region?: ShapeInfo[];

  /**  */
  coordSpace?: string;

  /**  */
  status?: AnnotationStatus;

  /**  */
  resolvedAt?: Date;

  /**  */
  resolvedBy?: string;

  /**  */
  threadId?: string;

  /**  */
  parentCommentId?: string;

  /**  */
  threadRootId?: string;

  /**  */
  replyCount?: number;

  /**  */
  authorName?: string;
}

export interface CommonResponseAnnotationsEntity {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AnnotationsEntity;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface ShapeInfo {
  /**  */
  shapeId?: string;

  /**  */
  shape?: Shape;

  /**  */
  x?: number;

  /**  */
  y?: number;

  /**  */
  width?: number;

  /**  */
  height?: number;

  /**  */
  radius?: number;

  /**  */
  x2?: number;

  /**  */
  y2?: number;

  /**  */
  text?: string;

  /**  */
  fontSize?: number;

  /**  */
  stroke?: string;

  /**  */
  strokeColor?: string;

  /**  */
  strokeWidth?: number;

  /**  */
  fillColor?: string;
}

export interface UserMention {
  /**  */
  userId?: string;

  /**  */
  userName?: string;

  /**  */
  start?: number;

  /**  */
  end?: number;
}

export interface AnnotationEditDTO {
  /**  */
  annotationId?: string;

  /**  */
  commentBody?: AnnotationBody;

  /**  */
  region?: ShapeInfo[];
}

export interface AnnotationCreateDTO {
  /**  */
  assetId?: string;

  /**  */
  versionNumber?: number;

  /**  */
  commentBody?: AnnotationBody;

  /**  */
  mediaType?: MediaType;

  /**  */
  region?: ShapeInfo[];

  /**  */
  coordSpace?: string;

  /**  */
  timeCode?: AnnotationTimeCode;

  /**  */
  frameNumber?: number;

  /**  */
  parentCommentId?: string;
}

export interface AdminCreateUserRequestDto {
  /**  */
  email?: string;

  /**  */
  publicUserName?: string;

  /**  */
  password?: string;

  /**  */
  sa?: boolean;

  /**  */
  adminRoleIds?: string[];
}

export interface AdminUserFilterDto {
  /**  */
  searchText?: string;

  /**  */
  role?: UserGrantedRole;

  /**  */
  enabled?: boolean;

  /**  */
  provider?: AuthProvider;

  /**  */
  adminSide?: boolean;

  /**  */
  adminRoleId?: string;
}

export interface PageRequestDtoAdminUserFilterDto {
  /**  */
  maxResultCount?: number;

  /**  */
  skipCount?: number;

  /**  */
  sorting?: string;

  /**  */
  filter?: AdminUserFilterDto;
}

export interface CommonResponsePageResultAdminUserRowDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: PageResultAdminUserRowDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface PageResultAdminUserRowDto {
  /**  */
  totalCount?: string;

  /**  */
  data?: AdminUserRowDto[];
}

export interface CommonResponseAdminSettingItemDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AdminSettingItemDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface AdminSmtpTestDto {
  /**  */
  host?: string;

  /**  */
  port?: number;

  /**  */
  security?: string;

  /**  */
  username?: string;

  /**  */
  password?: string;

  /**  */
  fromAddress?: string;

  /**  */
  fromDisplayName?: string;

  /**  */
  toEmail?: string;
}

export interface AdminMailTestResultDto {
  /**  */
  ok?: boolean;

  /**  */
  latencyMs?: string;

  /**  */
  error?: string;
}

export interface CommonResponseAdminMailTestResultDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AdminMailTestResultDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface AdminMailTestRequestDto {
  /**  */
  mode?: string;

  /**  */
  toEmail?: string;
}

export interface AdminRoleFilterDto {
  /**  */
  searchText?: string;
}

export interface PageRequestDtoAdminRoleFilterDto {
  /**  */
  maxResultCount?: number;

  /**  */
  skipCount?: number;

  /**  */
  sorting?: string;

  /**  */
  filter?: AdminRoleFilterDto;
}

export interface AdminRoleRowDto {
  /**  */
  id?: string;

  /**  */
  code?: string;

  /**  */
  name?: string;

  /**  */
  description?: string;

  /**  */
  userCount?: string;
}

export interface CommonResponsePageResultAdminRoleRowDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: PageResultAdminRoleRowDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface PageResultAdminRoleRowDto {
  /**  */
  totalCount?: string;

  /**  */
  data?: AdminRoleRowDto[];
}

export interface AdminNodeDrainRequestDto {
  /**  */
  draining?: boolean;
}

export interface AdminNodeDto {
  /**  */
  nodeId?: string;

  /**  */
  service?: string;

  /**  */
  kind?: string;

  /**  */
  host?: string;

  /**  */
  pid?: string;

  /**  */
  cores?: number;

  /**  */
  startedAt?: Date;

  /**  */
  lastSeenAt?: Date;

  /**  */
  status?: string;

  /**  */
  draining?: boolean;

  /**  */
  cpu?: Cpu;

  /**  */
  memory?: Memory;

  /**  */
  workspaceFreeBytes?: string;

  /**  */
  worker?: Worker;

  /**  */
  samples?: Sample[];

  /**  */
  runningJobs?: AdminNodeRunningJobDto[];
}

export interface AdminNodeRunningJobDto {
  /**  */
  jobId?: string;

  /**  */
  jobType?: string;

  /**  */
  percent?: number;

  /**  */
  currentStep?: string;

  /**  */
  startedAt?: Date;
}

export interface CommonResponseAdminNodeDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AdminNodeDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface Cpu {
  /**  */
  system?: number;

  /**  */
  process?: number;

  /**  */
  children?: number;
}

export interface Memory {
  /**  */
  heapUsed?: string;

  /**  */
  heapMax?: string;

  /**  */
  systemTotal?: string;

  /**  */
  systemFree?: string;
}

export interface Sample {
  /**  */
  t?: Date;

  /**  */
  sys?: number;

  /**  */
  proc?: number;

  /**  */
  child?: number;

  /**  */
  heap?: string;
}

export interface Worker {
  /**  */
  jobTypes?: string[];

  /**  */
  bulkheadName?: string;

  /**  */
  maxConcurrent?: number;

  /**  */
  inUse?: number;
}

export interface AdminEmailPreviewRequestDto {
  /**  */
  code?: string;

  /**  */
  subject?: string;

  /**  */
  body?: string;
}

export interface AdminEmailPreviewDto {
  /**  */
  subject?: string;

  /**  */
  body?: string;
}

export interface CommonResponseAdminEmailPreviewDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AdminEmailPreviewDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface GrantRequestDTO {
  /**  */
  email?: string;

  /**  */
  role?: string;
}

export interface CommonResponseJoinLinkResponseDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: JoinLinkResponseDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface JoinLinkResponseDTO {
  /**  */
  projectId?: string;

  /**  */
  folderId?: string;
}

export interface CommonResponseListMediaRenditionEntity {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: MediaRenditionEntity[];

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface MediaRenditionEntity {
  /**  */
  isTrash?: boolean;

  /**  */
  trashedAt?: Date;

  /**  */
  createdBy?: string;

  /**  */
  createdByEmail?: string;

  /**  */
  updateBy?: string;

  /**  */
  updateByEmail?: string;

  /**  */
  isActive?: boolean;

  /**  */
  createdAt?: Date;

  /**  */
  updatedAt?: Date;

  /**  */
  renditionId?: string;

  /**  */
  metadataId?: string;

  /**  */
  versionNumber?: number;

  /**  */
  assetId?: string;

  /**  */
  renditionType?: RenditionType;

  /**  */
  profile?: string;

  /**  */
  manifestKey?: string;

  /**  */
  segmentPathPrefix?: string;

  /**  */
  bandwidth?: string;

  /**  */
  resolution?: RenditionResolution;

  /**  */
  thumbnailCount?: number;

  /**  */
  intervalMs?: string;

  /**  */
  spriteKey?: string;

  /**  */
  spriteMetadataKey?: string;

  /**  */
  posterKey?: string;

  /**  */
  posterTimestamp?: string;

  /**  */
  fileSize?: string;

  /**  */
  status?: RenditionStatus;
}

export interface RenditionResolution {
  /**  */
  width?: number;

  /**  */
  height?: number;
}

export interface CommonResponsePlaybackDataResponseDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: PlaybackDataResponseDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface PlaybackDataResponseDto {
  /**  */
  versionNumber?: number;

  /**  */
  assetId?: string;

  /**  */
  processingStatus?: ProcessingStatus;

  /**  */
  manifestKey?: string;

  /**  */
  posterKey?: string;

  /**  */
  spriteKey?: string;

  /**  */
  spriteMetadataKey?: string;

  /**  */
  imageUrl?: string;
}

export interface StreamingResponseBody {}

export interface CommonResponseUploadSessionStatusResponseDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: UploadSessionStatusResponseDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface ReceivedPartDto {
  /**  */
  partNumber?: number;

  /**  */
  size?: string;

  /**  */
  etag?: string;
}

export interface UploadSessionStatusResponseDto {
  /**  */
  sessionId?: string;

  /**  */
  status?: UploadSessionStatus;

  /**  */
  uploadMode?: UploadMode;

  /**  */
  partSize?: string;

  /**  */
  partCount?: number;

  /**  */
  declaredSize?: string;

  /**  */
  receivedParts?: ReceivedPartDto[];

  /**  */
  uploadedBytes?: string;

  /**  */
  expiresAt?: Date;

  /**  */
  hardExpiresAt?: Date;

  /**  */
  resource?: UploadResourceResponseDto;
}

export interface CommonResponseListReviewSessionEntity {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ReviewSessionEntity[];

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface CommonResponseProofLandingResponseDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ProofLandingResponseDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface ProofLandingResponseDto {
  /**  */
  folderName?: string;

  /**  */
  imageCount?: string;

  /**  */
  shareExpiry?: Date;
}

export interface CommonResponsePageResultProofAssetItemDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: PageResultProofAssetItemDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface PageResultProofAssetItemDto {
  /**  */
  totalCount?: string;

  /**  */
  data?: ProofAssetItemDto[];
}

export interface ProofAssetItemDto {
  /**  */
  assetId?: string;

  /**  */
  assetName?: string;

  /**  */
  thumbnailUrl?: string;

  /**  */
  previewUrl?: string;

  /**  */
  width?: number;

  /**  */
  height?: number;
}

export interface CommonResponseProofSelectionDetailDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ProofSelectionDetailDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface ProofSelectionDetailDto {
  /**  */
  selectionId?: string;

  /**  */
  guestName?: string;

  /**  */
  status?: ProofSelectionStatus;

  /**  */
  note?: string;

  /**  */
  submittedAt?: Date;

  /**  */
  items?: ProofSelectionItemDto[];
}

export interface ProofSelectionItemDto {
  /**  */
  assetId?: string;

  /**  */
  assetName?: string;

  /**  */
  thumbnailUrl?: string;

  /**  */
  available?: boolean;
}

export interface CommonResponseProjectStats {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ProjectStats;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface CommonResponseListProjectMemberDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ProjectMemberDTO[];

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface ProjectMemberDTO {
  /**  */
  userId?: string;

  /**  */
  username?: string;

  /**  */
  name?: string;

  /**  */
  avatar?: string;

  /**  */
  role?: AccessRole;
}

export interface AuditLogFilterDTO {
  /**  */
  actorId?: string;

  /**  */
  actorEmail?: string;

  /**  */
  action?: AuditAction;

  /**  */
  fromTimestamp?: Date;

  /**  */
  toTimestamp?: Date;
}

export interface PageRequestDtoAuditLogFilterDTO {
  /**  */
  maxResultCount?: number;

  /**  */
  skipCount?: number;

  /**  */
  sorting?: string;

  /**  */
  filter?: AuditLogFilterDTO;
}

export interface AuditChanges {
  /**  */
  before?: object;

  /**  */
  after?: object;
}

export interface AuditLogEntity {
  /**  */
  isTrash?: boolean;

  /**  */
  trashedAt?: Date;

  /**  */
  createdBy?: string;

  /**  */
  createdByEmail?: string;

  /**  */
  updateBy?: string;

  /**  */
  updateByEmail?: string;

  /**  */
  isActive?: boolean;

  /**  */
  createdAt?: Date;

  /**  */
  updatedAt?: Date;

  /**  */
  logId?: string;

  /**  */
  actorId?: string;

  /**  */
  actorEmail?: string;

  /**  */
  actorType?: AuditActorType;

  /**  */
  action?: AuditAction;

  /**  */
  targetType?: AuditTargetType;

  /**  */
  targetId?: string;

  /**  */
  targetName?: string;

  /**  */
  assetId?: string;

  /**  */
  versionNumber?: number;

  /**  */
  reviewSessionId?: string;

  /**  */
  projectId?: string;

  /**  */
  changes?: AuditChanges;

  /**  */
  requestInfo?: AuditRequestInfo;

  /**  */
  timestamp?: Date;

  /**  */
  expiresAt?: Date;
}

export interface AuditRequestInfo {
  /**  */
  ipAddress?: string;

  /**  */
  userAgent?: string;

  /**  */
  requestId?: string;
}

export interface CommonResponsePageResultAuditLogEntity {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: PageResultAuditLogEntity;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface PageResultAuditLogEntity {
  /**  */
  totalCount?: string;

  /**  */
  data?: AuditLogEntity[];
}

export interface AccessSourceDTO {
  /**  */
  type?: SourceType;

  /**  */
  role?: AccessRole;

  /**  */
  folderId?: string;
}

export interface CommonResponseProjectDetailDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ProjectDetailDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface FolderBreadcrumbItemDTO {
  /**  */
  folderId?: string;

  /**  */
  folderName?: string;

  /**  */
  level?: number;
}

export interface MyAccessDTO {
  /**  */
  role?: AccessRole;

  /**  */
  ownRole?: AccessRole;

  /**  */
  capabilities?: Action[];

  /**  */
  sources?: AccessSourceDTO[];

  /**  */
  viewersCanDownload?: boolean;
}

export interface ProjectDetailDTO {
  /**  */
  isTrash?: boolean;

  /**  */
  trashedAt?: Date;

  /**  */
  createdBy?: string;

  /**  */
  createdByEmail?: string;

  /**  */
  updateBy?: string;

  /**  */
  updateByEmail?: string;

  /**  */
  isActive?: boolean;

  /**  */
  createdAt?: Date;

  /**  */
  updatedAt?: Date;

  /**  */
  projectId?: string;

  /**  */
  projectName?: string;

  /**  */
  projectCode?: string;

  /**  */
  description?: string;

  /**  */
  ownerId?: string;

  /**  */
  ownerEmail?: string;

  /**  */
  category?: string;

  /**  */
  startDate?: Date;

  /**  */
  endDate?: Date;

  /**  */
  collaborators?: ProjectCollaborator[];

  /**  */
  stats?: ProjectStats;

  /**  */
  status?: ProjectStatus;

  /**  */
  settings?: AccessSettings;

  /**  */
  myAccess?: MyAccessDTO;

  /**  */
  accessRoots?: FolderBreadcrumbItemDTO[];
}

export interface CommonResponseProcessingStatusResponseDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ProcessingStatusResponseDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface ProcessingJobProgress {
  /**  */
  percent?: number;

  /**  */
  currentStep?: string;

  /**  */
  estimatedTimeRemainingMs?: string;
}

export interface ProcessingStatusResponseDto {
  /**  */
  versionNumber?: number;

  /**  */
  processingStatus?: ProcessingStatus;

  /**  */
  jobStatus?: ProcessingJobStatus;

  /**  */
  progress?: ProcessingJobProgress;

  /**  */
  errorMessage?: string;
}

export interface SseEmitter {
  /**  */
  timeout?: string;
}

export interface CommonResponseNotificationResponseDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: NotificationResponseDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface CommonResponseListProofSelectionSummaryDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ProofSelectionSummaryDto[];

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface ProofSelectionSummaryDto {
  /**  */
  selectionId?: string;

  /**  */
  guestName?: string;

  /**  */
  status?: ProofSelectionStatus;

  /**  */
  count?: number;

  /**  */
  submittedAt?: Date;

  /**  */
  createdAt?: Date;
}

export interface CommonResponseFolderTreeResponseDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: FolderTreeResponseDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface FolderTreeItemDTO {
  /**  */
  folderId?: string;

  /**  */
  projectId?: string;

  /**  */
  parentFolderId?: string;

  /**  */
  folderName?: string;

  /**  */
  ancestorIds?: string[];

  /**  */
  level?: number;

  /**  */
  stats?: FolderStats;

  /**  */
  myRole?: AccessRole;

  /**  */
  hasLink?: boolean;

  /**  */
  hasDirectGrants?: boolean;
}

export interface FolderTreeResponseDTO {
  /**  */
  projectId?: string;

  /**  */
  tree?: FolderTreeItemDTO[];
}

export interface CommonResponseFolderDetailDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: FolderDetailDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface FolderDetailDTO {
  /**  */
  isTrash?: boolean;

  /**  */
  trashedAt?: Date;

  /**  */
  createdBy?: string;

  /**  */
  createdByEmail?: string;

  /**  */
  updateBy?: string;

  /**  */
  updateByEmail?: string;

  /**  */
  isActive?: boolean;

  /**  */
  createdAt?: Date;

  /**  */
  updatedAt?: Date;

  /**  */
  folderId?: string;

  /**  */
  projectId?: string;

  /**  */
  parentFolderId?: string;

  /**  */
  folderName?: string;

  /**  */
  description?: string;

  /**  */
  ancestorIds?: string[];

  /**  */
  level?: number;

  /**  */
  stats?: FolderStats;

  /**  */
  settings?: AccessSettings;

  /**  */
  myRole?: AccessRole;

  /**  */
  hasLink?: boolean;

  /**  */
  hasDirectGrants?: boolean;

  /**  */
  myAccess?: MyAccessDTO;
}

export interface CommonResponseStorageStatsDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: StorageStatsDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface StorageByMediaTypeDTO {
  /**  */
  mediaType?: string;

  /**  */
  fileCount?: string;

  /**  */
  storageBytes?: number;
}

export interface StorageByProjectDTO {
  /**  */
  projectId?: string;

  /**  */
  projectName?: string;

  /**  */
  fileCount?: string;

  /**  */
  storageBytes?: number;
}

export interface StorageStatsDTO {
  /**  */
  totalStorageBytes?: number;

  /**  */
  byMediaType?: StorageByMediaTypeDTO[];

  /**  */
  byProject?: StorageByProjectDTO[];
}

export interface CommonResponseReviewStatsDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ReviewStatsDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface ReviewByProjectDTO {
  /**  */
  projectId?: string;

  /**  */
  projectName?: string;

  /**  */
  pendingCount?: string;

  /**  */
  approvedCount?: string;

  /**  */
  changesRequestedCount?: string;
}

export interface ReviewStatsDTO {
  /**  */
  pendingCount?: string;

  /**  */
  approvedCount?: string;

  /**  */
  changesRequestedCount?: string;

  /**  */
  noReviewSessionCount?: string;

  /**  */
  byProject?: ReviewByProjectDTO[];
}

export interface CommonResponseListRecentActivityItemDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: RecentActivityItemDTO[];

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface RecentActivityItemDTO {
  /**  */
  logId?: string;

  /**  */
  actorId?: string;

  /**  */
  actorEmail?: string;

  /**  */
  action?: AuditAction;

  /**  */
  targetType?: AuditTargetType;

  /**  */
  targetId?: string;

  /**  */
  targetName?: string;

  /**  */
  assetId?: string;

  /**  */
  projectId?: string;

  /**  */
  timestamp?: Date;
}

export interface CommonResponseDashboardOverviewDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: DashboardOverviewDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface DashboardOverviewDTO {
  /**  */
  totalProjects?: string;

  /**  */
  totalAssets?: string;

  /**  */
  totalFolders?: string;

  /**  */
  totalStorageBytes?: number;
}

export interface AuditLogItemDTO {
  /**  */
  iconType?: string;

  /**  */
  action?: string;

  /**  */
  detail?: string;

  /**  */
  timeAgo?: string;

  /**  */
  actorName?: string;
}

export interface CommonResponsePageResultAuditLogItemDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: PageResultAuditLogItemDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface PageResultAuditLogItemDTO {
  /**  */
  totalCount?: string;

  /**  */
  data?: AuditLogItemDTO[];
}

export interface CommonResponseImageViewDataDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: ImageViewDataDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface DimensionDto {
  /**  */
  width?: number;

  /**  */
  height?: number;
}

export interface ImageViewDataDto {
  /**  */
  assetId?: string;

  /**  */
  previewUrl?: string;

  /**  */
  thumbnailUrl?: string;

  /**  */
  originalUrl?: string;

  /**  */
  mimeType?: string;

  /**  */
  processingStatus?: ProcessingStatus;

  /**  */
  dimensions?: DimensionDto;
}

export interface AssetDetailResponseDto {
  /**  */
  asset?: AssetEntity;

  /**  */
  latestVersion?: MetadataEntity;
}

export interface CommonResponseAssetDetailResponseDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AssetDetailResponseDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface AnnotationSummaryResponse {
  /**  */
  assetId?: string;

  /**  */
  versionNumber?: number;

  /**  */
  totalThreads?: string;

  /**  */
  open?: string;

  /**  */
  resolved?: string;

  /**  */
  archived?: string;

  /**  */
  totalReplies?: string;

  /**  */
  participants?: string[];
}

export interface CommonResponseAnnotationSummaryResponse {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AnnotationSummaryResponse;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface CommonResponseListAnnotationsEntity {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AnnotationsEntity[];

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface AnnotationCountsDTO {
  /**  */
  openCount?: string;

  /**  */
  resolvedCount?: string;
}

export interface CommonResponseAnnotationCountsDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AnnotationCountsDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface AdminUserDetailDto {
  /**  */
  userId?: string;

  /**  */
  email?: string;

  /**  */
  publicUserName?: string;

  /**  */
  roles?: UserGrantedRole[];

  /**  */
  enabled?: boolean;

  /**  */
  emailVerified?: boolean;

  /**  */
  providers?: AuthProvider[];

  /**  */
  createdAt?: Date;

  /**  */
  lastLoginAt?: Date;

  /**  */
  ownedProjectCount?: string;

  /**  */
  fileCount?: string;

  /**  */
  storageBytes?: string;

  /**  */
  sessionsValidAfter?: Date;
}

export interface CommonResponseAdminUserDetailDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AdminUserDetailDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface AdminSettingGroupDto {
  /**  */
  group?: string;

  /**  */
  readOnly?: boolean;

  /**  */
  items?: AdminSettingItemDto[];
}

export interface CommonResponseListAdminSettingGroupDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AdminSettingGroupDto[];

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface AdminPermissionGroupDto {
  /**  */
  group?: string;

  /**  */
  resources?: Resource[];
}

export interface CommonResponseListAdminPermissionGroupDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AdminPermissionGroupDto[];

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface Resource {
  /**  */
  resource?: string;

  /**  */
  permissions?: string[];
}

export interface CommonResponseListAdminNodeDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AdminNodeDto[];

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface AdminEmailTemplateRowDto {
  /**  */
  code?: string;

  /**  */
  name?: string;

  /**  */
  description?: string;

  /**  */
  variables?: string[];

  /**  */
  locales?: LocaleState[];
}

export interface CommonResponseListAdminEmailTemplateRowDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AdminEmailTemplateRowDto[];

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface LocaleState {
  /**  */
  locale?: string;

  /**  */
  overridden?: boolean;

  /**  */
  updatedAt?: Date;

  /**  */
  updatedBy?: string;
}

export interface CommonResponsePeopleResponseDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: PeopleResponseDTO;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface PeopleResponseDTO {
  /**  */
  link?: LinkSettingsDTO;

  /**  */
  direct?: Person[];

  /**  */
  inherited?: Person[];

  /**  */
  viaLink?: Person[];
}

export interface Person {
  /**  */
  userId?: string;

  /**  */
  publicUserName?: string;

  /**  */
  email?: string;

  /**  */
  role?: AccessRole;

  /**  */
  source?: SourceType;

  /**  */
  folderId?: string;

  /**  */
  folderName?: string;
}

export interface CommonResponseListMentionUserDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: MentionUserDTO[];

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface MentionUserDTO {
  /**  */
  userId?: string;

  /**  */
  publicUserName?: string;

  /**  */
  email?: string;
}

export interface CommonResponseListSharedFolderDTO {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: SharedFolderDTO[];

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export interface SharedFolderDTO {
  /**  */
  folderId?: string;

  /**  */
  folderName?: string;

  /**  */
  projectId?: string;

  /**  */
  projectName?: string;

  /**  */
  role?: AccessRole;

  /**  */
  viaLink?: boolean;

  /**  */
  grantedAt?: Date;
}

export interface AbortUploadSessionResponseDto {
  /**  */
  sessionId?: string;

  /**  */
  status?: UploadSessionStatus;

  /**  */
  abortedAt?: Date;
}

export interface CommonResponseAbortUploadSessionResponseDto {
  /**  */
  isSuccessful?: boolean;

  /**  */
  data?: AbortUploadSessionResponseDto;

  /**  */
  code?: string;

  /**  */
  message?: string;
}

export enum AuthProvider {
  'LOCAL' = 'LOCAL',
  'GOOGLE' = 'GOOGLE'
}

export enum UserGrantedRole {
  'ROLE_USER' = 'ROLE_USER',
  'ROLE_SA' = 'ROLE_SA'
}

export enum ShareTokenTime {
  'ONE_DAY' = 'ONE_DAY',
  'ONE_WEEK' = 'ONE_WEEK',
  'ONE_MONTH' = 'ONE_MONTH',
  'ONE_YEAR' = 'ONE_YEAR',
  'UNLIMITED' = 'UNLIMITED'
}

export enum AccessRole {
  'VIEWER' = 'VIEWER',
  'COMMENTER' = 'COMMENTER',
  'EDITOR' = 'EDITOR',
  'MANAGER' = 'MANAGER',
  'OWNER' = 'OWNER'
}

export enum MediaType {
  'IMAGE' = 'IMAGE',
  'VIDEO' = 'VIDEO',
  'DESIGN' = 'DESIGN'
}

export enum ProcessingStatus {
  'PENDING' = 'PENDING',
  'PROCESSING' = 'PROCESSING',
  'READY' = 'READY',
  'FAILED' = 'FAILED'
}

export enum UploadStatus {
  'UPLOADING' = 'UPLOADING',
  'COMPLETED' = 'COMPLETED',
  'FAILED' = 'FAILED'
}

export enum ReviewSessionStatus {
  'DRAFT' = 'DRAFT',
  'IN_REVIEW' = 'IN_REVIEW',
  'REQUEST_CHANGES' = 'REQUEST_CHANGES',
  'APPROVED' = 'APPROVED'
}

export enum ReviewerRole {
  'REVIEWER' = 'REVIEWER',
  'APPROVER' = 'APPROVER'
}

export enum ProjectStatus {
  'ACTIVE' = 'ACTIVE',
  'ARCHIVED' = 'ARCHIVED',
  'COMPLETED' = 'COMPLETED'
}

export enum ItemType {
  'ASSET' = 'ASSET',
  'FOLDER' = 'FOLDER'
}

export enum TransferStatus {
  'OK' = 'OK',
  'SKIPPED' = 'SKIPPED',
  'FAILED' = 'FAILED'
}

export enum NotificationType {
  'NEW_COMMENT' = 'NEW_COMMENT',
  'MENTION' = 'MENTION',
  'STATUS_CHANGE' = 'STATUS_CHANGE',
  'NEW_VERSION' = 'NEW_VERSION',
  'REVIEW_INVITATION' = 'REVIEW_INVITATION',
  'ANNOTATION_RESOLVED' = 'ANNOTATION_RESOLVED',
  'DEADLINE_REMINDER' = 'DEADLINE_REMINDER',
  'PROOF_SUBMITTED' = 'PROOF_SUBMITTED',
  'PROJECT_MEMBER_ADDED' = 'PROJECT_MEMBER_ADDED',
  'COMMENT_REPLY' = 'COMMENT_REPLY',
  'ROLE_CHANGED' = 'ROLE_CHANGED'
}

export enum ObjectPermission {
  'READ' = 'READ',
  'COMMENT' = 'COMMENT',
  'MODIFY' = 'MODIFY'
}

export enum ObjectVisibility {
  'PRIVATE' = 'PRIVATE',
  'PUBLIC' = 'PUBLIC'
}

export enum EmailType {
  'DOWNLOAD_LINK' = 'DOWNLOAD_LINK',
  'GOOGLE_ACCOUNT_LINKED' = 'GOOGLE_ACCOUNT_LINKED'
}

export enum AssetStatus {
  'DRAFT' = 'DRAFT',
  'IN_REVIEW' = 'IN_REVIEW',
  'APPROVED' = 'APPROVED',
  'REQUEST_CHANGES' = 'REQUEST_CHANGES'
}

export enum UploadMode {
  'SINGLE' = 'SINGLE',
  'MULTIPART' = 'MULTIPART'
}

export enum AnnotationStatus {
  'OPEN' = 'OPEN',
  'RESOLVED' = 'RESOLVED',
  'ARCHIVED' = 'ARCHIVED'
}

export enum Shape {
  'RECT' = 'RECT',
  'CIRCLE' = 'CIRCLE',
  'ARROW' = 'ARROW',
  'TEXT' = 'TEXT',
  'DOT' = 'DOT'
}

export enum RenditionStatus {
  'PENDING' = 'PENDING',
  'PROCESSING' = 'PROCESSING',
  'READY' = 'READY',
  'FAILED' = 'FAILED'
}

export enum RenditionType {
  'HLS' = 'HLS',
  'IMAGE_THUMBNAIL' = 'IMAGE_THUMBNAIL',
  'IMAGE_PREVIEW' = 'IMAGE_PREVIEW',
  'SPRITE' = 'SPRITE',
  'WAVEFORM' = 'WAVEFORM',
  'POSTER' = 'POSTER'
}

export enum UploadSessionStatus {
  'INITIATED' = 'INITIATED',
  'UPLOADING' = 'UPLOADING',
  'COMPLETED' = 'COMPLETED',
  'ABORTED' = 'ABORTED',
  'EXPIRED' = 'EXPIRED'
}

export enum ProofSelectionStatus {
  'DRAFT' = 'DRAFT',
  'SUBMITTED' = 'SUBMITTED'
}

export enum AuditAction {
  'CREATE' = 'CREATE',
  'UPDATE' = 'UPDATE',
  'TRASH' = 'TRASH',
  'DELETE' = 'DELETE',
  'STATUS_CHANGE' = 'STATUS_CHANGE',
  'PERMISSION_CHANGE' = 'PERMISSION_CHANGE',
  'LOGIN' = 'LOGIN',
  'LOGOUT' = 'LOGOUT',
  'SHARE' = 'SHARE',
  'DOWNLOAD' = 'DOWNLOAD',
  'UPLOAD_COMPLETE' = 'UPLOAD_COMPLETE',
  'UPLOAD_NEW_VERSION' = 'UPLOAD_NEW_VERSION',
  'RESTORE' = 'RESTORE',
  'USER_CREATED' = 'USER_CREATED',
  'USER_LOCKED' = 'USER_LOCKED',
  'USER_UNLOCKED' = 'USER_UNLOCKED',
  'USER_ROLES_CHANGED' = 'USER_ROLES_CHANGED',
  'SESSIONS_REVOKED' = 'SESSIONS_REVOKED',
  'SETTING_UPDATED' = 'SETTING_UPDATED',
  'SETTING_RESET' = 'SETTING_RESET',
  'TEMPLATE_UPDATED' = 'TEMPLATE_UPDATED',
  'TEMPLATE_RESET' = 'TEMPLATE_RESET',
  'NODE_DRAINED' = 'NODE_DRAINED',
  'ADMIN_ROLE_CREATED' = 'ADMIN_ROLE_CREATED',
  'ADMIN_ROLE_UPDATED' = 'ADMIN_ROLE_UPDATED',
  'ADMIN_ROLE_DELETED' = 'ADMIN_ROLE_DELETED',
  'USER_ADMIN_ROLES_CHANGED' = 'USER_ADMIN_ROLES_CHANGED'
}

export enum AuditActorType {
  'USER' = 'USER',
  'SYSTEM' = 'SYSTEM',
  'API_KEY' = 'API_KEY',
  'ADMIN' = 'ADMIN'
}

export enum AuditTargetType {
  'PROJECT' = 'PROJECT',
  'FOLDER' = 'FOLDER',
  'FILE' = 'FILE',
  'ASSET' = 'ASSET',
  'ANNOTATION' = 'ANNOTATION',
  'COMMENT' = 'COMMENT',
  'REVIEW_SESSION' = 'REVIEW_SESSION',
  'USER' = 'USER',
  'PERMISSION' = 'PERMISSION',
  'SETTING' = 'SETTING',
  'EMAIL_TEMPLATE' = 'EMAIL_TEMPLATE',
  'NODE' = 'NODE',
  'ADMIN_ROLE' = 'ADMIN_ROLE'
}

export enum Action {
  'VIEW' = 'VIEW',
  'VIEW_PEOPLE' = 'VIEW_PEOPLE',
  'DOWNLOAD' = 'DOWNLOAD',
  'COMMENT' = 'COMMENT',
  'REVIEW_DECIDE' = 'REVIEW_DECIDE',
  'UPLOAD' = 'UPLOAD',
  'EDIT' = 'EDIT',
  'TRASH' = 'TRASH',
  'DELETE_PERMANENT' = 'DELETE_PERMANENT',
  'CREATE_REVIEW' = 'CREATE_REVIEW',
  'VIEW_PROOF_SELECTIONS' = 'VIEW_PROOF_SELECTIONS',
  'INVITE' = 'INVITE',
  'MANAGE_ACCESS' = 'MANAGE_ACCESS',
  'MANAGE_SETTINGS' = 'MANAGE_SETTINGS',
  'VIEW_AUDIT_LOG' = 'VIEW_AUDIT_LOG',
  'MANAGE_PROJECT' = 'MANAGE_PROJECT',
  'ARCHIVE_PROJECT' = 'ARCHIVE_PROJECT'
}

export enum SourceType {
  'OWNER' = 'OWNER',
  'PROJECT' = 'PROJECT',
  'FOLDER' = 'FOLDER',
  'LINK' = 'LINK'
}

export enum ProcessingJobStatus {
  'PENDING' = 'PENDING',
  'PROCESSING' = 'PROCESSING',
  'COMPLETED' = 'COMPLETED',
  'FAILED' = 'FAILED',
  'CANCELLED' = 'CANCELLED',
  'DEAD_LETTER' = 'DEAD_LETTER'
}
