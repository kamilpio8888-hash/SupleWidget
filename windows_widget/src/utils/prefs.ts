import { safeStorageGet, safeStorageSet } from "./storage";

export const STORAGE_PREFS_KEY = "grafik_wwa_prefs_v1";

export interface WidgetPrefs {
  /** Ręcznie wybrany próg słabej obsady; null = automatyczny (Math.max(2, Math.ceil(teamSize * 0.6))) */
  lowStaffingThreshold: number | null;
  /** Czy ostrzeżenie „Słaba obsada” obejmuje także weekendy (domyślnie false — tylko pn–pt) */
  includeWeekendsInLowStaffing: boolean;
  /** Czy aktywny jest zwinięty Mini-tryb */
  miniMode: boolean;
  /** Ostatnio wybrany miesiąc z archiwum (YYYY-MM) */
  activeMonthKey?: string;
}

export const DEFAULT_PREFS: WidgetPrefs = {
  lowStaffingThreshold: null,
  includeWeekendsInLowStaffing: false,
  miniMode: false,
};

export function getDefaultLowStaffingThreshold(teamSize: number): number {
  if (teamSize <= 1) return 1;
  return Math.min(teamSize, Math.max(2, Math.ceil(teamSize * 0.6)));
}

export function getEffectiveLowStaffingThreshold(
  prefs: WidgetPrefs,
  teamSize: number
): number {
  if (
    typeof prefs.lowStaffingThreshold === "number" &&
    Number.isFinite(prefs.lowStaffingThreshold) &&
    prefs.lowStaffingThreshold >= 1
  ) {
    return Math.min(
      Math.max(1, teamSize),
      Math.floor(prefs.lowStaffingThreshold)
    );
  }
  return getDefaultLowStaffingThreshold(teamSize);
}

export function loadPrefs(): WidgetPrefs {
  const raw = safeStorageGet(STORAGE_PREFS_KEY);
  if (!raw) return { ...DEFAULT_PREFS };
  try {
    const parsed: unknown = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      return { ...DEFAULT_PREFS };
    }
    const obj = parsed as Partial<WidgetPrefs>;
    return {
      lowStaffingThreshold:
        typeof obj.lowStaffingThreshold === "number" &&
        Number.isFinite(obj.lowStaffingThreshold) &&
        obj.lowStaffingThreshold >= 1
          ? Math.floor(obj.lowStaffingThreshold)
          : null,
      includeWeekendsInLowStaffing: Boolean(obj.includeWeekendsInLowStaffing),
      miniMode: Boolean(obj.miniMode),
      activeMonthKey:
        typeof obj.activeMonthKey === "string" &&
        /^\d{4}-\d{2}$/.test(obj.activeMonthKey)
          ? obj.activeMonthKey
          : undefined,
    };
  } catch {
    return { ...DEFAULT_PREFS };
  }
}

export function savePrefs(prefs: WidgetPrefs): boolean {
  try {
    return safeStorageSet(STORAGE_PREFS_KEY, JSON.stringify(prefs));
  } catch {
    return false;
  }
}
