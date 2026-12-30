import {
  useCallback,
  useEffect,
  useLayoutEffect,
  useRef,
  useState,
  type RefObject,
} from "react";

const COMPACT_MIN_WIDTH = 380;
const COMPACT_MAX_WIDTH = 520;
const EXPANDED_MIN_WIDTH = 840;
const EXPANDED_MAX_WIDTH = 1024;
const MIN_SCALE = 0.5;
const HEIGHT_JITTER_THRESHOLD_PX = 4;

export interface ViewportScaleState {
  scale: number;
  baseWidth: number;
  naturalHeight: number;
  supportsZoom: boolean;
  needsScroll: boolean;
}

function detectZoomSupport(): boolean {
  if (typeof CSS === "undefined" || typeof CSS.supports !== "function") {
    return false;
  }
  return CSS.supports("zoom", "0.8");
}

function computeBaseWidth(expanded: boolean, viewportWidth: number): number {
  if (expanded) {
    return Math.min(
      EXPANDED_MAX_WIDTH,
      Math.max(EXPANDED_MIN_WIDTH, Math.round(viewportWidth))
    );
  }
  return Math.min(
    COMPACT_MAX_WIDTH,
    Math.max(COMPACT_MIN_WIDTH, Math.round(viewportWidth))
  );
}

/**
 * Proporcjonalne skalowanie interfejsu w obu osiach (poziom + pion)
 * dla trybu przeglądarkowego (GrafikWWA.html / Edge --app / Document PiP).
 * Mierzy naturalne (nieskalowane) wymiary zawartości poprzez ResizeObserver
 * oraz nasłuchuje zmian rozmiaru okna, dopasowując skalę do [0.5, 1.0].
 *
 * Uwaga: W Chromium zmiana CSS `zoom` potrafi wywołać 1–2px różnicę zaokrągleń
 * w `ResizeObserver`. Ignorujemy drobny szum (<= 4px) przy niezmienionym oknie,
 * dzięki czemu układ jest w 100% stabilny i bez pętli drgań.
 */
export function useViewportScale(params: {
  enabled: boolean;
  expanded: boolean;
  targetWindow: Window;
  contentRef: RefObject<HTMLDivElement | null>;
}): ViewportScaleState {
  const { enabled, expanded, targetWindow, contentRef } = params;
  const [supportsZoom] = useState<boolean>(() => detectZoomSupport());

  const lastViewportRef = useRef<{
    w: number;
    h: number;
    expanded: boolean;
    contentH: number;
  }>({
    w: 0,
    h: 0,
    expanded,
    contentH: 0,
  });

  const [state, setState] = useState<ViewportScaleState>(() => {
    const vw = typeof window !== "undefined" ? window.innerWidth : 420;
    return {
      scale: 1,
      baseWidth: computeBaseWidth(expanded, vw),
      naturalHeight: 0,
      supportsZoom: detectZoomSupport(),
      needsScroll: false,
    };
  });

  const recalculate = useCallback(
    (force = false) => {
      if (!enabled) return;
      const win = targetWindow && !targetWindow.closed ? targetWindow : window;
      const availW = Math.max(1, win.innerWidth);
      const availH = Math.max(1, win.innerHeight);
      const baseWidth = computeBaseWidth(expanded, availW);

      const el = contentRef.current;
      const contentW = el ? Math.max(baseWidth, el.offsetWidth) : baseWidth;
      // offsetHeight to stabilna, nieskalowana wysokość układu CSS (bez szumu subpikseli scrollHeight)
      const contentH = el ? el.offsetHeight : 0;

      if (contentH <= 0) {
        setState((prev) =>
          prev.baseWidth === baseWidth && prev.scale === 1
            ? prev
            : {
                scale: 1,
                baseWidth,
                naturalHeight: 0,
                supportsZoom,
                needsScroll: false,
              }
        );
        return;
      }

      const last = lastViewportRef.current;
      const viewportChanged =
        last.w !== availW || last.h !== availH || last.expanded !== expanded;
      const significantContentChange =
        Math.abs(contentH - last.contentH) >= HEIGHT_JITTER_THRESHOLD_PX;

      if (!force && !viewportChanged && !significantContentChange) {
        return;
      }

      lastViewportRef.current = {
        w: availW,
        h: availH,
        expanded,
        contentH,
      };

      const rawScale = Math.min(1, availW / contentW, availH / contentH);
      // Zaokrąglenie w dół do 0.005 eliminuje ucinanie o 1px oraz drgania pod wpływem zoom
      const clamped = Math.max(
        MIN_SCALE,
        Math.min(1, Math.floor(rawScale * 200) / 200)
      );
      const needsScroll =
        contentH * clamped > availH + 2 || contentW * clamped > availW + 2;

      setState((prev) => {
        if (
          prev.scale === clamped &&
          prev.baseWidth === baseWidth &&
          Math.abs(prev.naturalHeight - contentH) < HEIGHT_JITTER_THRESHOLD_PX &&
          prev.needsScroll === needsScroll
        ) {
          return prev;
        }
        return {
          scale: clamped,
          baseWidth,
          naturalHeight: contentH,
          supportsZoom,
          needsScroll,
        };
      });
    },
    [enabled, expanded, targetWindow, contentRef, supportsZoom]
  );

  useLayoutEffect(() => {
    if (!enabled) return;
    recalculate(true);
    const rafId = requestAnimationFrame(() => recalculate(true));
    return () => cancelAnimationFrame(rafId);
  }, [enabled, expanded, targetWindow, recalculate]);

  useEffect(() => {
    if (!enabled) return;
    const win = targetWindow && !targetWindow.closed ? targetWindow : window;
    const el = contentRef.current;

    const handleResize = () => {
      recalculate(true);
    };

    win.addEventListener("resize", handleResize);

    let ro: ResizeObserver | null = null;
    if (el && typeof ResizeObserver !== "undefined") {
      ro = new ResizeObserver(() => {
        recalculate(false);
      });
      ro.observe(el);
    }

    return () => {
      win.removeEventListener("resize", handleResize);
      ro?.disconnect();
    };
  }, [enabled, targetWindow, contentRef, recalculate]);

  return state;
}
