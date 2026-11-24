import { useCallback, useEffect, useRef, useState } from 'react';
import type { KeyboardEvent, PointerEvent as ReactPointerEvent } from 'react';
import { observer } from 'mobx-react-lite';
import { ProcessingStatus } from '../../api/api/index.defs';
import type { CompareSide, ImageCompareStore } from '../../store/review/ImageCompareStore';
import i18n from '../../i18n';

interface Transform {
  scale: number;
  x: number;
  y: number;
}

const MIN_SCALE = 0.2;
const MAX_SCALE = 16;
const IDENTITY: Transform = { scale: 1, x: 0, y: 0 };

const tagClass: Record<CompareSide, string> = {
  A: 'border-[var(--color-primary)] text-white',
  B: 'border-[var(--color-warning)] text-[var(--color-warning)]',
};

/** Noi dung 1 ben: anh da ap transform chung, hoac trang thai tai/xu ly/loi. */
const SideImage = observer(({ store, side, transform }: { store: ImageCompareStore; side: CompareSide; transform: Transform }) => {
  const s = store.side(side);
  const [failedUrl, setFailedUrl] = useState<string | null>(null);
  const previewUrl = s.data?.previewUrl ?? null;
  const notReady = s.data != null && (s.data.processingStatus !== ProcessingStatus.READY || !previewUrl);
  // anh khong tai duoc (preview chua co o storage) thi coi nhu dang xu ly, khong hien anh vo
  const imageFailed = previewUrl != null && failedUrl === previewUrl;

  if (s.isLoading || (!s.data && !s.error)) {
    return (
      <div className="absolute inset-0 flex items-center justify-center text-sm text-white/70">
        {i18n.t('review:imagePlayer.loadingImage')}
      </div>
    );
  }
  if (s.error) {
    return (
      <div className="absolute inset-0 flex flex-col items-center justify-center gap-2 text-sm text-white/80">
        <span>{s.error}</span>
        <button
          type="button"
          onClick={() => store.reload(side)}
          className="cursor-pointer rounded-lg border border-[var(--color-canvas-border)] px-3 py-1 text-xs font-bold hover:bg-[var(--color-canvas-elevated)]"
        >
          {i18n.t('review:compareControls.retry')}
        </button>
      </div>
    );
  }
  if (notReady || imageFailed) {
    return (
      <div className="absolute inset-0 flex flex-col items-center justify-center gap-1 px-4 text-center text-sm text-white/80">
        <span className="font-bold">{i18n.t('review:compareControls.processing')}</span>
        <span className="text-xs text-white/60">{i18n.t('review:compareControls.processingHint')}</span>
      </div>
    );
  }
  return (
    <div
      className="absolute inset-0"
      style={{ transformOrigin: '0 0', transform: `translate(${transform.x}px, ${transform.y}px) scale(${transform.scale})` }}
    >
      <img
        src={s.data?.previewUrl ?? ''}
        alt={i18n.t(`review:compareControls.version${side}`)}
        className="pointer-events-none h-full w-full object-contain"
        draggable={false}
        onError={() => setFailedUrl(previewUrl)}
      />
    </div>
  );
});

const SideTag = observer(({ store, side }: { store: ImageCompareStore; side: CompareSide }) => {
  const version = store.side(side).version;
  return (
    <div
      className={`pointer-events-none absolute top-3 z-10 rounded-full border bg-[var(--color-canvas-elevated)] px-3 py-1 text-[10px] font-black ${tagClass[side]} ${
        side === 'A' ? 'left-3' : 'right-3'
      }`}
    >
      {i18n.t(`review:compareControls.tag${side}`)} · v{version}
    </div>
  );
});

/**
 * So sanh 2 version ngay trong vung preview: keo thanh chia hoac song song.
 * Zoom/pan dung chung 1 transform nen hai anh luon dong bo.
 */
