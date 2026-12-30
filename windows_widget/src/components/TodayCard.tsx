import {
  ChevronLeft,
  ChevronRight,
  Clock,
  Coffee,
  Pencil,
  Plus,
  RotateCcw,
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
import { DualRangeSlider } from "./DualRangeSlider";

interface TodayCardProps {
  meta: ScheduleMeta;
  selectedTrainer: string;
  dayEntry: DayEntry;
  dayIndex: number;
  totalDays: number;
  shift: ShiftEntry;
  originalShift: ShiftEntry;
  override: ShiftOverride | null;
  onPrevDay: () => void;
  onNextDay: () => void;
  onSliderChange: (nextStart: number, nextEnd: number) => void;
  onAddDefaultShift: () => void;
  onRestoreDay: () => void;
  onOpenEditor: () => void;
}

export function TodayCard({
  meta,
  selectedTrainer,
  dayEntry,
  dayIndex,
  totalDays,
  shift,
  originalShift,
  override,
  onPrevDay,
  onNextDay,
  onSliderChange,
  onAddDefaultShift,
  onRestoreDay,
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
  const isWorking =
    shift.type !== "off" &&
    shift.startHour !== null &&
    shift.endHour !== null;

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

      {/* Główna linia nad suwakiem: przedział godzin + ołówek + badge różnicy + typ zmiany */}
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
            <h1 className="whitespace-nowrap text-[14.5px] font-bold tracking-tight tabular-nums text-slate-900 dark:text-white">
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
              title="Otwórz edytor zmiany (presety, notatka)"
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

      {/* Sekcja dwustronnego suwaka (07:00 – 22:00) lub przycisk "Dodaj zmianę" dla dnia WOLNE */}
      <div className="mt-2 border-t border-slate-900/[0.06] pt-1.5 dark:border-white/[0.07]">
        {isWorking ? (
          <>
            <div className="mb-0.5 flex items-center justify-between gap-2 text-[10px]">
              <span
                title={`Wolne stanowiska: 8–16 (${dayEntry.freeStations.morning8_16}) • 15–22 (${dayEntry.freeStations.evening15_22})`}
                className="tabular-nums text-slate-500 dark:text-slate-400"
              >
                Przesuń Start / Koniec{" "}
                <span className="text-slate-300 dark:text-slate-600">•</span>{" "}
                Stan.:{" "}
                <strong className="font-semibold text-slate-700 dark:text-slate-200">
                  {dayEntry.freeStations.morning8_16}/
                  {dayEntry.freeStations.evening15_22}
                </strong>
              </span>

              {override && (
                <button
                  id="btn-restore-inline"
                  type="button"
                  onClick={onRestoreDay}
                  title={`Przywróć z grafiku (${originalShift.raw})`}
                  className="inline-flex shrink-0 items-center gap-1 rounded-md bg-amber-500/12 px-1.5 py-0.5 text-[9.5px] font-semibold text-amber-700 transition-colors hover:bg-amber-500/22 dark:bg-amber-400/15 dark:text-amber-300 dark:hover:bg-amber-400/25"
                >
                  <RotateCcw className="h-2.5 w-2.5" />
                  Przywróć z grafiku
                </button>
              )}
            </div>

            <DualRangeSlider
              key={`${selectedTrainer}__${dayEntry.date}`}
              startHour={shift.startHour!}
              endHour={shift.endHour!}
              isModified={Boolean(override)}
              onChange={onSliderChange}
            />
          </>
        ) : (
          <div className="flex items-center justify-between gap-2 py-0.5">
            <button
              id="btn-add-shift"
              type="button"
              onClick={onAddDefaultShift}
              className="inline-flex items-center gap-1.5 rounded-lg border border-sky-500/30 bg-sky-500/12 px-2.5 py-1 text-[11px] font-semibold text-sky-700 transition-colors hover:bg-sky-500/20 dark:border-sky-400/30 dark:bg-sky-400/15 dark:text-sky-300 dark:hover:bg-sky-400/25"
            >
              <Plus className="h-3.5 w-3.5" />
              Dodaj zmianę
            </button>

            <div className="flex items-center gap-2">
              {override && (
                <button
                  id="btn-restore-inline"
                  type="button"
                  onClick={onRestoreDay}
                  title={`Przywróć z grafiku (${originalShift.raw})`}
                  className="inline-flex items-center gap-1 rounded-md bg-amber-500/12 px-1.5 py-1 text-[10px] font-semibold text-amber-700 transition-colors hover:bg-amber-500/22 dark:bg-amber-400/15 dark:text-amber-300 dark:hover:bg-amber-400/25"
                >
                  <RotateCcw className="h-2.5 w-2.5" />
                  Przywróć z grafiku
                </button>
              )}
              <span
                title={`Wolne stanowiska: 8–16 (${dayEntry.freeStations.morning8_16}) • 15–22 (${dayEntry.freeStations.evening15_22})`}
                className="whitespace-nowrap text-[10px] tabular-nums text-slate-500 dark:text-slate-400"
              >
                Stan.:{" "}
                <strong className="font-semibold text-slate-700 dark:text-slate-200">
                  {dayEntry.freeStations.morning8_16}/
                  {dayEntry.freeStations.evening15_22}
                </strong>
              </span>
            </div>
          </div>
        )}
      </div>
    </section>
  );
}
