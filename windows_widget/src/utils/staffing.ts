import type { DayEntry, OverridesMap, ShiftEntry } from "../types/schedule";
import { getEffectiveShift } from "./overrides";
import {
  formatHours,
  formatUniformShiftRange,
  getShortMonthName,
  roundHalfHour,
} from "./schedule";

export interface DayStaffingInfo {
  workingCount: number;
  teamSize: number;
  workingNames: string[];
  label: string;
}

/**
 * Wspólna funkcja liczenia obsady dnia po uwzględnieniu nadpisań godzin (`grafik_wwa_overrides_v2`).
 * Używana spójnie w TodayCard ("Stan.: X/Y"), MonthView (komórki + sygnał słabej obsady) i Mini-trybie.
 */
export function computeDayStaffing(
  dayEntry: DayEntry,
  trainerNames: string[],
  overrides: OverridesMap
): DayStaffingInfo {
  const workingNames: string[] = [];
  for (const name of trainerNames) {
    const shift = getEffectiveShift(dayEntry, name, overrides);
    if (shift && shift.type !== "off" && shift.hours > 0) {
      workingNames.push(name);
    }
  }
  const workingCount = workingNames.length;
  const teamSize = trainerNames.length;
  return {
    workingCount,
    teamSize,
    workingNames,
    label: `${workingCount}/${teamSize}`,
  };
}

export interface DayPeakOccupancyInfo {
  /** Maksymalna liczba osób pracujących jednocześnie w tym samym 30-min oknie */
  peakOccupied: number;
  /** Realna liczba wolnych stanowisk w godzinie szczytu */
  freeAtPeak: number;
  maxStations: number;
  /** Początek i koniec okna szczytowego (np. 15 i 16 -> "15:00–16:00") */
  startHour: number | null;
  endHour: number | null;
  rangeLabel: string | null;
  /** Nazwiska pracujące w szczycie */
  peakNames: string[];
  /** True gdy w oknie szczytu zazębiają się różne zmiany (np. I zmiana + II zmiana) */
  hasOverlapPeak: boolean;
}

/**
 * Wylicza szczyt jednoczesnej obsady dnia z krokiem 30-minutowym na podstawie faktycznych
 * godzin pracy wszystkich osób (z uwzględnieniem nadpisań `grafik_wwa_overrides_v2`).
 */
export function computeDayPeakOccupancy(
  dayEntry: DayEntry,
  trainerNames: string[],
  overrides: OverridesMap,
  maxStations = 6
): DayPeakOccupancyInfo {
  const activeShifts: Array<{
    name: string;
    startHour: number;
    endHour: number;
  }> = [];

  for (const name of trainerNames) {
    const shift = getEffectiveShift(dayEntry, name, overrides);
    if (
      shift &&
      shift.type !== "off" &&
      shift.hours > 0 &&
      shift.startHour !== null &&
      shift.endHour !== null &&
      shift.endHour > shift.startHour
    ) {
      activeShifts.push({
        name,
        startHour: shift.startHour,
        endHour: shift.endHour,
      });
    }
  }

  if (activeShifts.length === 0) {
    return {
      peakOccupied: 0,
      freeAtPeak: maxStations,
      maxStations,
      startHour: null,
      endHour: null,
      rangeLabel: null,
      peakNames: [],
      hasOverlapPeak: false,
    };
  }

  // Skanuj wszystkie 30-minutowe przedziały od 00:00 do 24:00
  let peakOccupied = 0;
  const slots: Array<{ start: number; names: string[]; distinctRanges: number }> = [];

  for (let half = 0; half < 48; half++) {
    const slotStart = half / 2;
    const names: string[] = [];
    const ranges = new Set<string>();
    for (const s of activeShifts) {
      if (s.startHour <= slotStart && slotStart < s.endHour) {
        names.push(s.name);
        ranges.add(`${s.startHour}-${s.endHour}`);
      }
    }
    if (names.length > 0) {
      if (names.length > peakOccupied) {
        peakOccupied = names.length;
      }
      slots.push({ start: slotStart, names, distinctRanges: ranges.size });
    }
  }

  // Wybierz ciągłe okno szczytowe (preferując okno, w którym zazębiają się różne zmiany)
  const peakSlots = slots.filter((s) => s.names.length === peakOccupied);
  const overlapPeakSlot = peakSlots.find((s) => s.distinctRanges >= 2);
  const anchorSlot = overlapPeakSlot ?? peakSlots[0];

  let startHour = anchorSlot.start;
  let endHour = anchorSlot.start + 0.5;
  const peakNamesSet = new Set<string>(anchorSlot.names);
  let hasOverlapPeak = anchorSlot.distinctRanges >= 2;

  // Rozszerz w prawo ciągłe sąsiednie sloty o tej samej maksymalnej liczbie osób
  const startIdx = peakSlots.indexOf(anchorSlot);
  for (let i = startIdx + 1; i < peakSlots.length; i++) {
    if (Math.abs(peakSlots[i].start - endHour) < 0.01) {
      endHour = peakSlots[i].start + 0.5;
      peakSlots[i].names.forEach((n) => peakNamesSet.add(n));
      if (peakSlots[i].distinctRanges >= 2) hasOverlapPeak = true;
    } else {
      break;
    }
  }

  const freeAtPeak = Math.max(0, maxStations - peakOccupied);
  return {
    peakOccupied,
    freeAtPeak,
    maxStations,
    startHour,
    endHour,
    rangeLabel: formatUniformShiftRange(startHour, endHour),
    peakNames: Array.from(peakNamesSet),
    hasOverlapPeak,
  };
}

