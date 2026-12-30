import type {
  DayEntry,
  OverridesMap,
  ShiftEntry,
  ShiftOverride,
  ShiftType,
} from "../types/schedule";
import { formatDecimalHour, roundHalfHour } from "./schedule";
import {
  safeStorageGet,
  safeStorageRemove,
  safeStorageSet,
} from "./storage";

export const LEGACY_STORAGE_OVERRIDES_KEY = "grafik_wwa_overrides";
export const STORAGE_OVERRIDES_KEY = "grafik_wwa_overrides_v2";

const COMPOSITE_KEY_RE = /^.+__\d{4}-\d{2}-\d{2}$/;

export function makeOverrideKey(personName: string, date: string): string {
  return `${personName}__${date}`;
}

export function parseTimeToken(token: string): number | null {
  const m = token.trim().match(/^(\d{1,2})(?::(\d{2}))?$/);
  if (!m) return null;
  const h = Number(m[1]);
  const mins = m[2] ? Number(m[2]) : 0;
  if (!Number.isFinite(h) || !Number.isFinite(mins) || mins >= 60 || h > 24) {
    return null;
  }
  if (h === 24 && mins > 0) return null;
  return roundHalfHour(h + mins / 60);
}

export function parseOverrideShiftString(
  rawShift: string,
  weekday: string,
  explicitHours?: number
): ShiftEntry {
  const trimmed = rawShift.trim();
  const upper = trimmed.toUpperCase();

  if (!trimmed || upper === "WOLNE") {
    return {
      raw: "WOLNE",
      hours: 0,
      startHour: null,
      endHour: null,
      type: "off",
      label: "WOLNE",
    };
  }

  const parts = trimmed.split(/\s*[-–]\s*/);
  const startHour = parts.length === 2 ? parseTimeToken(parts[0]) : null;
  const endHour = parts.length === 2 ? parseTimeToken(parts[1]) : null;

  const computedHours =
    startHour !== null && endHour !== null && endHour > startHour
      ? roundHalfHour(endHour - startHour)
      : roundHalfHour(explicitHours ?? 0);

  if (computedHours <= 0 || startHour === null || endHour === null) {
    return {
      raw: "WOLNE",
      hours: 0,
      startHour: null,
      endHour: null,
      type: "off",
      label: "WOLNE",
    };
  }

  const isSaturday = weekday.trim().toLowerCase() === "sobota";
  let type: ShiftType;
  let label: string;

  if (isSaturday && startHour <= 9 && endHour >= 19) {
    type = "saturday";
    label = startHour === 8 && endHour === 20 ? "Sobota 8-20" : "Sobota";
  } else if (computedHours >= 10) {
    type = "full";
    label = "I + II zmiana";
  } else if (startHour < 12) {
    type = "morning";
    label = "I zmiana";
  } else {
    type = "afternoon";
    label = "II zmiana";
  }

  return {
    raw: `${formatDecimalHour(startHour)}-${formatDecimalHour(endHour)}`,
    hours: computedHours,
    startHour,
    endHour,
    type,
    label,
  };
}

export function buildShiftString(startHour: number, endHour: number): string {
  return `${formatDecimalHour(startHour)}-${formatDecimalHour(endHour)}`;
}

function parseSingleOverride(val: unknown): ShiftOverride | null {
  if (!val || typeof val !== "object" || Array.isArray(val)) return null;
  const item = val as Partial<ShiftOverride>;
  if (
    typeof item.shift !== "string" ||
    typeof item.hours !== "number" ||
    !Number.isFinite(item.hours)
  ) {
    return null;
  }
  return {
    shift: item.shift,
    hours: roundHalfHour(item.hours),
    originalShift:
      typeof item.originalShift === "string" ? item.originalShift : "",
    originalHours:
      typeof item.originalHours === "number" &&
      Number.isFinite(item.originalHours)
        ? roundHalfHour(item.originalHours)
        : 0,
    note: typeof item.note === "string" ? item.note : "",
  };
}

/**
 * Usuwa stary klucz `grafik_wwa_overrides` (jeśli istnieje) i wczytuje czysty format
 * z `grafik_wwa_overrides_v2`, gdzie każdy klucz ma postać `${personName}__${date}`.
 */
export function loadOverrides(): OverridesMap {
  safeStorageRemove(LEGACY_STORAGE_OVERRIDES_KEY);

  try {
    const raw = safeStorageGet(STORAGE_OVERRIDES_KEY);
    if (!raw) return {};
    const parsed: unknown = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      return {};
    }

    const clean: OverridesMap = {};
    for (const [compositeKey, val] of Object.entries(
      parsed as Record<string, unknown>
    )) {
      if (!COMPOSITE_KEY_RE.test(compositeKey)) continue;
      const normalized = parseSingleOverride(val);
      if (normalized) {
        clean[compositeKey] = normalized;
      }
    }
    return clean;
  } catch {
    return {};
  }
}

