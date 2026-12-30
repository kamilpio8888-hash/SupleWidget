import type {
  DayEntry,
  OverlapRange,
  ScheduleData,
  ShiftEntry,
  ShiftType,
} from "../types/schedule";

export const TIMELINE_START = 8;
export const TIMELINE_END = 21;
export const TIMELINE_SPAN = TIMELINE_END - TIMELINE_START; // 13h (8:00 - 21:00)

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

export function formatShiftRange(shift: ShiftEntry): string {
  if (shift.type === "off" || shift.startHour === null || shift.endHour === null) {
    return "Dzień wolny";
  }
  return `${shift.startHour}:00 – ${shift.endHour}:00`;
}

export function formatShiftSummary(shift: ShiftEntry): string {
  if (shift.type === "off" || shift.startHour === null || shift.endHour === null) {
    return "Dzień wolny • 0h";
  }
  return `${shift.startHour}:00 – ${shift.endHour}:00 • ${shift.hours}h`;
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
  if (end <= start) return null;
  return {
    startHour: start,
    endHour: end,
    hours: end - start,
  };
}

export function toTimelinePercent(hour: number): number {
  const clamped = Math.max(TIMELINE_START, Math.min(TIMELINE_END, hour));
  return ((clamped - TIMELINE_START) / TIMELINE_SPAN) * 100;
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
  return sum;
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
  currentIndex: number
): NextSaturdayInfo {
  const currentDay = days[currentIndex];
  const workingSaturdays = days.filter((d) => {
    const s = d.shifts[trainerName];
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
  // Pierwszy roboczy dzień stycznia 2027 (poniedziałek 4 stycznia), żeby widget od razu pokazywał zmiany i oś czasu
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
        badgeBg: "bg-sky-500/15 dark:bg-sky-400/15",
        badgeText: "text-sky-700 dark:text-sky-300",
        badgeBorder: "border-sky-500/25 dark:border-sky-400/25",
        dot: "bg-sky-500 dark:bg-sky-400",
        barFill: "bg-sky-500/75 dark:bg-sky-400/75",
        cellBg: "bg-sky-500/12 dark:bg-sky-400/15",
        cellText: "text-sky-700 dark:text-sky-300",
      };
    case "afternoon":
      return {
        badgeBg: "bg-amber-500/15 dark:bg-amber-400/15",
        badgeText: "text-amber-700 dark:text-amber-300",
        badgeBorder: "border-amber-500/25 dark:border-amber-400/25",
        dot: "bg-amber-500 dark:bg-amber-400",
        barFill: "bg-amber-500/75 dark:bg-amber-400/75",
        cellBg: "bg-amber-500/12 dark:bg-amber-400/15",
        cellText: "text-amber-700 dark:text-amber-300",
      };
    case "saturday":
      return {
        badgeBg: "bg-emerald-500/15 dark:bg-emerald-400/15",
        badgeText: "text-emerald-700 dark:text-emerald-300",
        badgeBorder: "border-emerald-500/25 dark:border-emerald-400/25",
        dot: "bg-emerald-500 dark:bg-emerald-400",
        barFill: "bg-emerald-500/75 dark:bg-emerald-400/75",
        cellBg: "bg-emerald-500/15 dark:bg-emerald-400/20",
        cellText: "text-emerald-700 dark:text-emerald-300",
      };
    case "full":
      return {
        badgeBg: "bg-cyan-500/15 dark:bg-cyan-400/15",
        badgeText: "text-cyan-700 dark:text-cyan-300",
        badgeBorder: "border-cyan-500/25 dark:border-cyan-400/25",
        dot: "bg-cyan-500 dark:bg-cyan-400",
        barFill: "bg-cyan-500/75 dark:bg-cyan-400/75",
        cellBg: "bg-cyan-500/14 dark:bg-cyan-400/18",
        cellText: "text-cyan-700 dark:text-cyan-300",
      };
    case "off":
    default:
      return {
        badgeBg: "bg-slate-500/12 dark:bg-white/[0.06]",
        badgeText: "text-slate-600 dark:text-slate-400",
        badgeBorder: "border-slate-500/20 dark:border-white/[0.09]",
        dot: "bg-slate-400 dark:bg-slate-500",
        barFill: "bg-slate-400/40 dark:bg-slate-600/40",
        cellBg: "bg-slate-500/[0.05] dark:bg-white/[0.025]",
        cellText: "text-slate-400 dark:text-slate-500",
      };
  }
}