export type SwapCandidateGroup = "free" | "otherShift" | "sameShift";

export interface SwapCandidate {
  name: string;
  firstName: string;
  group: SwapCandidateGroup;
  theirShift: ShiftEntry;
  theirRangeLabel: string;
  /** Różnica godzin w miesiącu po zamianie dla aktywnego użytkownika (theirHours - myHours) */
  hoursDelta: number;
  prevDayLabel: string | null;
  nextDayLabel: string | null;
  /** Najkrótsza przerwa odpoczynku < 11h (w godzinach), jeśli zamiana naruszałaby 11h odpoczynku */
  restWarningHours: number | null;
  restWarningDetail: string | null;
  copyMessage: string;
}

export interface SwapAnalysisResult {
  myShift: ShiftEntry;
  myRangeLabel: string;
  free: SwapCandidate[];
  otherShift: SwapCandidate[];
  sameShift: SwapCandidate[];
}

const POLISH_FIRST_NAMES = new Set([
  "kamil",
  "marcin",
  "monika",
  "anna",
  "piotr",
  "paweł",
  "pawel",
  "michał",
  "michal",
  "tomasz",
  "jakub",
  "mateusz",
  "dawid",
  "łukasz",
  "lukasz",
  "krzysztof",
  "adam",
  "bartosz",
  "bartek",
  "karolina",
  "katarzyna",
  "magdalena",
  "natalia",
  "agnieszka",
  "aleksandra",
  "julia",
  "martyna",
  "weronika",
  "dominika",
  "patrycja",
  "patryk",
  "szymon",
  "filip",
  "maciej",
  "rafał",
  "rafal",
  "sebastian",
  "damian",
  "grzegorz",
  "marek",
  "wojciech",
  "jan",
  "robert",
  "daniel",
  "artur",
  "przemysław",
  "przemyslaw",
]);

export function extractFirstName(fullName: string): string {
  const parts = fullName.trim().split(/\s+/).filter(Boolean);
  if (parts.length <= 1) return parts[0] ?? fullName;
  const firstLower = parts[0].toLowerCase();
  const secondLower = parts[1].toLowerCase();
  if (POLISH_FIRST_NAMES.has(firstLower)) return parts[0];
  if (POLISH_FIRST_NAMES.has(secondLower)) return parts[1];
  return parts[0];
}

function isWorkingShift(shift: ShiftEntry | undefined): shift is ShiftEntry {
  return Boolean(
    shift &&
      shift.type !== "off" &&
      shift.hours > 0 &&
      shift.startHour !== null &&
      shift.endHour !== null
  );
}

function formatAdjacentLabel(shift: ShiftEntry | undefined): string | null {
  if (!shift) return null;
  if (!isWorkingShift(shift)) return "WOLNE";
  return formatUniformShiftRange(shift.startHour, shift.endHour, "WOLNE");
}

function computeRestGaps(
  prevShift: ShiftEntry | undefined,
  proposedShift: ShiftEntry,
  nextShift: ShiftEntry | undefined
): { minGap: number | null; detail: string | null } {
  if (!isWorkingShift(proposedShift)) {
    return { minGap: null, detail: null };
  }

  let minGap: number | null = null;
  let detail: string | null = null;

  if (isWorkingShift(prevShift)) {
    const gapBefore = roundHalfHour(24 - prevShift.endHour! + proposedShift.startHour!);
    if (gapBefore < 11) {
      minGap = gapBefore;
      detail = `po wczorajszej zmianie (${formatHours(gapBefore)}h odpoczynku)`;
    }
  }

  if (isWorkingShift(nextShift)) {
    const gapAfter = roundHalfHour(24 - proposedShift.endHour! + nextShift.startHour!);
    if (gapAfter < 11 && (minGap === null || gapAfter < minGap)) {
      minGap = gapAfter;
      detail = `przed jutrzejszą zmianą (${formatHours(gapAfter)}h odpoczynku)`;
    }
  }

  return { minGap, detail };
}

