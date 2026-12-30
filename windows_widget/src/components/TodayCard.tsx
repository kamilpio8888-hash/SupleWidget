import {
  ChevronLeft,
  ChevronRight,
  Clock,
  Coffee,
  Pencil,
  StickyNote,
} from "lucide-react";
import type {
  DayEntry,
  ScheduleMeta,
  ShiftEntry,
  ShiftOverride,
} from "../types/schedule";
import {
  formatHours,
  formatHoursDelta,
  formatShiftRange,
  getShiftStyle,
  getShortMonthName,
  roundHalfHour,
} from "../utils/schedule";

interface TodayCardProps {
  meta: ScheduleMeta;
  dayEntry: DayEntry;
  dayIndex: number;
  totalDays: number;
  shift: ShiftEntry;
  originalShift: ShiftEntry;
  override: ShiftOverride | null;
  onPrevDay: () => void;
  onNextDay: () => void;
  onQuickAdjust: (deltaHours: number) => void;
  onOpenEditor: () => void;
}

export function TodayCard({
  meta,
  dayEntry,
  dayIndex,
  totalDays,
  shift,
  originalShift,
  override,
  onPrevDay,
  onNextDay,
  onQuickAdjust,
  onOpenEditor,
}: TodayCardProps) {
  const style = getShiftStyle(shift.type);
  const canPrev = dayIndex > 0;
  const canNext = dayIndex < totalDays - 1;
  const shortMonth = getShortMonthName(meta.monthNumber);

  const deltaHours = override
    ? roundHalfHour(shift.hours - originalShift.hours)
    : 0;
  const deltaLabel = formatHoursDelta(deltaHours);

  const canMinusOne =
    shift.startHour !== null &&
    shift.endHour !== null &&
    shift.endHour - shift.startHour > 1;
  const canMinusHalf =
    shift.startHour !== null &&
    shift.endHour !== null &&
    shift.endHour - shift.startHour > 0.5;
  const canPlusHalf = shift.endHour === null || shift.endHour <= 23.5;
  const canPlusOne = shift.endHour === null || shift.endHour <= 23;
  const canPlusTwo = shift.endHour === null || shift.endHour <= 22;

  return (
    <section
      aria-label="Wybrany dzień"
      className={`glass-card rounded-xl px-3 py-2 transition-colors ${
        override
          ? "ring-1 ring-amber-500/35 dark:ring-amber-400/30"
          : ""
      }`}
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

      {/* Główna linia: godziny zmiany + ołówek + badge różnicy + typ zmiany */}
      <div className="mt-2 flex items-center justify-between gap-1.5">
        <div className="flex min-w-0 items-center gap-1.5">
          <div
            className={`flex h-7 w-7 shrink-0 items-center justify-center rounded-lg border ${style.badgeBg} ${style.badgeBorder} ${style.badgeText}`}
          >
            {shift.type === "off" ? (
              <Coffee className="h-3.5 w-3.5" />
            ) : (
              <Clock className="h-3.5 w-3.5" />
            )}
          </div>
          <div className="flex min-w-0 flex-wrap items-baseline gap-x-1.5 gap-y-0.5">
            <h1 className="whitespace-nowrap text-[15px] font-bold tracking-tight tabular-nums text-slate-900 dark:text-white">
              {formatShiftRange(shift)}
            </h1>
            {shift.hours > 0 && (
              <span className="whitespace-nowrap text-[11px] font-semibold tabular-nums text-slate-500 dark:text-slate-400">
                • {formatHours(shift.hours)}h
              </span>
            )}
            <button
              id="btn-edit-shift"
              type="button"
              onClick={onOpenEditor}
              title="Edytuj godziny zmiany (co 30 min)"
              className={`inline-flex h-5 w-5 items-center justify-center rounded-md transition-colors ${
                override
                  ? "bg-amber-500/15 text-amber-700 hover:bg-amber-500/25 dark:bg-amber-400/18 dark:text-amber-300 dark:hover:bg-amber-400/28"
                  : "text-slate-400 hover:bg-slate-900/[0.06] hover:text-sky-600 dark:text-slate-500 dark:hover:bg-white/[0.08] dark:hover:text-sky-300"
              }`}
            >
              <Pencil className="h-3 w-3" />
            </button>
          </div>
        </div>

        <div className="flex shrink-0 items-center gap-1">
          {override && (
            <span
              id="override-delta-badge"
              title={`Zmieniono z ${originalShift.raw} (${formatHours(originalShift.hours)}h)`}
              className={`whitespace-nowrap rounded-full px-1.5 py-0.5 text-[9.5px] font-bold tabular-nums ${
                deltaHours < 0
                  ? "bg-rose-500/15 text-rose-700 ring-1 ring-rose-500/30 dark:bg-rose-400/18 dark:text-rose-300 dark:ring-rose-400/30"
                  : "bg-amber-500/15 text-amber-700 ring-1 ring-amber-500/30 dark:bg-amber-400/18 dark:text-amber-300 dark:ring-amber-400/30"
              }`}
            >
              {deltaLabel || "Edytowano"}
            </span>
          )}

          {override?.note && (
            <button
              id="override-note-indicator"
              type="button"
              onClick={onOpenEditor}
              title={`Notatka: ${override.note}`}
              className="flex h-5 w-5 items-center justify-center rounded-md bg-amber-500/12 text-amber-600 transition-colors hover:bg-amber-500/20 dark:bg-amber-400/15 dark:text-amber-300"
            >
              <StickyNote className="h-3 w-3" />
            </button>
          )}

          <span
            className={`inline-flex shrink-0 items-center gap-1 whitespace-nowrap rounded-full border px-2 py-0.5 text-[10px] font-semibold tracking-tight ${style.badgeBg} ${style.badgeText} ${style.badgeBorder}`}
          >
            <span className={`h-1.5 w-1.5 rounded-full ${style.dot}`} />
            {shift.label}
          </span>
        </div>
      </div>

      {/* Dolna linia: szybkie przyciski -1h / -0.5h / +0.5h / +1h / +2h + wolne stanowiska */}
      <div className="mt-1.5 flex items-center justify-between gap-1.5 border-t border-slate-900/[0.06] pt-1.5 dark:border-white/[0.07]">
        <div
          className="flex items-center gap-1"
          aria-label="Szybka korekta godzin"
        >
          <button
            id="btn-quick-minus-one"
            type="button"
            disabled={!canMinusOne}
            onClick={() => onQuickAdjust(-1)}
            title="Skróć zmianę o 1 godzinę"
            className="rounded-md border border-slate-900/10 bg-slate-900/[0.03] px-1.5 py-0.5 text-[9.5px] font-semibold tabular-nums text-slate-600 transition-colors hover:border-rose-500/35 hover:bg-rose-500/10 hover:text-rose-700 disabled:cursor-not-allowed disabled:opacity-35 dark:border-white/10 dark:bg-white/[0.04] dark:text-slate-300 dark:hover:border-rose-400/35 dark:hover:bg-rose-400/12 dark:hover:text-rose-300"
          >
            -1h
          </button>
          <button
            id="btn-quick-minus-half"
            type="button"
            disabled={!canMinusHalf}
            onClick={() => onQuickAdjust(-0.5)}
            title="Skróć zmianę o 30 minut"
            className="rounded-md border border-slate-900/10 bg-slate-900/[0.03] px-1.5 py-0.5 text-[9.5px] font-semibold tabular-nums text-slate-600 transition-colors hover:border-rose-500/35 hover:bg-rose-500/10 hover:text-rose-700 disabled:cursor-not-allowed disabled:opacity-35 dark:border-white/10 dark:bg-white/[0.04] dark:text-slate-300 dark:hover:border-rose-400/35 dark:hover:bg-rose-400/12 dark:hover:text-rose-300"
          >
            -0.5h
          </button>
          <button
            id="btn-quick-plus-half"
            type="button"
            disabled={!canPlusHalf}
            onClick={() => onQuickAdjust(0.5)}
            title="Wydłuż zmianę o 30 minut"
            className="rounded-md border border-slate-900/10 bg-slate-900/[0.03] px-1.5 py-0.5 text-[9.5px] font-semibold tabular-nums text-slate-600 transition-colors hover:border-sky-500/35 hover:bg-sky-500/10 hover:text-sky-700 disabled:cursor-not-allowed disabled:opacity-35 dark:border-white/10 dark:bg-white/[0.04] dark:text-slate-300 dark:hover:border-sky-400/35 dark:hover:bg-sky-400/12 dark:hover:text-sky-300"
          >
            +0.5h
          </button>
          <button
            id="btn-quick-plus-one"
            type="button"
            disabled={!canPlusOne}
            onClick={() => onQuickAdjust(1)}
            title="Wydłuż zmianę o 1 godzinę"
            className="rounded-md border border-slate-900/10 bg-slate-900/[0.03] px-1.5 py-0.5 text-[9.5px] font-semibold tabular-nums text-slate-600 transition-colors hover:border-amber-500/35 hover:bg-amber-500/10 hover:text-amber-700 disabled:cursor-not-allowed disabled:opacity-35 dark:border-white/10 dark:bg-white/[0.04] dark:text-slate-300 dark:hover:border-amber-400/35 dark:hover:bg-amber-400/12 dark:hover:text-amber-300"
          >
            +1h
          </button>
          <button
            id="btn-quick-plus-two"
            type="button"
            disabled={!canPlusTwo}
            onClick={() => onQuickAdjust(2)}
            title="Wydłuż zmianę o 2 godziny"
            className="rounded-md border border-slate-900/10 bg-slate-900/[0.03] px-1.5 py-0.5 text-[9.5px] font-semibold tabular-nums text-slate-600 transition-colors hover:border-amber-500/35 hover:bg-amber-500/10 hover:text-amber-700 disabled:cursor-not-allowed disabled:opacity-35 dark:border-white/10 dark:bg-white/[0.04] dark:text-slate-300 dark:hover:border-amber-400/35 dark:hover:bg-amber-400/12 dark:hover:text-amber-300"
          >
            +2h
          </button>
        </div>

        <span
          title={`Wolne stanowiska: 8–16 (${dayEntry.freeStations.morning8_16}) • 15–22 (${dayEntry.freeStations.evening15_22})`}
          className="whitespace-nowrap text-[10px] tabular-nums text-slate-500 dark:text-slate-400"
        >
          Stan.:{" "}
          <strong className="font-semibold text-slate-700 dark:text-slate-200">
            {dayEntry.freeStations.morning8_16}
          </strong>
          <span className="mx-0.5 text-slate-300 dark:text-slate-600">/</span>
          <strong className="font-semibold text-slate-700 dark:text-slate-200">
            {dayEntry.freeStations.evening15_22}
          </strong>
        </span>
      </div>
    </section>
  );
}
