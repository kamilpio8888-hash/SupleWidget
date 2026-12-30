import { LogicalSize, getCurrentWindow } from "@tauri-apps/api/window";

export const COMPACT_SIZE = { width: 360, height: 500 } as const;
export const EXPANDED_SIZE = { width: 760, height: 560 } as const;
export const MINI_SIZE = { width: 460, height: 112 } as const;
export const BROWSER_COMPACT_SIZE = { width: 400, height: 560 } as const;
export const BROWSER_EXPANDED_SIZE = { width: 820, height: 620 } as const;
export const BROWSER_MINI_SIZE = { width: 480, height: 140 } as const;

export function isTauriRuntime(): boolean {
  return (
    typeof window !== "undefined" &&
    ("__TAURI_INTERNALS__" in window || "__TAURI__" in window)
  );
}

export async function setWidgetExpandedSize(expanded: boolean): Promise<void> {
  if (!isTauriRuntime()) {
    const target = expanded ? BROWSER_EXPANDED_SIZE : BROWSER_COMPACT_SIZE;
    try {
      window.resizeTo(target.width, target.height);
    } catch {
      // Przeglądarka może zablokować zmianę rozmiaru — płynny layout dopasuje się automatycznie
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

export async function setWidgetMiniSize(
  miniMode: boolean,
  expanded: boolean
): Promise<void> {
  if (!isTauriRuntime()) {
    const target = miniMode
      ? BROWSER_MINI_SIZE
      : expanded
      ? BROWSER_EXPANDED_SIZE
      : BROWSER_COMPACT_SIZE;
    try {
      window.resizeTo(target.width, target.height);
    } catch {
      // Przeglądarka może zablokować zmianę rozmiaru — listwa i tak wygląda czysto
    }
    return;
  }
  const target = miniMode
    ? MINI_SIZE
    : expanded
    ? EXPANDED_SIZE
    : COMPACT_SIZE;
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
