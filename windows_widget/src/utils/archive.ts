import type { ScheduleData } from "../types/schedule";
import {
  clearCustomSchedule,
  isValidScheduleData,
  loadCustomSchedule,
  saveCustomSchedule,
} from "./excelParser";
import { makeMonthKey } from "./salary";
import { safeStorageGet, safeStorageSet } from "./storage";

export const STORAGE_ARCHIVE_KEY = "grafik_wwa_archive_v1";

export type ArchiveSource = "builtin" | "excel";

export interface ArchiveEntry {
  monthKey: string; // "YYYY-MM"
  label: string; // np. "Styczeń 2027"
  fileName: string;
  importedAt: string; // ISO string
  source: ArchiveSource;
  data: ScheduleData;
}

export type ArchiveMap = Record<string, ArchiveEntry>;

export function getMonthKeyFromSchedule(data: ScheduleData): string {
  return makeMonthKey(data.meta.year, data.meta.monthNumber);
}

export function getMonthLabelFromSchedule(data: ScheduleData): string {
  return `${data.meta.month} ${data.meta.year}`;
}

export function createArchiveEntry(
  data: ScheduleData,
  fileName: string,
  source: ArchiveSource,
  importedAt?: string
): ArchiveEntry {
  const monthKey = getMonthKeyFromSchedule(data);
  return {
    monthKey,
    label: getMonthLabelFromSchedule(data),
    fileName: (fileName || data.meta.sourceFile || "grafik.xlsx").trim(),
    importedAt: importedAt ?? new Date().toISOString(),
    source,
    data,
  };
}

function parseArchiveEntry(
  key: string,
  raw: unknown
): ArchiveEntry | null {
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) return null;
  const candidate = raw as Partial<ArchiveEntry>;
  if (!candidate.data || !isValidScheduleData(candidate.data)) return null;
  const monthKey =
    typeof candidate.monthKey === "string" && /^\d{4}-\d{2}$/.test(candidate.monthKey)
      ? candidate.monthKey
      : /^\d{4}-\d{2}$/.test(key)
      ? key
      : getMonthKeyFromSchedule(candidate.data);

  return {
    monthKey,
    label:
      typeof candidate.label === "string" && candidate.label.trim()
        ? candidate.label.trim()
        : getMonthLabelFromSchedule(candidate.data),
    fileName:
      typeof candidate.fileName === "string" && candidate.fileName.trim()
        ? candidate.fileName.trim()
        : candidate.data.meta.sourceFile || "grafik.xlsx",
    importedAt:
      typeof candidate.importedAt === "string" ? candidate.importedAt : "",
    source: candidate.source === "excel" ? "excel" : "builtin",
    data: candidate.data,
  };
}

export function saveArchive(archive: ArchiveMap): boolean {
  try {
    const ok = safeStorageSet(STORAGE_ARCHIVE_KEY, JSON.stringify(archive));
    if (!ok) {
      console.warn(
        "Nie udało się zapisać archiwum miesięcy w localStorage (brak dostępu lub limit pamięci)."
      );
    }
    return ok;
  } catch (err) {
    console.warn("Nie udało się zapisać archiwum miesięcy w localStorage:", err);
    return false;
  }
}

/**
 * Wczytuje archiwum z `grafik_wwa_archive_v1`, zachowuje wsteczną zgodność
 * z `grafik_wwa_schedule_data_v1` oraz automatycznie dodaje wbudowany miesiąc,
 * jeśli jeszcze go nie ma.
 */
export function loadInitialArchive(defaultSchedule: ScheduleData): {
  archive: ArchiveMap;
  initialActiveMonthKey: string;
} {
  const archive: ArchiveMap = {};
  let mutated = false;

  const raw = safeStorageGet(STORAGE_ARCHIVE_KEY);
  if (raw) {
    try {
      const parsed: unknown = JSON.parse(raw);
      if (parsed && typeof parsed === "object" && !Array.isArray(parsed)) {
        for (const [key, val] of Object.entries(parsed as Record<string, unknown>)) {
          const entry = parseArchiveEntry(key, val);
          if (entry) {
            archive[entry.monthKey] = entry;
          }
        }
      }
    } catch {
      // ignoruj uszkodzone dane
    }
  }

  // Wsteczna zgodność: jeśli w grafik_wwa_schedule_data_v1 jest własny plik,
  // a w archiwum go jeszcze nie ma — dołącz go do archiwum.
  let legacyMonthKey: string | null = null;
  const legacyCustom = loadCustomSchedule();
  if (legacyCustom) {
    const mk = getMonthKeyFromSchedule(legacyCustom.schedule);
    legacyMonthKey = mk;
    if (!archive[mk]) {
      archive[mk] = createArchiveEntry(
        legacyCustom.schedule,
        legacyCustom.fileName,
        "excel",
        legacyCustom.importedAt
      );
      mutated = true;
    }
  }

  // Automatycznie dodaj wbudowany miesiąc, jeśli nie ma go jeszcze w archiwum
  const builtinKey = getMonthKeyFromSchedule(defaultSchedule);
  if (!archive[builtinKey]) {
    archive[builtinKey] = createArchiveEntry(
      defaultSchedule,
      defaultSchedule.meta.sourceFile || "grafik.json",
      "builtin",
      ""
    );
    mutated = true;
  }

  if (mutated) {
    saveArchive(archive);
  }

  // Domyślny aktywny miesiąc: bieżący miesiąc (jeśli w archiwum) -> legacy -> ostatni dostępny
  const now = new Date();
  const todayMonthKey = makeMonthKey(now.getFullYear(), now.getMonth() + 1);
  const sortedKeys = getSortedMonthKeys(archive);

  const initialActiveMonthKey = archive[todayMonthKey]
    ? todayMonthKey
    : legacyMonthKey && archive[legacyMonthKey]
    ? legacyMonthKey
    : archive[builtinKey]
    ? builtinKey
    : sortedKeys[sortedKeys.length - 1];

  return { archive, initialActiveMonthKey };
}

export function getSortedMonthKeys(archive: ArchiveMap): string[] {
  return Object.keys(archive).sort((a, b) => a.localeCompare(b));
}

export function upsertArchiveMonth(
  archive: ArchiveMap,
  data: ScheduleData,
  fileName: string,
  source: ArchiveSource
): { ok: boolean; archive: ArchiveMap; entry: ArchiveEntry } {
  const entry = createArchiveEntry(data, fileName, source);
  const next: ArchiveMap = {
    ...archive,
    [entry.monthKey]: entry,
  };
  const ok = saveArchive(next);
  if (source === "excel") {
    // Zachowaj wsteczną zgodność z grafik_wwa_schedule_data_v1
    saveCustomSchedule(data, entry.fileName);
  }
  return { ok, archive: next, entry };
}

export function removeArchiveMonth(
  archive: ArchiveMap,
  monthKey: string
): { removed: boolean; archive: ArchiveMap } {
  const keys = Object.keys(archive);
  if (keys.length <= 1 || !(monthKey in archive)) {
    return { removed: false, archive };
  }
  const next: ArchiveMap = { ...archive };
  delete next[monthKey];
  saveArchive(next);

  // Jeśli usunięto miesiąc z grafik_wwa_schedule_data_v1, wyczyść też klucz legacy
  const legacyCustom = loadCustomSchedule();
  if (legacyCustom && getMonthKeyFromSchedule(legacyCustom.schedule) === monthKey) {
    clearCustomSchedule();
  }

  return { removed: true, archive: next };
}
