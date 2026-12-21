import {
  type FolderUpdateRequestDTO,
  type CommonResponseFolderEntity,
  type FolderEntity,
  type FolderStats,
  type AccessSettings,
  type CommonResponseFolderArchiveResponseDTO,
  type FolderArchiveResponseDTO,
  type PageRequestDtoFolderFilterRequestDTO,
  type FolderFilterRequestDTO,
  type CommonResponsePageResultFolderListItemDTO,
  type PageResultFolderListItemDTO,
  type FolderListItemDTO,
  type AccessRole,
  type FolderDownloadRequestDTO,
  type CommonResponseFolderDownloadCheckDTO,
  type FolderDownloadCheckDTO,
  type Entry,
  type SelectionDownloadRequestDTO,
  type FolderTreeCreateRequestDTO,
  type FolderTreeNodeDTO,
  type CommonResponseFolderTreeCreateResponseDTO,
  type FolderTreeCreateResponseDTO,
  type FolderTreeMappingDTO,
  type FolderCreateRequestDTO,
  type CommonResponseFolderTreeResponseDTO,
  type FolderTreeResponseDTO,
  type FolderTreeItemDTO,
  type CommonResponseFolderDetailDTO,
  type FolderDetailDTO,
  type MyAccessDTO,
  type Action,
  type AccessSourceDTO,
  type SourceType,
  type CommonResponseString,
  type IList,
  type List,
  type IListResult,
  type ListResultDto,
  type IPagedResult,
  type PagedResultDto,
  type Dictionary,
  type IDictionary,
  type IRequestOptions,
  type IRequestConfig,
  getConfigs,
  axios,
  basePath
} from './index.defs';

export class FolderControllerService {
  /** Generate by swagger-axios-codegen */
  // @ts-nocheck
  /* eslint-disable */

  /**
   *
   */
  static updateDetail(
    params: {
      /** requestBody */
      body?: FolderUpdateRequestDTO;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponseFolderEntity> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/folder/update-detail';

      const configs: IRequestConfig = getConfigs('post', 'application/json', url, options);

      let data = params.body;

      configs.data = data;

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static restoreFromTrash(
    params: {
      /**  */
      folderId: string;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponseFolderEntity> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/folder/restore-from-trash/{folderId}';
      url = url.replace('{folderId}', params['folderId'] + '');

      const configs: IRequestConfig = getConfigs('post', 'application/json', url, options);

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static moveToTrash(
    params: {
      /**  */
      folderId: string;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponseFolderArchiveResponseDTO> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/folder/move-to-trash/{folderId}';
      url = url.replace('{folderId}', params['folderId'] + '');

      const configs: IRequestConfig = getConfigs('post', 'application/json', url, options);

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static getTrash(
    params: {
      /** requestBody */
      body?: PageRequestDtoFolderFilterRequestDTO;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponsePageResultFolderListItemDTO> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/folder/get-trash';

      const configs: IRequestConfig = getConfigs('post', 'application/json', url, options);

      let data = params.body;

      configs.data = data;

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static getPage(
    params: {
      /** requestBody */
      body?: PageRequestDtoFolderFilterRequestDTO;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponsePageResultFolderListItemDTO> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/folder/get-page';

      const configs: IRequestConfig = getConfigs('post', 'application/json', url, options);

      let data = params.body;

      configs.data = data;

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static check(
    params: {
      /** requestBody */
      body?: FolderDownloadRequestDTO;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponseFolderDownloadCheckDTO> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/folder/download-zip/check';

      const configs: IRequestConfig = getConfigs('post', 'application/json', url, options);

      let data = params.body;

      configs.data = data;

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static checkSelection(
    params: {
      /** requestBody */
      body?: SelectionDownloadRequestDTO;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponseFolderDownloadCheckDTO> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/folder/download-zip/check-selection';

      const configs: IRequestConfig = getConfigs('post', 'application/json', url, options);

      let data = params.body;

      configs.data = data;

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static createTree(
    params: {
      /** requestBody */
      body?: FolderTreeCreateRequestDTO;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponseFolderTreeCreateResponseDTO> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/folder/create-tree';

      const configs: IRequestConfig = getConfigs('post', 'application/json', url, options);

      let data = params.body;

      configs.data = data;

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static createNew(
    params: {
      /** requestBody */
      body?: FolderCreateRequestDTO;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponseFolderEntity> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/folder/create-new';

      const configs: IRequestConfig = getConfigs('post', 'application/json', url, options);

      let data = params.body;

      configs.data = data;

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static getTree(
    params: {
      /**  */
      projectId: string;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponseFolderTreeResponseDTO> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/folder/get-tree/{projectId}';
      url = url.replace('{projectId}', params['projectId'] + '');

      const configs: IRequestConfig = getConfigs('get', 'application/json', url, options);

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static getById(
    params: {
      /**  */
      folderId: string;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponseFolderDetailDTO> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/folder/get-by-id/{folderId}';
      url = url.replace('{folderId}', params['folderId'] + '');

      const configs: IRequestConfig = getConfigs('get', 'application/json', url, options);

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static downloadZip(
    params: {
      /**  */
      projectId: string;
      /**  */
      folderId?: string;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<any> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/folder/download-zip';

      const configs: IRequestConfig = getConfigs('get', 'application/json', url, options);
      configs.params = { projectId: params['projectId'], folderId: params['folderId'] };

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static selection(
    params: {
      /**  */
      projectId: string;
      /**  */
      assetIds?: any | null[];
      /**  */
      folderIds?: any | null[];
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<any> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/folder/download-zip/selection';

      const configs: IRequestConfig = getConfigs('get', 'application/json', url, options);
      configs.params = { projectId: params['projectId'], assetIds: params['assetIds'], folderIds: params['folderIds'] };

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static delete(
    params: {
      /**  */
      folderId: string;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponseString> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/folder/delete/{folderId}';
      url = url.replace('{folderId}', params['folderId'] + '');

      const configs: IRequestConfig = getConfigs('delete', 'application/json', url, options);

      axios(configs, resolve, reject);
    });
  }
}
