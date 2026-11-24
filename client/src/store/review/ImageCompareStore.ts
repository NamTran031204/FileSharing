import { action, makeObservable, observable, runInAction } from 'mobx';
import type { ImageViewDataDto } from '../../api/api/index.defs';
import { ImageDataControllerService } from '../../api/api/ImageDataControllerService';
import i18n from '../../i18n';

export type CompareMode = 'swipe' | 'side';
export type CompareSide = 'A' | 'B';

interface SideState {
  version: number | null;
  data: ImageViewDataDto | null;
  isLoading: boolean;
  error: string | null;
}

const emptySide = (): SideState => ({ version: null, data: null, isLoading: false, error: null });

/**
 * Trang thai so sanh 2 version anh ngay trong preview.
 * Moi ben (A/B) tai ImageViewDataDto cua version rieng qua image-data?versionNumber=.
 */
export class ImageCompareStore {
  isActive = false;
  mode: CompareMode = 'swipe';
  a: SideState = emptySide();
  b: SideState = emptySide();

  private assetId = '';
  // token theo ben de bo ket qua cu khi ben do da doi version
  private tokens: Record<CompareSide, number> = { A: 0, B: 0 };

  constructor() {
    makeObservable<ImageCompareStore, 'applySide'>(this, {
      isActive: observable,
      mode: observable,
      a: observable,
      b: observable,
      open: action,
      close: action,
      toggle: action,
      setMode: action,
      setVersion: action,
      swap: action,
      reset: action,
      applySide: action,
    });
  }

  side(side: CompareSide): SideState {
    return side === 'A' ? this.a : this.b;
  }

  /** Mo so sanh: A = version dang xem, B = version lien truoc (dang xem version nho nhat thi lay version ke tiep). */
  open(assetId: string, currentVersion: number, versionNumbers: number[]): void {
    const sorted = [...versionNumbers].sort((x, y) => x - y);
    if (sorted.length < 2) return;
    const idx = sorted.indexOf(currentVersion);
    const base = idx < 0 ? sorted.length - 1 : idx;
    const aVersion = sorted[base];
    const bVersion = base > 0 ? sorted[base - 1] : sorted[base + 1];

    this.assetId = assetId;
    this.isActive = true;
    this.mode = 'swipe';
    this.a = { ...emptySide(), version: aVersion };
    this.b = { ...emptySide(), version: bVersion };
    void this.load('A');
    void this.load('B');
  }

  close(): void {
    this.isActive = false;
    this.tokens = { A: this.tokens.A + 1, B: this.tokens.B + 1 };
  }

  toggle(assetId: string, currentVersion: number, versionNumbers: number[]): void {
    if (this.isActive) this.close();
    else this.open(assetId, currentVersion, versionNumbers);
  }

  setMode(mode: CompareMode): void {
    this.mode = mode;
  }

  /** Doi version mot ben; tu choi neu trung ben kia. */
  setVersion(side: CompareSide, version: number): void {
    const other = this.side(side === 'A' ? 'B' : 'A');
    if (other.version === version || this.side(side).version === version) return;
    this.applySide(side, { ...emptySide(), version });
    void this.load(side);
  }

  /** Dao A va B, khong tai lai. */
  swap(): void {
    this.tokens = { A: this.tokens.A + 1, B: this.tokens.B + 1 };
    const tmp = this.a;
    this.a = this.b;
    this.b = tmp;
    // ben nao con dang tai thi tai lai vi ket qua cu bi bo do doi token
    if (this.a.isLoading) void this.load('A');
    if (this.b.isLoading) void this.load('B');
  }

  reload(side: CompareSide): void {
    const cur = this.side(side);
    if (cur.version == null) return;
    this.applySide(side, { ...emptySide(), version: cur.version });
    void this.load(side);
  }

  reset(): void {
    this.isActive = false;
    this.assetId = '';
    this.mode = 'swipe';
    this.a = emptySide();
    this.b = emptySide();
    this.tokens = { A: this.tokens.A + 1, B: this.tokens.B + 1 };
  }

  private applySide(side: CompareSide, next: SideState): void {
    if (side === 'A') this.a = next;
    else this.b = next;
  }

  private async load(side: CompareSide): Promise<void> {
    const version = this.side(side).version;
    if (version == null || !this.assetId) return;
    const token = ++this.tokens[side];
    runInAction(() => this.applySide(side, { version, data: null, isLoading: true, error: null }));
    try {
      const response = await ImageDataControllerService.imageData({
        assetId: this.assetId,
        versionNumber: version,
      });
      if (!response?.isSuccessful) throw new Error(response?.message ?? i18n.t('message:imageLoadFailed'));
      if (token !== this.tokens[side]) return;
      runInAction(() => this.applySide(side, { version, data: response.data ?? null, isLoading: false, error: null }));
    } catch (err: unknown) {
      if (token !== this.tokens[side]) return;
      const error = err instanceof Error ? err.message : i18n.t('message:imageLoadFailed');
      runInAction(() => this.applySide(side, { version, data: null, isLoading: false, error }));
    }
  }
}
