import type { AssetDetailResponseDto, ImageViewDataDto, MetadataEntity } from '../../../api/api/index.defs';
import type { AnnotationFilter } from '../../../store/review/ReviewCoreStore';
import type { AnnotationWithShapes } from '../../../store/review/ImagePlayerStore';
import { IconChevronLeft, IconChevronRight } from '../../imageReview/icons/ReviewIcons';
import { CommentsSection } from './CommentsSection';
import { ActionLogSection } from './ActionLogSection';
import { AssetInfoSection } from './AssetInfoSection';
import i18n from '../../../i18n';

export type ReviewSidebarTab = 'comments' | 'info' | 'activity';

export interface ReviewSidebarProps {
  /** true = nam duoi media, rong het man */
  bottom?: boolean;
  collapsed: boolean;
  onToggleCollapsed: () => void;
  activeTab: ReviewSidebarTab;
  onTabChange: (tab: ReviewSidebarTab) => void;

  displayedAnnotations: AnnotationWithShapes[];
  allAnnotationsCount: number;
  activeFilter: AnnotationFilter;
  openCount: number;
  resolvedCount: number;
  isAnnotationsLoading: boolean;
  annotationError: string | null;
  highlightedAnnotationId: string | null;
  expandedThreadIds: Set<string>;
  isSaving: boolean;
  searchQuery: string;
  replyingToId: string | null;
  replyText: string;
  onFilterChange: (f: AnnotationFilter) => void;
  onSearchChange: (q: string) => void;
  onHighlightToggle: (id: string | null) => void;
  onToggleExpand: (id: string) => void;
  onReplyOpen: (id: string) => void;
  onReplyTextChange: (text: string) => void;
  onSubmitReply: (e: React.FormEvent, threadRootId: string) => void;
  onResolve: (id: string) => void;
  onReopen: (id: string) => void;
  onDelete: (id: string) => void;
  // theo myAccess.capabilities: COMMENT, va REVIEW_DECIDE + co trong danh sach reviewer
  canComment: boolean;
  canDecide: boolean;

  isVersionMetadataLoading: boolean;
  currentVersionMetadata: MetadataEntity | null;
  assetDetail: AssetDetailResponseDto | null;
  imageData: ImageViewDataDto | null;

  versions: MetadataEntity[];
  currentVersionNumber: number;
  canGoPrev: boolean;
  canGoNext: boolean;
  onPrev: () => void;
  onNext: () => void;
  onSelectVersion: (versionNumber: number) => void;
  reviewStatus: 'PENDING' | 'APPROVED' | 'REQUEST_CHANGES';
  isReviewLoading: boolean;
  onApprove: () => void;
  onRequestChanges: () => void;
  onCompare?: () => void;
  compareActive?: boolean;
  compareControls?: React.ReactNode;
  compareDisabledReason?: string;
  onDownload?: () => void;
}

const getTabs = (): { id: ReviewSidebarTab; label: string }[] =>
  (['comments', 'info', 'activity'] as const).map((id) => ({ id, label: i18n.t(`review:sidebarTab.${id}`) }));

