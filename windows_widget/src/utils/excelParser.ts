import * as XLSX from "xlsx";
import type {
  DayEntry,
  ScheduleData,
  ShiftEntry,
  ShiftType,
  TrainerSummary,
} from "../types/schedule";

import {
  safeStorageGet,
  safeStorageRemove,
  safeStorageSet,
} from "./storage";

export const STORAGE_SCHEDULE_DATA_KEY = "grafik_wwa_schedule_data_v1";
export const LEGACY_STORAGE_CUSTOM_DATA_KEY = "grafik_wwa_custom_data";

export interface StoredScheduleRecord {
  schedule: ScheduleData;
  fileName: string;
  importedAt: string;
}

const SHEET_NAME = "Trenerzy";
const COL_DATE = 0;
const COL_WEEKDAY = 1;
const COL_FREE_8_16 = 22;
const COL_FREE_15_22 = 23;

const ROW_HEADER_IDX = 1; // wiersz 2 w Excelu
const ROW_MONTH_IDX = 2; // wiersz 3 w Excelu
const ROW_DATA_START_IDX = 3; // wiersz 4 w Excelu

const DEFAULT_TRAINER_COLUMNS: Array<[number, number, string]> = [
  [2, 3, "Piotrak Kamil"],
  [4, 5, "Wójtowicz Marcin"],
  [6, 7, "Kamil Rosa"],
  [8, 9, "Monika Wieczorek"],
];

const POLISH_MONTHS = [
  "Styczeń",
  "Luty",
  "Marzec",
  "Kwiecień",
  "Maj",
  "Czerwiec",
  "Lipiec",
  "Sierpień",
  "Wrzesień",
  "Październik",
  "Listopad",
  "Grudzień",
];

const POLISH_WEEKDAYS_SUNDAY_FIRST = [
  "Niedziela",
  "Poniedziałek",
  "Wtorek",
  "Środa",
  "Czwartek",
  "Piątek",
  "Sobota",
];

function slugifyName(name: string): string {
  const map: Record<string, string> = {
    ą: "a",
    ć: "c",
    ę: "e",
    ł: "l",
    ń: "n",
    ó: "o",
    ś: "s",
    ź: "z",
    ż: "z",
  };
  return name
    .toLowerCase()
    .replace(/[ąćęłńóśźż]/g, (ch) => map[ch] ?? ch)
    .replace(/[^a-z0-9]+/g, "-")
    .replace(/^-+|-+$/g, "");
}

function isSummaryLabel(value: unknown): boolean {
  if (typeof value !== "string") return false;
  const normalized = value.trim().toLowerCase();
  return (
    normalized.startsWith("liczba godzin") ||
    normalized.startsWith("liczba dni wolnych") ||
    normalized.startsWith("suma")
  );
}

interface ParsedDateParts {
  year: number;
  month: number; // 1..12
  day: number; // 1..31
}

function parseExcelDate(value: unknown): ParsedDateParts | null {
  if (value === null || value === undefined || value === "") return null;

  if (typeof value === "number" && Number.isFinite(value) && value > 20000) {
    const parsed = XLSX.SSF.parse_date_code(value);
    if (parsed && parsed.y && parsed.m && parsed.d) {
      return { year: parsed.y, month: parsed.m, day: parsed.d };
    }
  }

  if (value instanceof Date && !Number.isNaN(value.getTime())) {
    return {
      year: value.getFullYear(),
      month: value.getMonth() + 1,
      day: value.getDate(),
    };
  }

  if (typeof value === "string") {
    const trimmed = value.trim();
    const iso = trimmed.match(/^(\d{4})[-/.](\d{1,2})[-/.](\d{1,2})/);
    if (iso) {
      return {
        year: Number(iso[1]),
        month: Number(iso[2]),
        day: Number(iso[3]),
      };
    }
    const dmy = trimmed.match(/^(\d{1,2})[./-](\d{1,2})[./-](\d{4})/);
    if (dmy) {
      return {
        year: Number(dmy[3]),
        month: Number(dmy[2]),
        day: Number(dmy[1]),
      };
    }
  }

  return null;
}

function toInt(value: unknown): number {
  if (value === null || value === undefined || value === "") return 0;
  const num = typeof value === "number" ? value : Number(String(value).replace(",", "."));
  return Number.isFinite(num) ? Math.round(num) : 0;
}

