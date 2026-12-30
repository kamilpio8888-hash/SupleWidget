import { ChevronLeft, ChevronRight, Clock, Coffee } from "lucide-react";
import type { DayEntry, ScheduleMeta, ShiftEntry } from "../types/schedule";
import {
  formatShiftRange,
  getShiftStyle,
  getShortMonthName,
} from "../utils/schedule";

interface TodayCardProps {
  meta: ScheduleMeta;
  dayEntry: DayEntry;
  dayIndex: number;
  totalDays: number;
  shift: ShiftEntry;
  onPrevDay: () => void;
  onNextDay: () => void;
}

export function TodayCard({
  meta,
  dayEntry,
  dayIndex,
  totalDays,
  shift,
  onPrevDay,
  onNextDay,
}: TodayCardProps) {
  const style = getShiftStyle(shift.type);
  const canPrev = dayIndex > 0;
  const canNext = dayIndex < totalDays - 1;
  const shortMonth = getShortMonthName(meta.monthNumber);

  return (
    <section
      aria-label="Wybrany dzień"
      className="glass-card rounded-xl px-3 py-2 transition-colors"
    >
      {/* Górny wiersz: nawigacja dni */}
      <div className="flex items-center justify-between gap-2">
        <button
          id="btn-prev-day"
          type="button"
          onClick={onPrevDay}
          disabled={!canPrev}
          title="Poprzedni dzień (←)"
          className="flex h-6 w-6 items-center justify-center rounded-lg border border-slate-900/[0.08] bg-white/70 text-slate-700 transition-all hover:bg-white disabled:cursor-not-allowed disabled:opacity-35 dark:border-white/[0.08] dark:bg-white/[0.05] dark:text-slate-200 dark:hover:bg-white/[0.12]"
        >
          <ChevronLeft className="h-3.5 w-3.5" />
        </button>

        <div className="flex items-center gap-1.5 text-center">
          <span className="text-[11px] font-semibold uppercase tracking-wider text-slate-600 dark:text-slate-300">
            {dayEntry.weekday}
          </span>
          <span className="text-[10px] text-slate-300 dark:text-slate-600">•</span>
          <span className="text-[11px] font-medium tabular-nums text-slate-500 dark:text-slate-400">
            {dayEntry.day} {shortMonth} {meta.year}
          </span>
        </div>

        <button
          id="btn-next-day"
          type="button"
          onClick={onNextDay}
          disabled={!canNext}
          title="Następny dzień (→)"
          className="flex h-6 w-6 items-center justify-center rounded-lg border border-slate-900/[0.08] bg-white/70 text-slate-700 transition-all hover:bg-white disabled:cursor-not-allowed disabled:opacity-35 dark:border-white/[0.08] dark:bg-white/[0.05] dark:text-slate-200 dark:hover:bg-white/[0.12]"
        >
          <ChevronRight className="h-3.5 w-3.5" />
        </button>
      </div>

      {/* Główna linia: godziny zmiany + badge bez przycinania */}
      <div className="mt-2 flex items-center justify-between gap-2">
        <div className="flex items-center gap-2 min-w-0">
          <div
            className={`flex h-7 w-7 shrink-0 items-center justify-center rounded-lg border ${style.badgeBg} ${style.badgeBorder} ${style.badgeText}`}
          >
            {shift.type === "off" ? (
              <Coffee className="h-3.5 w-3.5" />
            ) : (
              <Clock className="h-3.5 w-3.5" />
            )}
          </div>
          <div className="flex items-baseline gap-1.5 whitespace-nowrap">
            <h1 className="text-[15.5px] font-bold tracking-tight tabular-nums text-slate-900 dark:text-white">
              {formatShiftRange(shift)}
            </h1>
            {shift.hours > 0 && (
              <span className="text-[11.5px] font-semibold tabular-nums text-slate-500 dark:text-slate-400">
                • {shift.hours}h
              </span>
            )}
          </div>
        </div>

        <span
          className={`inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-full border px-2 py-0.5 text-[10.5px] font-semibold tracking-tight ${style.badgeBg} ${style.badgeText} ${style.badgeBorder}`}
        >
          <span className={`h-1.5 w-1.5 rounded-full ${style.dot}`} />
          {shift.label}
        </span>
      </div>

      {/* Dolna linia: wolne stanowiska w jednym czytelnym wierszu */}
      <div className="mt-1.5 flex items-center justify-between border-t border-slate-900/[0.06] pt-1.5 text-[10px] text-slate-500 dark:border-white/[0.07] dark:text-slate-400">
        <span>Wolne stanowiska</span>
        <span className="whitespace-nowrap tabular-nums">
          8–16:{" "}
          <strong className="font-semibold text-slate-700 dark:text-slate-200">
            {dayEntry.freeStations.morning8_16}
          </strong>
          <span className="mx-1.5 text-slate-300 dark:text-slate-600">•</span>
          15–22:{" "}
          <strong className="font-semibold text-slate-700 dark:text-slate-200">
            {dayEntry.freeStations.evening15_22}
          </strong>
        </span>
      </div>
    </section>
  );
}
