/**
 * Bezpieczne operacje na localStorage odporne na brak dostępu,
 * restrykcyjny tryb file://, tryb prywatny (InPrivate) oraz limit pamięci (QuotaExceededError).
 */

export function safeStorageGet(key: string): string | null {
  try {
    if (typeof window === "undefined") return null;
    return window.localStorage.getItem(key);
  } catch {
    return null;
  }
}

export function safeStorageSet(key: string, value: string): boolean {
  try {
    if (typeof window === "undefined") return false;
    window.localStorage.setItem(key, value);
    return true;
  } catch {
    return false;
  }
}

export function safeStorageRemove(key: string): void {
  try {
    if (typeof window === "undefined") return;
    window.localStorage.removeItem(key);
  } catch {
    // ignoruj błędy dostępu do pamięci przeglądarki
  }
}
