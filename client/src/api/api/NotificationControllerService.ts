import {
  type CommonResponseBoolean,
  type CommonResponseLong,
  type PageRequestDtoMyNotificationFilterDTO,
  type MyNotificationFilterDTO,
  type CommonResponsePageResultNotificationResponseDTO,
  type PageResultNotificationResponseDTO,
  type NotificationResponseDTO,
  type NotificationType,
  type CommonResponseNotificationResponseDTO,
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

export class NotificationControllerService {
  /** Generate by swagger-axios-codegen */
  // @ts-nocheck
  /* eslint-disable */

  /**
   *
   */
  static read(
    params: {
      /**  */
      notificationId: string;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponseBoolean> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/notification/{notificationId}/read';
      url = url.replace('{notificationId}', params['notificationId'] + '');

      const configs: IRequestConfig = getConfigs('post', 'application/json', url, options);

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static readAll(options: IRequestOptions = {}): Promise<CommonResponseLong> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/notification/read-all';

      const configs: IRequestConfig = getConfigs('post', 'application/json', url, options);

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static getMyPaged(
    params: {
      /** requestBody */
      body?: PageRequestDtoMyNotificationFilterDTO;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponsePageResultNotificationResponseDTO> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/notification/get-my-paged';

      const configs: IRequestConfig = getConfigs('post', 'application/json', url, options);

      let data = params.body;

      configs.data = data;

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static unreadCount(options: IRequestOptions = {}): Promise<CommonResponseLong> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/notification/unread-count';

      const configs: IRequestConfig = getConfigs('get', 'application/json', url, options);

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static stream(options: IRequestOptions = {}): Promise<any> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/notification/stream';

      const configs: IRequestConfig = getConfigs('get', 'application/json', url, options);

      axios(configs, resolve, reject);
    });
  }
  /**
   *
   */
  static mine(
    params: {
      /**  */
      notificationId: string;
    } = {} as any,
    options: IRequestOptions = {}
  ): Promise<CommonResponseNotificationResponseDTO> {
    return new Promise((resolve, reject) => {
      let url = basePath + '/api/notification/mine/{notificationId}';
      url = url.replace('{notificationId}', params['notificationId'] + '');

      const configs: IRequestConfig = getConfigs('get', 'application/json', url, options);

      axios(configs, resolve, reject);
    });
  }
}
