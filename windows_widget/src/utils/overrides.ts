import type {
  DayEntry,
  OverridesMap,
  ScheduleData,
  ShiftEntry,
  ShiftOverride,
  ShiftType,
} from "../types/schedule";
import { formatDecimalHour, roundHalfHour } from "./schedule";

export const STORAGE_OVERRIDES_KEY = "grafik_wwa_overrides";

const DATE_KEY_RE = /^\d{4}-\d{2}-\d{2}$/;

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
 * Wczytuje poprawki w formacie per-osoba:
 * { "Piotrak Kamil": { "2027-01-14": { shift, hours, originalShift, originalHours, note } } }
 * Stary płaski format ({ "2027-01-14": { ... } }) jest bezpiecznie ignorowany i czyszczony.
 */
export function loadOverrides(): OverridesMap {
  try {
    const raw = localStorage.getItem(STORAGE_OVERRIDES_KEY);
    if (!raw) return {};
    const parsed: unknown = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      return {};
    }

    const clean: OverridesMap = {};
    let hadLegacyEntries = false;

    for (const [personKey, personVal] of Object.entries(
      parsed as Record<string, unknown>
    )) {
      // Stary płaski format miał datę YYYY-MM-DD jako klucz główny lub obiekt z polem "shift"
      if (
        DATE_KEY_RE.test(personKey) ||
        !personVal ||
        typeof personVal !== "object" ||
        Array.isArray(personVal) ||
        "shift" in (personVal as Record<string, unknown>)
      ) {
        hadLegacyEntries = true;
        continue;
      }

      const personDates: Record<string, ShiftOverride> = {};
      for (const [dateKey, overrideVal] of Object.entries(
        personVal as Record<string, unknown>
      )) {
        if (!DATE_KEY_RE.test(dateKey)) continue;
        const normalized = parseSingleOverride(overrideVal);
        if (normalized) {
          personDates[dateKey] = normalized;
        }
      }

      if (Object.keys(personDates).length > 0) {
        clean[personKey] = personDates;
      }
    }

    if (hadLegacyEntries) {
      saveOverrides(clean);
    }

    return clean;
  } catch {
    return {};
  }
}

export function saveOverrides(overrides: OverridesMap): void {
  try {
    const pruned: OverridesMap = {};
    for (const [person, dates] of Object.entries(overrides)) {
      if (dates && Object.keys(dates).length > 0) {
        pruned[person] = dates;
      }
    }
    if (Object.keys(pruned).length === 0) {
      localStorage.removeItem(STORAGE_OVERRIDES_KEY);
    } else {
      localStorage.setItem(STORAGE_OVERRIDES_KEY, JSON.stringify(pruned));
    }
  } catch (err) {
    console.warn("Nie udało się zapisać poprawek grafiku w localStorage:", err);
  }
}

export function getOverrideForDay(
  overrides: OverridesMap,
  personName: string,
  date: string
): ShiftOverride | null {
  return overrides[personName]?.[date] ?? null;
}

export function setOverrideForDay(
  overrides: OverridesMap,
  personName: string,
  date: string,
  entry: ShiftOverride
): OverridesMap {
  return {
    ...overrides,
    [personName]: {
      ...(overrides[personName] ?? {}),
      [date]: entry,
    },
  };
}

export function removeOverrideForDay(
  overrides: OverridesMap,
  personName: string,
  date: string
): OverridesMap {
  const existingPerson = overrides[personName];
  if (!existingPerson || !(date in existingPerson)) return overrides;

  const nextPerson = { ...existingPerson };
  delete nextPerson[date];

  const nextAll = { ...overrides };
  if (Object.keys(nextPerson).length === 0) {
    delete nextAll[personName];
  } else {
    nextAll[personName] = nextPerson;
  }
  return nextAll;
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

/**
 * Nakłada poprawki WYŁĄCZNIE dla konkretnej osoby (`overrides[personName]?.[date]`),
 * dzięki czemu zmiana godzin jednej osoby nigdy nie wpływa na zmiany współpracowników.
 */
export function applyOverridesToDays(
  schedule: ScheduleData,
  overrides: OverridesMap
): DayEntry[] {
  if (Object.keys(overrides).length === 0) {
    return schedule.days;
  }

  return schedule.days.map((day) => {
    let changed = false;
    const nextShifts: Record<string, ShiftEntry> = { ...day.shifts };

    for (const personName of Object.keys(day.shifts)) {
      const ov = overrides[personName]?.[day.date];
      if (!ov) continue;
      nextShifts[personName] = parseOverrideShiftString(
        ov.shift,
        day.weekday,
        ov.hours
      );
      changed = true;
    }

    return changed ? { ...day, shifts: nextShifts } : day;
  });
}

export function computeEffectiveTrainerStats(
  days: DayEntry[],
  trainerName: string,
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
    const shift = day.shifts[trainerName];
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