function parseShift(
  rawValue: unknown,
  hoursValue: unknown,
  weekday: string
): ShiftEntry {
  const rawStr =
    rawValue === null || rawValue === undefined ? "" : String(rawValue).trim();
  const upper = rawStr.toUpperCase();

  const match = rawStr.match(/^(\d{1,2})\s*[-–]\s*(\d{1,2})$/);
  const startHour = match ? Number(match[1]) : null;
  const endHour = match ? Number(match[2]) : null;

  let hours = toInt(hoursValue);
  if (hours === 0 && startHour !== null && endHour !== null && endHour > startHour) {
    hours = endHour - startHour;
  }

  if (!rawStr || upper === "WOLNE" || hours === 0) {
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
  let shiftType: ShiftType;
  let label: string;

  if (rawStr === "8-20" || (isSaturday && startHour === 8 && endHour === 20)) {
    shiftType = "saturday";
    label = "Sobota 8-20";
  } else if (rawStr === "8-16") {
    shiftType = "morning";
    label = "I zmiana";
  } else if (rawStr === "15-21") {
    shiftType = "afternoon";
    label = "II zmiana";
  } else if (
    startHour !== null &&
    endHour !== null &&
    endHour - startHour >= 10
  ) {
    shiftType = "full";
    label = "I + II zmiana";
  } else if (startHour !== null && startHour < 12) {
    shiftType = "morning";
    label = "I zmiana";
  } else {
    shiftType = "afternoon";
    label = "II zmiana";
  }

  return {
    raw: rawStr,
    hours,
    startHour,
    endHour,
    type: shiftType,
    label,
  };
}

export function parseScheduleWorkbook(
  buffer: ArrayBuffer,
  fileName: string
): ScheduleData {
  const workbook = XLSX.read(buffer, {
    type: "array",
    cellDates: false,
  });

  const matchedSheetName =
    workbook.SheetNames.find((name) => name === SHEET_NAME) ??
    workbook.SheetNames.find(
      (name) => name.trim().toLowerCase() === SHEET_NAME.toLowerCase()
    );

  if (!matchedSheetName) {
    throw new Error(
      `Nie znaleziono arkusza „${SHEET_NAME}” w pliku „${fileName}”.`
    );
  }

  const worksheet = workbook.Sheets[matchedSheetName];
  const rows = XLSX.utils.sheet_to_json<unknown[]>(worksheet, {
    header: 1,
    defval: null,
    raw: true,
    range: 0,
  });

  if (rows.length <= ROW_DATA_START_IDX) {
    throw new Error("Arkusz „Trenerzy” nie zawiera danych dziennych.");
  }

  const headerRow = rows[ROW_HEADER_IDX] ?? [];
  const monthRow = rows[ROW_MONTH_IDX] ?? [];

  const trainersSpec: Array<[number, number, string]> =
    DEFAULT_TRAINER_COLUMNS.map(([shiftCol, hoursCol, fallback]) => {
      const val = headerRow[shiftCol];
      const name =
        val !== null && val !== undefined && String(val).trim()
          ? String(val).trim()
          : fallback;
      return [shiftCol, hoursCol, name];
    });

  const days: DayEntry[] = [];
  const totalsHours: Record<string, number> = {};
  const totalsOff: Record<string, number> = {};
  const totalsWork: Record<string, number> = {};

  for (const [, , name] of trainersSpec) {
    totalsHours[name] = 0;
    totalsOff[name] = 0;
    totalsWork[name] = 0;
  }

  for (let r = ROW_DATA_START_IDX; r < rows.length; r++) {
    const row = rows[r];
    if (!row || row.length === 0) continue;

    const firstCell = row[COL_DATE];
    if (isSummaryLabel(firstCell)) {
      break;
    }

    const parsedDate = parseExcelDate(firstCell);
    if (!parsedDate) {
      // Jeśli zaczęliśmy już zbierać dni i natrafiliśmy na inny wiersz tekstowy po danych, kończymy
      if (days.length > 0 && typeof firstCell === "string" && firstCell.trim()) {
        break;
      }
      continue;
    }

    const rawWeekday = row[COL_WEEKDAY];
    const computedWeekday =
      POLISH_WEEKDAYS_SUNDAY_FIRST[
        new Date(parsedDate.year, parsedDate.month - 1, parsedDate.day).getDay()
      ];
    const weekday =
      rawWeekday !== null && rawWeekday !== undefined && String(rawWeekday).trim()
        ? String(rawWeekday).trim()
        : computedWeekday;

    const isWeekend = ["sobota", "niedziela"].includes(weekday.toLowerCase());
    const freeMorning = toInt(row[COL_FREE_8_16]);
    const freeEvening = toInt(row[COL_FREE_15_22]);

    const shifts: Record<string, ShiftEntry> = {};
    for (const [shiftCol, hoursCol, trainerName] of trainersSpec) {
      const parsedShift = parseShift(row[shiftCol], row[hoursCol], weekday);
      shifts[trainerName] = parsedShift;
      totalsHours[trainerName] += parsedShift.hours;
      if (parsedShift.type === "off") {
        totalsOff[trainerName] += 1;
      } else {
        totalsWork[trainerName] += 1;
      }
    }

    const mm = String(parsedDate.month).padStart(2, "0");
    const dd = String(parsedDate.day).padStart(2, "0");

    days.push({
      date: `${parsedDate.year}-${mm}-${dd}`,
      day: parsedDate.day,
      weekday,
      isWeekend,
      freeStations: {
        morning8_16: freeMorning,
        evening15_22: freeEvening,
      },
      shifts,
    });
  }

  if (days.length === 0) {
    throw new Error(
      "Nie udało się odczytać żadnego dnia z arkusza „Trenerzy” (sprawdź format dat w kolumnie A)."
    );
  }

  const [yearStr, monthStr] = days[0].date.split("-");
  const year = Number(yearStr);
  const monthNumber = Number(monthStr);

  const rawMonthName = monthRow[COL_DATE];
  const monthName =
    typeof rawMonthName === "string" && rawMonthName.trim()
      ? rawMonthName.trim()
      : POLISH_MONTHS[monthNumber - 1] ?? `Miesiąc ${monthNumber}`;

  const trainers: TrainerSummary[] = trainersSpec.map(([, , name]) => ({
    id: slugifyName(name),
    name,
    totalHours: totalsHours[name],
    daysOff: totalsOff[name],
    workingDays: totalsWork[name],
  }));

  return {
    meta: {
      sourceFile: fileName,
      sheet: matchedSheetName,
      month: monthName,
      year,
      monthNumber,
      totalDays: days.length,
    },
    trainers,
    days,
  };
}

export async function parseScheduleFile(file: File): Promise<ScheduleData> {
  const lower = file.name.toLowerCase();
  if (!lower.endsWith(".xlsx") && !lower.endsWith(".xls")) {
    throw new Error("Obsługiwane są tylko pliki Excela (.xlsx / .xls).");
  }
  const buffer = await file.arrayBuffer();
  return parseScheduleWorkbook(buffer, file.name);
}

export function isValidScheduleData(data: unknown): data is ScheduleData {
  if (!data || typeof data !== "object") return false;
  const candidate = data as Partial<ScheduleData>;
  return (
    Boolean(candidate.meta?.month) &&
    typeof candidate.meta?.year === "number" &&
    typeof candidate.meta?.monthNumber === "number" &&
    Array.isArray(candidate.trainers) &&
    candidate.trainers.length > 0 &&
    Array.isArray(candidate.days) &&
    candidate.days.length > 0
  );
}

function parseStoredSchedulePayload(raw: string): StoredScheduleRecord | null {
  try {
    const parsed: unknown = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object") return null;

    // Nowy format: { schedule, fileName, importedAt }
    const wrapped = parsed as Partial<StoredScheduleRecord>;
    if (wrapped.schedule && isValidScheduleData(wrapped.schedule)) {
      return {
        schedule: wrapped.schedule,
        fileName:
          typeof wrapped.fileName === "string" && wrapped.fileName.trim()
            ? wrapped.fileName.trim()
            : wrapped.schedule.meta.sourceFile || "grafik.xlsx",
        importedAt:
          typeof wrapped.importedAt === "string" && wrapped.importedAt.trim()
            ? wrapped.importedAt
            : "",
      };
    }

    // Zgodność wsteczna ze starym surowym formatem ScheduleData
    if (isValidScheduleData(parsed)) {
      return {
        schedule: parsed,
        fileName: parsed.meta.sourceFile || "grafik.xlsx",
        importedAt: "",
      };
    }

    return null;
  } catch {
    return null;
  }
}

export function loadCustomSchedule(): StoredScheduleRecord | null {
  const raw = safeStorageGet(STORAGE_SCHEDULE_DATA_KEY);
  if (raw) {
    const parsed = parseStoredSchedulePayload(raw);
    if (parsed) return parsed;
  }

  // Jednorazowa migracja ze starszego klucza grafik_wwa_custom_data (jeśli istnieje)
  const legacyRaw = safeStorageGet(LEGACY_STORAGE_CUSTOM_DATA_KEY);
  if (legacyRaw) {
    const migrated = parseStoredSchedulePayload(legacyRaw);
    if (migrated) {
      safeStorageSet(STORAGE_SCHEDULE_DATA_KEY, JSON.stringify(migrated));
      safeStorageRemove(LEGACY_STORAGE_CUSTOM_DATA_KEY);
      return migrated;
    }
  }

  return null;
}

export function saveCustomSchedule(
  data: ScheduleData,
  fileName?: string
): { ok: boolean; record: StoredScheduleRecord } {
  const record: StoredScheduleRecord = {
    schedule: data,
    fileName: (fileName || data.meta.sourceFile || "grafik.xlsx").trim(),
    importedAt: new Date().toISOString(),
  };

  let ok = false;
  try {
    const serialized = JSON.stringify(record);
    ok = safeStorageSet(STORAGE_SCHEDULE_DATA_KEY, serialized);
    if (ok) {
      safeStorageRemove(LEGACY_STORAGE_CUSTOM_DATA_KEY);
    } else {
      console.warn(
        "Nie udało się zapisać grafiku w localStorage (brak dostępu lub limit pamięci)."
      );
    }
  } catch (err) {
    console.warn("Nie udało się zapisać grafiku w localStorage:", err);
  }

  return { ok, record };
}

export function clearCustomSchedule(): void {
  safeStorageRemove(STORAGE_SCHEDULE_DATA_KEY);
  safeStorageRemove(LEGACY_STORAGE_CUSTOM_DATA_KEY);
}
