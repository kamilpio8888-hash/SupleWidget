import type {
  DayEntry,
  OverlapRange,
  ScheduleData,
  ShiftEntry,
  ShiftType,
} from "../types/schedule";

export const DEFAULT_TIMELINE_START = 7;
export const DEFAULT_TIMELINE_END = 22;

export const WEEKDAY_SHORT: Record<string, string> = {
  Poniedziałek: "Pon",
  Wtorek: "Wt",
  Środa: "Śr",
  Czwartek: "Czw",
  Piątek: "Pt",
  Sobota: "Sob",
  Niedziela: "Nd",
};

export const MONTH_SHORT: string[] = [
  "sty",
  "lut",
  "mar",
  "kwi",
  "maj",
  "cze",
  "lip",
  "sie",
  "wrz",
  "paź",
  "lis",
  "gru",
];

export function getShortMonthName(monthNumber: number): string {
  return MONTH_SHORT[monthNumber - 1] ?? "";
}

export function roundHalfHour(value: number): number {
  return Math.round(value * 2) / 2;
}

export function formatHours(hours: number): string {
  const rounded = roundHalfHour(hours);
  return Number.isInteger(rounded) ? `${rounded}` : rounded.toFixed(1);
}

export function formatPlNumber(value: number, decimals = 1): string {
  const safe = Number.isFinite(value) ? value : 0;
  try {
    return safe.toLocaleString("pl-PL", {
      minimumFractionDigits: decimals,
      maximumFractionDigits: decimals,
    });
  } catch {
    return safe.toFixed(decimals).replace(".", ",");
  }
}

export function formatHoursDelta(delta: number): string {
  const rounded = roundHalfHour(delta);
  if (rounded === 0) return "";
  const sign = rounded > 0 ? "+" : "";
  return `${sign}${formatHours(rounded)}h`;
}

export function formatDecimalHour(hour: number): string {
  const rounded = roundHalfHour(hour);
  const whole = Math.floor(rounded);
  const mins = Math.round((rounded - whole) * 60);
  return `${whole}:${String(mins).padStart(2, "0")}`;
}

export function formatPaddedHour(hour: number): string {
  const rounded = roundHalfHour(hour);
  const whole = Math.floor(rounded);
  const mins = Math.round((rounded - whole) * 60);
  return `${String(whole).padStart(2, "0")}:${String(mins).padStart(2, "0")}`;
}

export function formatShortPaddedHour(hour: number): string {
  const rounded = roundHalfHour(hour);
  const whole = Math.floor(rounded);
  const mins = Math.round((rounded - whole) * 60);
  const hh = String(whole).padStart(2, "0");
  return mins === 0 ? hh : `${hh}:${String(mins).padStart(2, "0")}`;
}

export function formatUniformShiftRange(
  startHour: number | null,
  endHour: number | null,
  offLabel = "WOLNE"
): string {
  if (startHour === null || endHour === null) {
    return offLabel;
  }
  return `${formatPaddedHour(startHour)}–${formatPaddedHour(endHour)}`;
}

export function formatShortPaddedShift(shift: ShiftEntry): string {
  if (shift.type === "off" || shift.startHour === null || shift.endHour === null) {
    return "WOLNE";
  }
  return `${formatShortPaddedHour(shift.startHour)}–${formatShortPaddedHour(shift.endHour)}`;
}

export function formatCompactHour(hour: number): string {
  const rounded = roundHalfHour(hour);
  const whole = Math.floor(rounded);
  const mins = Math.round((rounded - whole) * 60);
  return mins === 0 ? `${whole}` : `${whole}:${String(mins).padStart(2, "0")}`;
}

export function formatCompactShift(shift: ShiftEntry): string {
  if (shift.type === "off" || shift.startHour === null || shift.endHour === null) {
    return "WOLNE";
  }
  return `${formatCompactHour(shift.startHour)}-${formatCompactHour(shift.endHour)}`;
}

export function formatShiftRange(shift: ShiftEntry): string {
  if (shift.type === "off" || shift.startHour === null || shift.endHour === null) {
    return "Dzień wolny";
  }
  return formatUniformShiftRange(shift.startHour, shift.endHour, "Dzień wolny");
}

export function formatShiftSummary(shift: ShiftEntry): string {
  if (shift.type === "off" || shift.startHour === null || shift.endHour === null) {
    return "Dzień wolny • 0h";
  }
  return `${formatUniformShiftRange(shift.startHour, shift.endHour)} • ${formatHours(shift.hours)}h`;
}

export function formatShortName(fullName: string): string {
  const parts = fullName.trim().split(/\s+/);
  if (parts.length <= 1) return fullName;
  return `${parts[0]} ${parts[1][0]}.`;
}

export function getInitials(fullName: string): string {
  return fullName
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() ?? "")
    .join("");
}

