import { LogicalSize, getCurrentWindow } from "@tauri-apps/api/window";

export const COMPACT_SIZE = { width: 360, height: 500 } as const;
export const EXPANDED_SIZE = { width: 760, height: 560 } as const;
export const BROWSER_COMPACT_SIZE = { width: 400, height: 560 } as const;
export const BROWSER_EXPANDED_SIZE = { width: 820, height: 620 } as const;

export function isTauriRuntime(): boolean {
  return (
    typeof window !== "undefined" &&
    ("__TAURI_INTERNALS__" in window || "__TAURI__" in window)
  );
}

export function isDocumentPiPSupported(): boolean {
  return (
    typeof window !== "undefined" &&
    "documentPictureInPicture" in window &&
    Boolean(window.documentPictureInPicture?.requestWindow)
  );
}

export function copyStylesToWindow(
  sourceDoc: Document,
  targetDoc: Document
): void {
  // 1. Kopiuj inline <style> (kluczowe dla vite-plugin-singlefile i Vite dev)
  const inlineStyles = Array.from(sourceDoc.querySelectorAll("style"));
  for (const styleEl of inlineStyles) {
    const clone = targetDoc.createElement("style");
    clone.textContent = styleEl.textContent;
    targetDoc.head.appendChild(clone);
  }

  // 2. Kopiuj reguły z document.styleSheets (dla zewnętrznych arkuszy lub dodatkowych stylów)
  for (const sheet of Array.from(sourceDoc.styleSheets)) {
    // Pomijamy <style>, które już skopiowaliśmy powyżej
    if (sheet.ownerNode instanceof HTMLStyleElement) continue;
    try {
      const cssRules = Array.from(sheet.cssRules)
        .map((rule) => rule.cssText)
        .join("\n");
      if (cssRules) {
        const style = targetDoc.createElement("style");
        style.textContent = cssRules;
        targetDoc.head.appendChild(style);
      }
    } catch {
      if (sheet.href) {
        const link = targetDoc.createElement("link");
        link.rel = "stylesheet";
        link.href = sheet.href;
        targetDoc.head.appendChild(link);
      }
    }
  }
}

export async function setWindowAlwaysOnTop(pinned: boolean): Promise<void> {
  if (!isTauriRuntime()) return;
  try {
    await getCurrentWindow().setAlwaysOnTop(pinned);
  } catch (err) {
    console.warn("setAlwaysOnTop failed:", err);
  }
}

export async function setWidgetExpandedSize(
  expanded: boolean,
  targetWindow?: Window | null
): Promise<void> {
  if (!isTauriRuntime()) {
    const win = targetWindow ?? window;
    const target = expanded ? BROWSER_EXPANDED_SIZE : BROWSER_COMPACT_SIZE;
    try {
      win.resizeTo(target.width, target.height);
    } catch {
      // Przeglądarka może zablokować zmianę rozmiaru — responsywny układ dopasuje się automatycznie
    }
    return;
  }
  const target = expanded ? EXPANDED_SIZE : COMPACT_SIZE;
  try {
    await getCurrentWindow().setSize(
      new LogicalSize(target.width, target.height)
    );
  } catch (err) {
    console.warn("setSize failed:", err);
  }
}

export async function minimizeWidgetWindow(): Promise<void> {
  if (!isTauriRuntime()) return;
  try {
    await getCurrentWindow().minimize();
  } catch (err) {
    console.warn("minimize failed:", err);
  }
}

export async function closeWidgetWindow(): Promise<void> {
  if (!isTauriRuntime()) return;
  try {
    await getCurrentWindow().close();
  } catch (err) {
    console.warn("close failed:", err);
  }
}

export async function startWindowDrag(): Promise<void> {
  if (!isTauriRuntime()) return;
  try {
    await getCurrentWindow().startDragging();
  } catch (err) {
    console.warn("startDragging failed:", err);
  }
}
