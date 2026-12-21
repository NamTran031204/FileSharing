import { useCallback, useEffect, useRef, useState } from 'react';
import { observer } from 'mobx-react-lite';
import useImage from 'use-image';
import { useSearchParams } from 'react-router-dom';
import useKonvaCanvas from '../hooks/useKonvaCanvas';
import type { MarkupMode, ShapeTool } from '../hooks/useKonvaCanvas';
import { useStore } from '../store';
import type { StrokeColor } from '../components/imageReview/constants';
import { ImagePlayer } from '../components/imageReview/ImagePlayer';
import { ImageCompareView } from '../components/imageReview/ImageCompareView';
import { CompareControls } from '../components/imageReview/CompareControls';
import { CommentPopupOverlay } from '../components/imageReview/CommentPopupOverlay';
import { ImageMediaAdapter } from '../components/imageReview/ImageMediaAdapter';
import MediaReviewLayout from '../components/mediaReview/MediaReviewLayout';
import uiUtils from '../utils/uiUtils.tsx';
import { downloadService, type DownloadProgress as DownloadProgressType } from '../service/downloadService';
import DownloadProgress from '../components/uploadDownloadProgress/DownloadProgress';
import i18n from '../i18n';
import { Action } from '../api/api/index.defs';

const ImageReviewPage = observer(() => {
  const { imageReviewStore: store } = useStore();
  const [searchParams] = useSearchParams();
  const assetId = searchParams.get('assetId') ?? '';
  const versionParam = searchParams.get('version');

  const [bgImage] = useImage(store.imageData?.previewUrl ?? '');

  const {
    containerRef, containerWidth, containerHeight,
    stageRef, transformerRef, shapeRefs,
    stageScale, stagePosition, setStageScale, setStagePosition,
    selectedTool, setSelectedTool,
    drawnShapes, setDrawnShapes, setSelectedShapeId,
    isDrawing, startPoint, currentPoint,
    handlers: { handleStageMouseDown, handleStagePointerUp, handleStageTouchMove, handleStageTouchEnd, handleStageMouseMove, handleStageWheel, handleStageDragEnd, handleZoomIn, handleZoomOut, handleDragEnd, handleTransformEnd },
    helpers: { getCircleProps, getRectProps },
    zoomPercent,
  } = useKonvaCanvas({
    worldWidth: bgImage?.width,
    worldHeight: bgImage?.height,
    // ve xong thi mo o nhap binh luan canh hinh
    onShapeComplete: (shape) => {
      pendingShapeIdRef.current = shape.id;
      const stage = stageRef.current;
      const pos = stage?.getPointerPosition();
      if (!pos) return;
      const rect = stage?.container().getBoundingClientRect();
      setCommentPopup({ x: (rect?.left ?? 0) + pos.x, y: (rect?.top ?? 0) + pos.y });
      setCommentText('');
      setTimeout(() => commentInputRef.current?.focus(), 50);
    },
  });

  const [activeMode, setActiveMode] = useState<MarkupMode>('select');
  const [activeShape, setActiveShape] = useState<ShapeTool>('rectangle');
  const [activeColor, setActiveColor] = useState<StrokeColor>('#f43f5e');

  const [commentPopup, setCommentPopup] = useState<{ x: number; y: number } | null>(null);
  const [commentText, setCommentText] = useState('');
  const commentInputRef = useRef<HTMLTextAreaElement>(null);
  const pendingShapeIdRef = useRef<string | null>(null);
  const viewportDivRef = useRef<HTMLDivElement>(null);

  const [isDownloading, setIsDownloading] = useState(false);
  const [downloadProgress, setDownloadProgress] = useState<DownloadProgressType | null>(null);
  const [downloadError, setDownloadError] = useState<string | null>(null);
  const [showDownloadProgress, setShowDownloadProgress] = useState(false);

  useEffect(() => {
    if (!assetId) return;
    store.player.fetchImageData(assetId, versionParam ? parseInt(versionParam, 10) : undefined);
    return () => { store.player.reset(); store.compare.reset(); };
  }, [assetId, versionParam, store.player, store.compare]);

  useEffect(() => {
    if (!bgImage || !store.imageData?.dimensions?.width || !store.imageData?.dimensions?.height) return;
    store.setScaleFactors(
      bgImage.width / store.imageData.dimensions.width,
      bgImage.height / store.imageData.dimensions.height,
    );
  }, [bgImage, store.imageData, store]);

  useEffect(() => {
    if (activeMode === 'select') { setSelectedTool('select'); return; }
    if (activeMode === 'text')   { setSelectedTool('pan');    return; }
    if (activeMode === 'draw') {
      if (activeShape === 'circle')        setSelectedTool('circle');
      else if (activeShape === 'rectangle') setSelectedTool('rect');
      else setSelectedTool('rotate');
    }
  }, [activeMode, activeShape, setSelectedTool]);

  const adapterRef = useRef<ImageMediaAdapter | null>(null);
  if (!adapterRef.current) {
    adapterRef.current = new ImageMediaAdapter(
      store.player,
      stageRef,
      id => store.core.setHighlightedAnnotation(id),
    );
  }

  const handleZoomFit = useCallback(() => {
    if (!bgImage || containerWidth <= 0 || containerHeight <= 0) return;
    const fitScale = Math.min(containerWidth / bgImage.width, containerHeight / bgImage.height) * 0.9;
    setStageScale(fitScale);
    setStagePosition({
      x: (containerWidth - bgImage.width * fitScale) / 2,
      y: (containerHeight - bgImage.height * fitScale) / 2,
    });
  }, [bgImage, containerWidth, containerHeight, setStageScale, setStagePosition]);

  const handleZoom100 = useCallback(() => {
    if (containerWidth <= 0 || containerHeight <= 0) return;
    setStageScale(1);
    setStagePosition({
      x: containerWidth / 2 - (bgImage?.width ?? 0) / 2,
      y: containerHeight / 2 - (bgImage?.height ?? 0) / 2,
    });
  }, [bgImage, containerWidth, containerHeight, setStageScale, setStagePosition]);

  const handleCloseCommentPopup = () => {
    if (pendingShapeIdRef.current) {
      const id = pendingShapeIdRef.current;
      setDrawnShapes(prev => prev.filter(s => s.id !== id));
      pendingShapeIdRef.current = null;
    }
    setCommentPopup(null);
    setCommentText('');
  };

  const handleSubmitComment = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!commentText.trim() || !assetId) return;
    const pendingShapeId = pendingShapeIdRef.current;
    const pendingShape = pendingShapeId ? drawnShapes.find(s => s.id === pendingShapeId) : null;
    const shapes = pendingShape ? [pendingShape] : [];
    const result = await store.createAnnotation(commentText.trim(), shapes);
    if (result) {
      if (pendingShapeId) setDrawnShapes(prev => prev.filter(s => s.id !== pendingShapeId));
      pendingShapeIdRef.current = null;
      setCommentPopup(null);
      setCommentText('');
    }
  };

  const handleDownload = async () => {
    if (isDownloading) return;
    const meta = store.currentVersionMetadata;
    if (!meta?.objectName) {
      uiUtils.showWarning(i18n.t('review:imageReviewPage.chuaCoFileDeTai'));
      return;
    }
    setIsDownloading(true);
    setShowDownloadProgress(true);
    setDownloadError(null);
    setDownloadProgress(null);
    try {
      await downloadService.downloadAndSave(
        meta.objectName,
        meta.fileName ?? meta.downloadFileName,
        progress => setDownloadProgress(progress),
      );
      setTimeout(() => setShowDownloadProgress(false), 3000);
    } catch (err) {
      const message = err instanceof Error ? err.message : i18n.t('review:imageReviewPage.downloadFailed');
      if (!message.includes('cancelled')) {
        setDownloadError(message);
        uiUtils.showError(message);
      }
    } finally {
      setIsDownloading(false);
    }
  };

  const handleCancelDownload = () => {
    downloadService.cancelDownload();
    setIsDownloading(false);
    setDownloadError(i18n.t('file:cancelledByUser'));
    setTimeout(() => setShowDownloadProgress(false), 2000);
  };

  const handleToolClick = (tool: 'select' | 'rect' | 'circle' | 'arrow' | 'pan') => {
    if (tool === 'select')      setActiveMode('select');
    else if (tool === 'pan')    setActiveMode('text');
    else if (tool === 'rect')   { setActiveMode('draw'); setActiveShape('rectangle'); }
    else if (tool === 'circle') { setActiveMode('draw'); setActiveShape('circle'); }
    else if (tool === 'arrow')  { setActiveMode('draw'); setActiveShape('gesture'); }
    setSelectedShapeId(null);
  };

  const activeTool =
    selectedTool === 'pan'    ? 'pan'
    : selectedTool === 'select' ? 'select'
    : selectedTool === 'rect'   ? 'rect'
    : selectedTool === 'circle' ? 'circle'
    : 'arrow';

  const viewportCursor =
    selectedTool === 'select' ? 'default'
    : selectedTool === 'pan'  ? 'grab'
    : 'crosshair';

  const sortedVersions = [...store.versions].sort((a, b) => (a.versionNumber ?? 0) - (b.versionNumber ?? 0));
  const versionNumbers = sortedVersions.map(v => v.versionNumber).filter((n): n is number => n != null);
  const canCompare = versionNumbers.length >= 2;

  return (
    <div className="flex h-dvh flex-col overflow-hidden">
      <MediaReviewLayout
        reviewStore={store.core}
        mediaAdapter={adapterRef.current}
        assetId={assetId}
        versionParam={versionParam}
        onVersionChange={(vn) => {
          setDrawnShapes([]);
          setSelectedShapeId(null);
          // switchVersion chi tai lai ghi chu, anh phai tai rieng
          if (assetId) void store.player.fetchImageData(assetId, vn);
        }}
        onCompare={canCompare || store.compare.isActive ? () => store.compare.toggle(assetId, store.currentVersionNumber, versionNumbers) : undefined}
        compareActive={store.compare.isActive}
        compareControls={<CompareControls store={store.compare} versionNumbers={versionNumbers} />}
        compareDisabledReason={i18n.t('review:assetInfoSection.compareNeedTwoVersions')}
        onDownload={handleDownload}
        imageData={store.imageData}
        topBarRight={<span>{zoomPercent}%</span>}
      >
        {store.compare.isActive ? (
          <ImageCompareView store={store.compare} />
        ) : (
          <ImagePlayer
            bgImage={bgImage}
            isImageLoading={store.isImageLoading}
            isInitialLoading={store.isInitialLoading}
            allKonvaShapes={store.allKonvaShapes}
            showAnnotations={store.showAnnotations}
            highlightedAnnotationId={store.highlightedAnnotationId}
            activeTool={activeTool}
            activeColor={activeColor}
            viewportCursor={viewportCursor}
            viewportDivRef={viewportDivRef}
            canvas={{
              containerRef,
              containerWidth,
              containerHeight,
              stageRef,
              transformerRef,
              shapeRefs,
              stageScale,
              stagePosition,
              selectedTool,
              drawnShapes,
              isDrawing,
              startPoint,
              currentPoint,
              zoomPercent,
              handlers: { handleStageMouseDown, handleStagePointerUp, handleStageTouchMove, handleStageTouchEnd, handleStageMouseMove, handleStageWheel, handleStageDragEnd, handleZoomIn, handleZoomOut, handleDragEnd, handleTransformEnd },
              helpers: { getCircleProps, getRectProps },
            }}
            canComment={store.core.can(Action.COMMENT)}
            onHighlightAnnotation={id => store.setHighlightedAnnotation(id)}
            onToolClick={handleToolClick}
            onColorChange={c => setActiveColor(c)}
            onZoomFit={handleZoomFit}
            onZoom100={handleZoom100}
            onToggleAnnotations={() => store.toggleAnnotationVisibility()}
            setSelectedShapeId={setSelectedShapeId}
          />
        )}

        {commentPopup && (
          <CommentPopupOverlay
            position={commentPopup}
            commentText={commentText}
            isSaving={store.isSaving}
            annotationError={store.annotationError}
            textareaRef={commentInputRef}
            onTextChange={setCommentText}
            onSubmit={handleSubmitComment}
            onClose={handleCloseCommentPopup}
          />
        )}
      </MediaReviewLayout>

      <DownloadProgress
        isVisible={showDownloadProgress}
        fileName={store.currentVersionMetadata?.fileName ?? 'image'}
        progress={downloadProgress}
        error={downloadError}
        onCancel={handleCancelDownload}
      />
    </div>
  );
});

export default ImageReviewPage;
