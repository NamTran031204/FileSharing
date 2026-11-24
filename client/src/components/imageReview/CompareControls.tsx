import { observer } from 'mobx-react-lite';
import type { ImageCompareStore, CompareMode } from '../../store/review/ImageCompareStore';
import i18n from '../../i18n';

interface CompareControlsProps {
  store: ImageCompareStore;
  /** Danh sach moi version cua asset (khong can sap xep) */
  versionNumbers: number[];
}

const MODES: CompareMode[] = ['swipe', 'side'];

const selectClass =
  'min-w-0 flex-1 cursor-pointer rounded-lg border border-[var(--color-border)] bg-[var(--color-background)] px-2 py-1 text-xs font-bold text-[var(--color-foreground)]';

/** Khoi dieu khien so sanh hien ngay duoi nut "So sanh" trong sidebar. */
export const CompareControls = observer(({ store, versionNumbers }: CompareControlsProps) => {
  const sorted = [...versionNumbers].sort((a, b) => b - a);

  const renderSelect = (side: 'A' | 'B') => {
    const own = store.side(side).version;
    const other = store.side(side === 'A' ? 'B' : 'A').version;
    return (
      <select
        className={selectClass}
        aria-label={i18n.t(`review:compareControls.version${side}`)}
        value={own ?? ''}
        onChange={e => store.setVersion(side, Number(e.target.value))}
      >
        {sorted.map(v => (
          <option key={v} value={v} disabled={v === other}>
            {side} · v{v}
          </option>
        ))}
      </select>
    );
  };

  return (
    <div className="mt-2 flex flex-col gap-2 rounded-lg border border-[var(--color-border)] p-2">
      <div className="flex gap-1" role="group">
        {MODES.map(mode => (
          <button
            key={mode}
            type="button"
            aria-pressed={store.mode === mode}
            onClick={() => store.setMode(mode)}
            className={`flex-1 cursor-pointer rounded-lg border px-2 py-1.5 text-xs font-bold transition-all ${
              store.mode === mode
                ? 'border-[var(--color-primary)] bg-[var(--color-primary)] text-white'
                : 'border-[var(--color-border)] text-[var(--color-foreground)] hover:bg-[var(--color-background)]'
            }`}
          >
            {i18n.t(mode === 'swipe' ? 'review:compareControls.modeSwipe' : 'review:compareControls.modeSide')}
          </button>
        ))}
      </div>
      <div className="flex items-center gap-1.5">
        {renderSelect('A')}
        <button
          type="button"
          onClick={() => store.swap()}
          title={i18n.t('review:compareControls.swap')}
          aria-label={i18n.t('review:compareControls.swap')}
          className="shrink-0 cursor-pointer rounded-lg border border-[var(--color-border)] px-2 py-1 text-xs font-bold text-[var(--color-foreground)] transition-all hover:bg-[var(--color-background)]"
        >
          ⇄
        </button>
        {renderSelect('B')}
      </div>
    </div>
  );
});
