import { Grid } from "antd";
import { useSyncExternalStore } from "react";

// nguon duy nhat de chia layout, khop @custom-variant phone trong index.css
export type LayoutMode = 'phone' | 'tabletPortrait' | 'tabletLandscape' | 'desktop';

const PHONE_QUERY = '(max-width: 767.98px), (pointer: coarse) and (max-height: 499.98px)';
const QUERIES = [PHONE_QUERY, '(max-width: 1023.98px)', '(max-width: 1279.98px)'];

const readLayoutMode = (): LayoutMode => {
    if (window.matchMedia(QUERIES[0]).matches) return 'phone';
    if (window.matchMedia(QUERIES[1]).matches) return 'tabletPortrait';
    return window.matchMedia(QUERIES[2]).matches ? 'tabletLandscape' : 'desktop';
};

const subscribeLayout = (onChange: () => void) => {
    const lists = QUERIES.map((q) => window.matchMedia(q));
    lists.forEach((l) => l.addEventListener('change', onChange));
    return () => lists.forEach((l) => l.removeEventListener('change', onChange));
};

export const useLayoutMode = (): LayoutMode => useSyncExternalStore(subscribeLayout, readLayoutMode);

export const canPickFolder = (): boolean =>
    'webkitdirectory' in document.createElement('input') && !/iPad|iPhone|iPod/.test(navigator.userAgent)
    // iPadOS tu nhan la Mac, phan biet bang man cam ung
    && !(navigator.userAgent.includes('Macintosh') && navigator.maxTouchPoints > 1);

export const isCoarsePointer = (): boolean => window.matchMedia('(pointer: coarse)').matches;

// xs  < 576px
// sm  ≥ 576px
// md  ≥ 768px
// lg  ≥ 992px
// xl  ≥ 1200px
// xxl ≥ 1600px

const useBreakpoints = () => Grid.useBreakpoint();

export const useIsMobile = (): boolean => !useBreakpoints().md;       // < 768px
export const useIsTablet = (): boolean => {
    const bp = useBreakpoints();
    return !!bp.md && !bp.lg;                                          // 768–991px
};
export const useIsDesktop = (): boolean => !!useBreakpoints().lg;     // ≥ 992px
export const useIsLargeDesktop = (): boolean => !!useBreakpoints().xl; // ≥ 1200px
export const useIsXLargeDesktop = (): boolean => !!useBreakpoints().xxl; // ≥ 1600px

export const useScreenSize = () => {
    const bp = useBreakpoints();
    return {
        isXs: !bp.sm,
        isSm: !!bp.sm && !bp.md,
        isMd: !!bp.md && !bp.lg,
        isLg: !!bp.lg && !bp.xl,
        isXl: !!bp.xl && !bp.xxl,
        isXxl: !!bp.xxl,
        isMobile: !bp.md,
        isTablet: !!bp.md && !bp.lg,
        isDesktop: !!bp.lg,
    };
};