export function computeOverlap(
  primary: ShiftEntry,
  other: ShiftEntry
): OverlapRange | null {
  if (
    primary.startHour === null ||
    primary.endHour === null ||
    other.startHour === null ||
    other.endHour === null
  ) {
    return null;
  }
  const start = Math.max(primary.startHour, other.startHour);
  const end = Math.min(primary.endHour, other.endHour);
  const hours = roundHalfHour(end - start);
  if (hours <= 0) return null;
  return {
    startHour: roundHalfHour(start),
    endHour: roundHalfHour(end),
    hours,
  };
}

export function computeTimelineBounds(shifts: ShiftEntry[]): {
  start: number;
  end: number;
  ticks: number[];
} {
  let minStart = DEFAULT_TIMELINE_START;
  let maxEnd = DEFAULT_TIMELINE_END;

  for (const s of shifts) {
    if (s.startHour !== null && s.startHour < minStart) {
      minStart = Math.max(0, Math.floor(s.startHour));
    }
    if (s.endHour !== null && s.endHour > maxEnd) {
      maxEnd = s.endHour;
    }
  }

  let end = DEFAULT_TIMELINE_END;
  if (maxEnd > 23) {
    end = 24;
  } else if (maxEnd > 22) {
    end = 23;
  }

  const start = minStart < 7 ? Math.floor(minStart) : 7;

  let ticks: number[];
  if (start === 7 && end === 22) {
    ticks = [7, 10, 13, 16, 19, 22];
  } else if (start === 7 && end === 23) {
    ticks = [7, 11, 15, 19, 23];
  } else if (start === 7 && end === 24) {
    ticks = [7, 11, 15, 19, 24];
  } else {
    const step = end - start > 15 ? 4 : 3;
    ticks = [start];
    for (let h = start + step; h < end; h += step) {
      if (end - h >= 2) ticks.push(h);
    }
    ticks.push(end);
  }

  return { start, end, ticks };
}

export function toTimelinePercent(
  hour: number,
  start = DEFAULT_TIMELINE_START,
  end = DEFAULT_TIMELINE_END
): number {
  const span = Math.max(1, end - start);
  const clamped = Math.max(start, Math.min(end, hour));
  return ((clamped - start) / span) * 100;
}

export function getHoursWorkedUpTo(
  days: DayEntry[],
  trainerName: string,
  dayIndex: number
): number {
  let sum = 0;
  for (let i = 0; i <= dayIndex && i < days.length; i++) {
    sum += days[i].shifts[trainerName]?.hours ?? 0;
  }
  return roundHalfHour(sum);
}

export interface NextSaturdayInfo {
  day: DayEntry | null;
  daysUntil: number | null;
  isToday: boolean;
  wasEarlier: boolean;
  earlierDay: DayEntry | null;
}

export function getNextWorkingSaturday(
  days: DayEntry[],
  trainerName: string,
  currentIndex: number,
  resolveShift?: (day: DayEntry, person: string) => ShiftEntry
): NextSaturdayInfo {
  const currentDay = days[currentIndex];
  const workingSaturdays = days.filter((d) => {
    const s = resolveShift ? resolveShift(d, trainerName) : d.shifts[trainerName];
    return (
      d.weekday.toLowerCase() === "sobota" &&
      s &&
      (s.type === "saturday" || s.raw === "8-20" || s.hours > 0)
    );
  });

  if (workingSaturdays.length === 0) {
    return {
      day: null,
      daysUntil: null,
      isToday: false,
      wasEarlier: false,
      earlierDay: null,
    };
  }

  const upcoming = workingSaturdays.find((d) => d.day >= currentDay.day);
  if (upcoming) {
    const diff = upcoming.day - currentDay.day;
    return {
      day: upcoming,
      daysUntil: diff,
      isToday: diff === 0,
      wasEarlier: false,
      earlierDay: null,
    };
  }

  return {
    day: null,
    daysUntil: null,
    isToday: false,
    wasEarlier: true,
    earlierDay: workingSaturdays[workingSaturdays.length - 1],
  };
}

export function getDefaultDayIndex(schedule: ScheduleData): number {
  const now = new Date();
  if (
    now.getFullYear() === schedule.meta.year &&
    now.getMonth() + 1 === schedule.meta.monthNumber
  ) {
    const idx = schedule.days.findIndex((d) => d.day === now.getDate());
    if (idx !== -1) return idx;
  }
  const firstWorkIdx = schedule.days.findIndex((d) =>
    Object.values(d.shifts).some((s) => s.hours > 0)
  );
  return firstWorkIdx !== -1 ? firstWorkIdx : 0;
}

export function getMonthLeadingEmptyCells(year: number, monthNumber: number): number {
  // JS getDay(): 0=Nd, 1=Pn ... 6=So -> przekształcamy na 0=Pn ... 6=Nd
  const jsDay = new Date(year, monthNumber - 1, 1).getDay();
  return (jsDay + 6) % 7;
}

export interface LiveShiftStatus {
  state: "upcoming" | "active" | "ended";
  label: string;
}

export function isSameLocalDate(dateIso: string, now: Date): boolean {
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, "0");
  const d = String(now.getDate()).padStart(2, "0");
  return dateIso === `${y}-${m}-${d}`;
}