export function saveOverrides(overrides: OverridesMap): boolean {
  safeStorageRemove(LEGACY_STORAGE_OVERRIDES_KEY);
  try {
    if (Object.keys(overrides).length === 0) {
      safeStorageRemove(STORAGE_OVERRIDES_KEY);
      return true;
    }
    const ok = safeStorageSet(STORAGE_OVERRIDES_KEY, JSON.stringify(overrides));
    if (!ok) {
      console.warn(
        "Nie udało się zapisać poprawek grafiku w localStorage."
      );
    }
    return ok;
  } catch (err) {
    console.warn("Nie udało się zapisać poprawek grafiku w localStorage:", err);
    return false;
  }
}

export function getOverrideForDay(
  overrides: OverridesMap,
  personName: string,
  date: string
): ShiftOverride | null {
  return overrides[makeOverrideKey(personName, date)] ?? null;
}

/**
 * Jedyna czysta funkcja odczytu efektywnej zmiany danej osoby dla danego dnia.
 * ZAWSZE szuka wyłącznie pod kluczem `${personName}__${day.date}`, nigdy nie mutuje `day`.
 */
export function getEffectiveShift(
  day: DayEntry,
  personName: string,
  overrides: OverridesMap
): ShiftEntry {
  const baseShift = day.shifts[personName];
  const ov = overrides[makeOverrideKey(personName, day.date)];
  if (!ov) {
    return baseShift;
  }
  return parseOverrideShiftString(ov.shift, day.weekday, ov.hours);
}

export function setOverrideForDay(
  overrides: OverridesMap,
  personName: string,
  date: string,
  entry: ShiftOverride
): OverridesMap {
  return {
    ...overrides,
    [makeOverrideKey(personName, date)]: entry,
  };
}

export function removeOverrideForDay(
  overrides: OverridesMap,
  personName: string,
  date: string
): OverridesMap {
  const key = makeOverrideKey(personName, date);
  if (!(key in overrides)) return overrides;
  const next = { ...overrides };
  delete next[key];
  return next;
}

export function isSameAsOriginal(
  candidateStart: number | null,
  candidateEnd: number | null,
  original: ShiftEntry,
  note: string
): boolean {
  if (note.trim().length > 0) return false;
  if (candidateStart === null || candidateEnd === null) {
    return original.type === "off";
  }
  return (
    original.startHour !== null &&
    original.endHour !== null &&
    roundHalfHour(candidateStart) === roundHalfHour(original.startHour) &&
    roundHalfHour(candidateEnd) === roundHalfHour(original.endHour)
  );
}

export function computeEffectiveTrainerStats(
  days: DayEntry[],
  trainerName: string,
  overrides: OverridesMap,
  baseTotalHours: number
): {
  totalHours: number;
  deltaHours: number;
  daysOff: number;
  workingDays: number;
} {
  let totalHours = 0;
  let daysOff = 0;
  let workingDays = 0;

  for (const day of days) {
    const shift = getEffectiveShift(day, trainerName, overrides);
    if (!shift) continue;
    totalHours += shift.hours;
    if (shift.type === "off" || shift.hours <= 0) {
      daysOff += 1;
    } else {
      workingDays += 1;
    }
  }

  const roundedTotal = roundHalfHour(totalHours);
  return {
    totalHours: roundedTotal,
    deltaHours: roundHalfHour(roundedTotal - baseTotalHours),
    daysOff,
    workingDays,
  };
}

export function getEffectiveHoursWorkedUpTo(
  days: DayEntry[],
  trainerName: string,
  overrides: OverridesMap,
  dayIndex: number
): number {
  let sum = 0;
  for (let i = 0; i <= dayIndex && i < days.length; i++) {
    sum += getEffectiveShift(days[i], trainerName, overrides)?.hours ?? 0;
  }
  return roundHalfHour(sum);
}

/** Generuje listę godzin co 30 min od startH do endH włącznie (np. 06:00 .. 24:00) */
export function generateHalfHourOptions(
  startH = 6,
  endH = 24
): Array<{ value: number; label: string }> {
  const opts: Array<{ value: number; label: string }> = [];
  for (let h = startH * 2; h <= endH * 2; h++) {
    const val = h / 2;
    const whole = Math.floor(val);
    const mins = (h % 2) * 30;
    opts.push({
      value: val,
      label: `${String(whole).padStart(2, "0")}:${String(mins).padStart(2, "0")}`,
    });
  }
  return opts;
}