export function ReviewSidebar({
  bottom,
  collapsed,
  onToggleCollapsed,
  activeTab,
  onTabChange,
  displayedAnnotations,
  allAnnotationsCount,
  activeFilter,
  openCount,
  resolvedCount,
  isAnnotationsLoading,
  annotationError,
  highlightedAnnotationId,
  expandedThreadIds,
  isSaving,
  searchQuery,
  replyingToId,
  replyText,
  onFilterChange,
  onSearchChange,
  onHighlightToggle,
  onToggleExpand,
  onReplyOpen,
  onReplyTextChange,
  onSubmitReply,
  onResolve,
  onReopen,
  onDelete,
  canComment,
  canDecide,
  isVersionMetadataLoading,
  currentVersionMetadata,
  assetDetail,
  imageData,
  versions,
  currentVersionNumber,
  canGoPrev,
  canGoNext,
  onPrev,
  onNext,
  onSelectVersion,
  reviewStatus,
  isReviewLoading,
  onApprove,
  onRequestChanges,
  onCompare,
  compareActive,
  compareControls,
  compareDisabledReason,
  onDownload,
}: ReviewSidebarProps) {
  return (
    <aside
      className={`relative flex shrink-0 flex-col overflow-hidden border-[var(--color-border)] bg-[var(--color-card)] pb-[env(safe-area-inset-bottom)] ${
        bottom
          ? `w-full border-t ${collapsed ? 'h-11' : 'h-[45%]'}`
          : `h-full border-l transition-[width] duration-300 ${collapsed ? 'w-12' : 'w-80 phone:w-64'}`
      }`}
    >
      {bottom && (
        <button
          type="button"
          onClick={onToggleCollapsed}
          aria-label={collapsed ? i18n.t('review:reviewSidebar.showSidebar') : i18n.t('review:reviewSidebar.hideSidebar')}
          className={`flex shrink-0 items-center justify-center ${collapsed ? 'h-11' : 'h-5'}`}
        >
          <span className="h-1 w-10 rounded-full bg-[var(--color-border)]" />
        </button>
      )}
      {!bottom && <button
        onClick={onToggleCollapsed}
        title={collapsed ? i18n.t('review:reviewSidebar.showSidebar') : i18n.t('review:reviewSidebar.hideSidebar')}
        className="absolute top-1/2 z-30 flex h-6 w-6 -translate-y-1/2 cursor-pointer items-center justify-center rounded-full border border-[var(--color-border)] bg-[var(--color-card)] text-[var(--color-foreground)] shadow-md"
        style={{ left: -12 }}
      >
        {collapsed ? <IconChevronLeft /> : <IconChevronRight />}
      </button>}

      {collapsed ? bottom ? null : (
        <div className="flex flex-1 items-center justify-center text-[var(--color-muted-foreground)]">
          <span className="rotate-90 whitespace-nowrap text-[10px] font-black uppercase tracking-widest">{i18n.t('review:reviewSidebar.sidebar')}</span>
        </div>
      ) : (
        <>
          <div className="flex shrink-0 border-b border-[var(--color-border)]">
            {getTabs().map(t => (
              <button
                key={t.id}
                onClick={() => onTabChange(t.id)}
                title={t.id === 'activity' ? i18n.t('review:reviewSidebar.moRongNgoaiMockupGoc') : undefined}
                className={`flex-1 cursor-pointer border-b-2 py-2.5 text-xs font-bold transition-all ${
                  activeTab === t.id
                    ? 'border-[var(--color-primary)] text-[var(--color-foreground)]'
                    : 'border-transparent text-[var(--color-muted-foreground)] hover:text-[var(--color-foreground)]'
                }`}
              >
                {t.label}
                {t.id === 'activity' && <span className="ml-1 text-[var(--color-primary)]">•</span>}
              </button>
            ))}
          </div>

          <div className="min-h-0 flex-1 overflow-hidden">
            {activeTab === 'comments' && (
              <CommentsSection
                displayedAnnotations={displayedAnnotations}
                allAnnotationsCount={allAnnotationsCount}
                activeFilter={activeFilter}
                openCount={openCount}
                resolvedCount={resolvedCount}
                isAnnotationsLoading={isAnnotationsLoading}
                annotationError={annotationError}
                highlightedAnnotationId={highlightedAnnotationId}
                expandedThreadIds={expandedThreadIds}
                isSaving={isSaving}
                searchQuery={searchQuery}
                replyingToId={replyingToId}
                replyText={replyText}
                onFilterChange={onFilterChange}
                onSearchChange={onSearchChange}
                onHighlightToggle={onHighlightToggle}
                onToggleExpand={onToggleExpand}
                onReplyOpen={onReplyOpen}
                onReplyTextChange={onReplyTextChange}
                onSubmitReply={onSubmitReply}
                onResolve={onResolve}
                onReopen={onReopen}
                onDelete={onDelete}
                canComment={canComment}
              />
            )}

            {activeTab === 'info' && (
              <AssetInfoSection
                isVersionMetadataLoading={isVersionMetadataLoading}
                currentVersionMetadata={currentVersionMetadata}
                assetDetail={assetDetail}
                imageData={imageData}
                versions={versions}
                currentVersionNumber={currentVersionNumber}
                canGoPrev={canGoPrev}
                canGoNext={canGoNext}
                onPrev={onPrev}
                onNext={onNext}
                onSelectVersion={onSelectVersion}
                reviewStatus={reviewStatus}
                isReviewLoading={isReviewLoading}
                canDecide={canDecide}
                onApprove={onApprove}
                onRequestChanges={onRequestChanges}
                onCompare={onCompare}
                compareActive={compareActive}
                compareControls={compareControls}
                compareDisabledReason={compareDisabledReason}
                onDownload={onDownload}
              />
            )}

            {activeTab === 'activity' && <ActionLogSection />}
          </div>
        </>
      )}
    </aside>
  );
}