function formatDurationMinutes(totalMinutes: number): string {
  const safe = Math.max(1, Math.round(totalMinutes));
  const h = Math.floor(safe / 60);
  const m = safe % 60;
  if (h > 0 && m > 0) return `${h}h ${m}m`;
  if (h > 0) return `${h}h`;
  return `${m}m`;
}

export function getLiveShiftStatus(
  dateIso: string,
  shift: ShiftEntry,
  now: Date
): LiveShiftStatus | null {
  if (!isSameLocalDate(dateIso, now)) return null;
  if (shift.type === "off" || shift.startHour === null || shift.endHour === null) {
    return null;
  }

  const nowMins = now.getHours() * 60 + now.getMinutes();
  const startMins = Math.round(shift.startHour * 60);
  const endMins = Math.round(shift.endHour * 60);

  if (nowMins < startMins) {
    return {
      state: "upcoming",
      label: `Start za ${formatDurationMinutes(startMins - nowMins)}`,
    };
  }
  if (nowMins < endMins) {
    return {
      state: "active",
      label: `Trwa • do końca ${formatDurationMinutes(endMins - nowMins)}`,
    };
  }
  return {
    state: "ended",
    label: "Zakończona",
  };
}

export interface ShiftStyleTokens {
  badgeBg: string;
  badgeText: string;
  badgeBorder: string;
  dot: string;
  barFill: string;
  cellBg: string;
  cellText: string;
}

export function getShiftStyle(type: ShiftType): ShiftStyleTokens {
  switch (type) {
    case "morning":
      return {
        badgeBg: "bg-sky-500/15 dark:bg-cyan-400/15",
        badgeText: "text-sky-700 dark:text-cyan-300",
        badgeBorder: "border-sky-500/30 dark:border-cyan-400/30",
        dot: "bg-sky-500 dark:bg-cyan-400",
        barFill:
          "bg-gradient-to-r from-sky-500 via-cyan-400 to-sky-400 shadow-[inset_0_1px_0_rgba(255,255,255,0.4),0_0_10px_rgba(56,189,248,0.32)]",
        cellBg: "bg-sky-500/12 dark:bg-sky-400/15",
        cellText: "text-sky-700 dark:text-sky-300",
      };
    case "afternoon":
      return {
        badgeBg: "bg-amber-500/15 dark:bg-amber-400/15",
        badgeText: "text-amber-700 dark:text-amber-300",
        badgeBorder: "border-amber-500/30 dark:border-amber-400/30",
        dot: "bg-amber-500 dark:bg-amber-400",
        barFill:
          "bg-gradient-to-r from-amber-500 via-amber-400 to-orange-400 shadow-[inset_0_1px_0_rgba(255,255,255,0.42),0_0_10px_rgba(251,191,36,0.32)]",
        cellBg: "bg-amber-500/12 dark:bg-amber-400/15",
        cellText: "text-amber-700 dark:text-amber-300",
      };
    case "saturday":
      return {
        badgeBg: "bg-emerald-500/15 dark:bg-emerald-400/15",
        badgeText: "text-emerald-700 dark:text-emerald-300",
        badgeBorder: "border-emerald-500/30 dark:border-emerald-400/30",
        dot: "bg-emerald-500 dark:bg-emerald-400",
        barFill:
          "bg-gradient-to-r from-emerald-500 via-teal-400 to-emerald-400 shadow-[inset_0_1px_0_rgba(255,255,255,0.4),0_0_10px_rgba(52,211,153,0.32)]",
        cellBg: "bg-emerald-500/15 dark:bg-emerald-400/20",
        cellText: "text-emerald-700 dark:text-emerald-300",
      };
    case "full":
      return {
        badgeBg: "bg-cyan-500/15 dark:bg-cyan-400/15",
        badgeText: "text-cyan-700 dark:text-cyan-300",
        badgeBorder: "border-cyan-500/30 dark:border-cyan-400/30",
        dot: "bg-cyan-500 dark:bg-cyan-400",
        barFill:
          "bg-gradient-to-r from-cyan-500 via-sky-400 to-teal-400 shadow-[inset_0_1px_0_rgba(255,255,255,0.4),0_0_10px_rgba(34,211,238,0.34)]",
        cellBg: "bg-cyan-500/14 dark:bg-cyan-400/18",
        cellText: "text-cyan-700 dark:text-cyan-300",
      };
    case "off":
    default:
      return {
        badgeBg: "bg-slate-500/12 dark:bg-white/[0.06]",
        badgeText: "text-slate-600 dark:text-slate-300",
        badgeBorder: "border-slate-500/20 dark:border-white/[0.1]",
        dot: "bg-slate-400 dark:bg-slate-500",
        barFill: "bg-slate-400/40 dark:bg-slate-600/40",
        cellBg: "bg-slate-500/[0.05] dark:bg-white/[0.025]",
        cellText: "text-slate-400 dark:text-slate-500",
      };
  }
}