function buildSwapCopyMessage(params: {
  firstName: string;
  dayEntry: DayEntry;
  monthNumber: number;
  myShift: ShiftEntry;
  theirShift: ShiftEntry;
}): string {
  const { firstName, dayEntry, monthNumber, myShift, theirShift } = params;
  const shortMonth = getShortMonthName(monthNumber);
  const weekdayLower = dayEntry.weekday.toLowerCase();
  const datePart = `${weekdayLower} ${dayEntry.day} ${shortMonth}`;

  if (isWorkingShift(myShift)) {
    const myRange = formatUniformShiftRange(myShift.startHour, myShift.endHour);
    if (isWorkingShift(theirShift)) {
      const theirRange = formatUniformShiftRange(
        theirShift.startHour,
        theirShift.endHour
      );
      return `Cześć ${firstName}, czy możemy się zamienić w ${datePart}? Mam ${myRange} (Ty masz ${theirRange}).`;
    }
    return `Cześć ${firstName}, czy możemy się zamienić w ${datePart}? Mam ${myRange}.`;
  }

  return `Cześć ${firstName}, w ${datePart} mam WOLNE — jeśli potrzebujesz zamiany, mogę przejąć Twoją zmianę.`;
}

export function analyzeSwapCandidates(params: {
  dayEntry: DayEntry;
  monthNumber: number;
  prevDay: DayEntry | null;
  nextDay: DayEntry | null;
  selectedTrainer: string;
  trainerNames: string[];
  overrides: OverridesMap;
}): SwapAnalysisResult {
  const {
    dayEntry,
    monthNumber,
    prevDay,
    nextDay,
    selectedTrainer,
    trainerNames,
    overrides,
  } = params;

  const myShift = getEffectiveShift(dayEntry, selectedTrainer, overrides);
  const myRangeLabel = isWorkingShift(myShift)
    ? formatUniformShiftRange(myShift.startHour, myShift.endHour)
    : "WOLNE";

  const myPrevShift = prevDay
    ? getEffectiveShift(prevDay, selectedTrainer, overrides)
    : undefined;
  const myNextShift = nextDay
    ? getEffectiveShift(nextDay, selectedTrainer, overrides)
    : undefined;

  const free: SwapCandidate[] = [];
  const otherShift: SwapCandidate[] = [];
  const sameShift: SwapCandidate[] = [];

  for (const name of trainerNames) {
    if (name === selectedTrainer) continue;

    const theirShift = getEffectiveShift(dayEntry, name, overrides);
    const theirWorking = isWorkingShift(theirShift);
    const myWorking = isWorkingShift(myShift);

    const theirRangeLabel = theirWorking
      ? formatUniformShiftRange(theirShift.startHour, theirShift.endHour)
      : "WOLNE";

    const theirPrevShift = prevDay
      ? getEffectiveShift(prevDay, name, overrides)
      : undefined;
    const theirNextShift = nextDay
      ? getEffectiveShift(nextDay, name, overrides)
      : undefined;

    let group: SwapCandidateGroup;
    if (!theirWorking) {
      group = "free";
    } else if (
      myWorking &&
      theirShift.startHour === myShift.startHour &&
      theirShift.endHour === myShift.endHour
    ) {
      group = "sameShift";
    } else {
      group = "otherShift";
    }

    // Sprawdzenie 11h przerwy:
    // - dla kandydata przyjmującego moją zmianę (myShift),
    // - oraz (przy wymianie zmian) dla mnie przyjmującego zmianę kandydata (theirShift).
    const colleagueGap = computeRestGaps(theirPrevShift, myShift, theirNextShift);
    const myGap = computeRestGaps(myPrevShift, theirShift, myNextShift);

    let restWarningHours: number | null = null;
    let restWarningDetail: string | null = null;

    if (colleagueGap.minGap !== null) {
      restWarningHours = colleagueGap.minGap;
      restWarningDetail = `Dla ${extractFirstName(name)}: ${colleagueGap.detail}`;
    }
    if (
      myGap.minGap !== null &&
      (restWarningHours === null || myGap.minGap < restWarningHours)
    ) {
      restWarningHours = myGap.minGap;
      restWarningDetail = `Dla Ciebie: ${myGap.detail}`;
    }

    const firstName = extractFirstName(name);
    const candidate: SwapCandidate = {
      name,
      firstName,
      group,
      theirShift,
      theirRangeLabel,
      hoursDelta: roundHalfHour((theirShift?.hours ?? 0) - (myShift?.hours ?? 0)),
      prevDayLabel: formatAdjacentLabel(theirPrevShift),
      nextDayLabel: formatAdjacentLabel(theirNextShift),
      restWarningHours,
      restWarningDetail,
      copyMessage: buildSwapCopyMessage({
        firstName,
        dayEntry,
        monthNumber,
        myShift,
        theirShift,
      }),
    };

    if (group === "free") {
      free.push(candidate);
    } else if (group === "otherShift") {
      otherShift.push(candidate);
    } else {
      sameShift.push(candidate);
    }
  }

  // Sortuj kandydatów w grupie: najpierw bez ostrzeżenia o 11h przerwie
  const bySafeFirst = (a: SwapCandidate, b: SwapCandidate) => {
    const aWarn = a.restWarningHours !== null ? 1 : 0;
    const bWarn = b.restWarningHours !== null ? 1 : 0;
    if (aWarn !== bWarn) return aWarn - bWarn;
    return Math.abs(a.hoursDelta) - Math.abs(b.hoursDelta);
  };

  free.sort(bySafeFirst);
  otherShift.sort(bySafeFirst);

  return {
    myShift,
    myRangeLabel,
    free,
    otherShift,
    sameShift,
  };
}
