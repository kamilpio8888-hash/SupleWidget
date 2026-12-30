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

  if (isSaturday && startHour === 8 && endHour >= 19) {
    type = "saturday";
    label = endHour === 20 ? "Sobota 8-20" : "Sobota";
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

export function loadOverrides(): OverridesMap {
  try {
    const raw = localStorage.getItem(STORAGE_OVERRIDES_KEY);
    if (!raw) return {};
    const parsed: unknown = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      return {};
    }
    const clean: OverridesMap = {};
    for (const [dateKey, val] of Object.entries(
      parsed as Record<string, unknown>
    )) {
      if (!val || typeof val !== "object") continue;
      const item = val as Partial<ShiftOverride>;
      if (
        typeof item.shift === "string" &&
        typeof item.hours === "number" &&
        Number.isFinite(item.hours)
      ) {
        clean[dateKey] = {
          shift: item.shift,
          hours: roundHalfHour(item.hours),
          originalShift:
            typeof item.originalShift === "string" ? item.originalShift : "",
          originalHours:
            typeof item.originalHours === "number"
              ? roundHalfHour(item.originalHours)
              : 0,
          note: typeof item.note === "string" ? item.note : "",
          trainer: typeof item.trainer === "string" ? item.trainer : undefined,
        };
      }
    }
    return clean;
  } catch {
    return {};
  }
}

export function saveOverrides(overrides: OverridesMap): void {
  try {
    if (Object.keys(overrides).length === 0) {
      localStorage.removeItem(STORAGE_OVERRIDES_KEY);
    } else {
      localStorage.setItem(STORAGE_OVERRIDES_KEY, JSON.stringify(overrides));
    }
  } catch (err) {
    console.warn("Nie udało się zapisać poprawek grafiku w localStorage:", err);
  }
}

export function getOverrideForDay(
  overrides: OverridesMap,
  date: string,
  trainerName: string
): ShiftOverride | null {
  const entry = overrides[date];
  if (!entry) return null;
  if (entry.trainer && entry.trainer !== trainerName) return null;
  return entry;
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

export function applyOverridesToDays(
  schedule: ScheduleData,
  overrides: OverridesMap,
  activeTrainer: string
): DayEntry[] {
  return schedule.days.map((day) => {
    const ov = getOverrideForDay(overrides, day.date, activeTrainer);
    if (!ov) return day;

    const overriddenShift = parseOverrideShiftString(
      ov.shift,
      day.weekday,
      ov.hours
    );
    return {
      ...day,
      shifts: {
        ...day.shifts,
        [activeTrainer]: overriddenShift,
      },
    };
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
