export type ShiftType = "morning" | "afternoon" | "full" | "saturday" | "off";

export interface ShiftEntry {
  raw: string;
  hours: number;
  startHour: number | null;
  endHour: number | null;
  type: ShiftType;
  label: string;
}

export interface ShiftOverride {
  shift: string; // np. "7:00-18:00" lub "WOLNE"
  hours: number; // np. 11 lub 0
  originalShift: string; // np. "8-16"
  originalHours: number; // np. 8
  note: string;
}

/** Struktura w localStorage ("grafik_wwa_overrides_v2"): klucz to zawsze `${personName}__${date}` */
export type OverridesMap = Record<string, ShiftOverride>;

export interface FreeStations {
  morning8_16: number;
  evening15_22: number;
}

export interface DayEntry {
  date: string; // YYYY-MM-DD
  day: number;
  weekday: string;
  isWeekend: boolean;
  freeStations: FreeStations;
  shifts: Record<string, ShiftEntry>;
}

export interface TrainerSummary {
  id: string;
  name: string;
  totalHours: number;
  daysOff: number;
  workingDays: number;
}

export interface ScheduleMeta {
  sourceFile: string;
  sheet: string;
  month: string;
  year: number;
  monthNumber: number;
  totalDays: number;
}

export interface ScheduleData {
  meta: ScheduleMeta;
  trainers: TrainerSummary[];
  days: DayEntry[];
}

export interface OverlapRange {
  startHour: number;
  endHour: number;
  hours: number;
}