export const ImageCompareView = observer(({ store }: { store: ImageCompareStore }) => {
  const rootRef = useRef<HTMLDivElement>(null);
  const [transform, setTransform] = useState<Transform>(IDENTITY);
  const transformRef = useRef(transform);
  transformRef.current = transform;
  const [divider, setDivider] = useState(50);
  const panRef = useRef<{ px: number; py: number; x: number; y: number } | null>(null);

  // Esc de thoat so sanh
  useEffect(() => {
    const onKey = (e: globalThis.KeyboardEvent) => {
      if (e.key === 'Escape') store.close();
    };
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [store]);

  // wheel phai la listener khong passive de chan cuon trang
  useEffect(() => {
    const root = rootRef.current;
    if (!root) return;
    const onWheel = (e: WheelEvent) => {
      e.preventDefault();
      const pane = (e.target as HTMLElement).closest('[data-pane]') ?? root;
      const rect = pane.getBoundingClientRect();
      const cx = e.clientX - rect.left;
      const cy = e.clientY - rect.top;
      const cur = transformRef.current;
      const next = Math.min(MAX_SCALE, Math.max(MIN_SCALE, cur.scale * (e.deltaY < 0 ? 1.1 : 1 / 1.1)));
      const k = next / cur.scale;
      setTransform({ scale: next, x: cx - (cx - cur.x) * k, y: cy - (cy - cur.y) * k });
    };
    root.addEventListener('wheel', onWheel, { passive: false });
    return () => root.removeEventListener('wheel', onWheel);
  }, []);

  const onPanDown = (e: ReactPointerEvent<HTMLDivElement>) => {
    e.currentTarget.setPointerCapture(e.pointerId);
    panRef.current = { px: e.clientX, py: e.clientY, x: transformRef.current.x, y: transformRef.current.y };
  };
  const onPanMove = (e: ReactPointerEvent<HTMLDivElement>) => {
    const p = panRef.current;
    if (!p) return;
    setTransform(t => ({ ...t, x: p.x + e.clientX - p.px, y: p.y + e.clientY - p.py }));
  };
  const onPanUp = () => { panRef.current = null; };

  const paneProps = {
    'data-pane': true,
    onPointerDown: onPanDown,
    onPointerMove: onPanMove,
    onPointerUp: onPanUp,
    onPointerCancel: onPanUp,
  };

  // thanh chia: keo bang chuot hoac phim mui ten
  const moveDivider = useCallback((clientX: number, rect: DOMRect) => {
    setDivider(Math.min(100, Math.max(0, ((clientX - rect.left) / rect.width) * 100)));
  }, []);
  const onDividerDown = (e: ReactPointerEvent<HTMLDivElement>) => {
    e.stopPropagation();
    e.currentTarget.setPointerCapture(e.pointerId);
  };
  const onDividerMove = (e: ReactPointerEvent<HTMLDivElement>) => {
    if (!e.currentTarget.hasPointerCapture(e.pointerId)) return;
    const pane = e.currentTarget.closest('[data-pane]');
    if (pane) moveDivider(e.clientX, pane.getBoundingClientRect());
  };
  const onDividerKey = (e: KeyboardEvent<HTMLDivElement>) => {
    if (e.key === 'ArrowLeft') setDivider(d => Math.max(0, d - 2));
    else if (e.key === 'ArrowRight') setDivider(d => Math.min(100, d + 2));
  };

  return (
    <div ref={rootRef} className="relative flex flex-1 select-none overflow-hidden bg-[var(--color-canvas)]">
      {store.mode === 'swipe' ? (
        <div {...paneProps} className="relative h-full w-full cursor-grab touch-none active:cursor-grabbing">
          <div className="absolute inset-0">
            <SideImage store={store} side="B" transform={transform} />
          </div>
          <div className="absolute inset-0" style={{ clipPath: `inset(0 ${100 - divider}% 0 0)` }}>
            <SideImage store={store} side="A" transform={transform} />
          </div>
          <SideTag store={store} side="A" />
          <SideTag store={store} side="B" />
          <div
            role="slider"
            tabIndex={0}
            aria-label={i18n.t('review:compareControls.dividerLabel')}
            aria-valuemin={0}
            aria-valuemax={100}
            aria-valuenow={Math.round(divider)}
            onPointerDown={onDividerDown}
            onPointerMove={onDividerMove}
            onKeyDown={onDividerKey}
            className="absolute bottom-0 top-0 z-20 flex w-6 -translate-x-1/2 cursor-ew-resize touch-none items-center justify-center"
            style={{ left: `${divider}%` }}
          >
            <div className="absolute inset-y-0 left-1/2 w-0.5 -translate-x-1/2 bg-white" />
            <div className="relative flex h-8 w-8 items-center justify-center rounded-full border border-[var(--color-canvas-border)] bg-white text-xs font-bold text-slate-800 shadow-2xl">
              ↔
            </div>
          </div>
        </div>
      ) : (
        <div className="grid h-full w-full grid-cols-2 gap-1">
          {(['A', 'B'] as const).map(side => (
            <div key={side} {...paneProps} className="relative h-full cursor-grab touch-none overflow-hidden active:cursor-grabbing">
              <SideImage store={store} side={side} transform={transform} />
              <SideTag store={store} side={side} />
            </div>
          ))}
        </div>
      )}
      <div className="pointer-events-none absolute bottom-3 left-1/2 z-10 -translate-x-1/2 rounded-full bg-[var(--color-canvas-elevated)] px-3 py-1 text-[10px] font-bold text-white/70">
        {i18n.t('review:compareControls.hint')} · {Math.round(transform.scale * 100)}%
      </div>
    </div>
  );
});
