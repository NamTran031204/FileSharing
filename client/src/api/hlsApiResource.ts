import { API_BASE } from './baseApi';
import type Hls from 'hls.js';

export function buildHlsManifestUrl(assetId: string, versionNumber: number): string {
  return `${API_BASE}/versions/${assetId}/${versionNumber}/hls/manifest`;
}

// Gui cookie httpOnly cho moi request toi backend (manifest va segment deu qua backend, khong MinIO).
export function createHlsXhrSetup(): NonNullable<ConstructorParameters<typeof Hls>[0]>['xhrSetup'] {
  return (xhr: XMLHttpRequest) => {
    xhr.withCredentials = true;
  };
}
