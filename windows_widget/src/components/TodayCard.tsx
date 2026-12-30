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
      style={{ padding: "var(--pad-card)" }}
      className={`glass-card shrink-0 min-w-0 rounded-xl transition-colors ${
        override
          ? "ring-1 ring-amber-500/35 dark:ring-amber-400/30"
          : ""
      }`}
    >
      {/* Górny wiersz: nawigacja dni */}
      <div className="flex items-center justify-between gap-[var(--gap-sm)]">
        <button
          id="btn-prev-day"
          type="button"
          onClick={onPrevDay}
          disabled={!canPrev}
          title="Poprzedni dzień (←)"
          className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] shrink-0 items-center justify-center rounded-lg border border-slate-900/[0.09] bg-white/75 text-slate-700 transition-all hover:bg-white disabled:cursor-not-allowed disabled:opacity-35 dark:border-white/[0.1] dark:bg-white/[0.06] dark:text-slate-200 dark:hover:bg-white/[0.12]"
        >
          <ChevronLeft className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
        </button>

        <div className="flex min-w-0 items-center gap-1.5 text-center">
          <span className="truncate whitespace-nowrap text-[length:clamp(12.5px,2vmin,15px)] font-bold uppercase tracking-wide text-slate-800 dark:text-slate-100">
            {dayEntry.weekday}
          </span>
          <span className="text-[length:var(--text-xs)] text-slate-400 dark:text-slate-500">
            •
          </span>
          <span className="whitespace-nowrap text-[length:clamp(12.5px,2vmin,15px)] font-medium tabular-nums tracking-normal text-slate-600 dark:text-slate-300">
            {dayEntry.day} {shortMonth} {meta.year}
          </span>
        </div>

        <button
          id="btn-next-day"
          type="button"
          onClick={onNextDay}
          disabled={!canNext}
          title="Następny dzień (→)"
          className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] shrink-0 items-center justify-center rounded-lg border border-slate-900/[0.09] bg-white/75 text-slate-700 transition-all hover:bg-white disabled:cursor-not-allowed disabled:opacity-35 dark:border-white/[0.1] dark:bg-white/[0.06] dark:text-slate-200 dark:hover:bg-white/[0.12]"
        >
          <ChevronRight className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
        </button>
      </div>

      {/* Główna linia nad suwakiem: wyraźny zakres godzin + czas + ołówek + badge różnicy + typ zmiany */}
      <div className="mt-[var(--gap-sm)] flex items-center justify-between gap-2">
        <div className="flex min-w-0 items-center gap-2">
          <div
            className={`flex h-[var(--btn-sz)] w-[var(--btn-sz)] shrink-0 items-center justify-center rounded-lg border ${style.badgeBg} ${style.badgeBorder} ${style.badgeText}`}
          >
            {shift.type === "off" ? (
              <Coffee className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
            ) : (
              <Clock className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
            )}
          </div>
          <div className="flex min-w-0 items-baseline gap-2">
            <h1 className="truncate whitespace-nowrap text-[length:var(--text-shift)] font-bold leading-tight tabular-nums tracking-normal text-slate-950 dark:text-white">
              {formatShiftRange(shift)}
            </h1>
            {shift.hours > 0 && (
              <span className="shrink-0 whitespace-nowrap text-[length:clamp(12.5px,1.95vmin,14.5px)] font-semibold tabular-nums tracking-normal text-slate-600 dark:text-slate-300">
                • {formatHours(shift.hours)}h
              </span>
            )}
            <button
              id="btn-edit-shift"
              type="button"
              onClick={onOpenEditor}
              title="Otwórz edytor zmiany (presety, notatka)"
              className={`inline-flex h-[clamp(20px,3vmin,24px)] w-[clamp(20px,3vmin,24px)] shrink-0 items-center justify-center self-center rounded-md transition-colors ${
                override
                  ? "bg-amber-500/15 text-amber-700 hover:bg-amber-500/25 dark:bg-amber-400/18 dark:text-amber-300 dark:hover:bg-amber-400/28"
                  : "text-slate-500 hover:bg-slate-900/[0.06] hover:text-sky-600 dark:text-slate-300 dark:hover:bg-white/[0.08] dark:hover:text-sky-300"
              }`}
            >
              <Pencil className="h-[clamp(11px,1.7vmin,14px)] w-[clamp(11px,1.7vmin,14px)]" />
            </button>
          </div>
        </div>

        <div className="flex shrink-0 items-center gap-1.5">
          {override && (
            <span
              id="override-delta-badge"
              title={`Zmieniono z ${originalShift.raw} (${formatHours(originalShift.hours)}h)`}
              className={`whitespace-nowrap rounded-full px-2 py-0.5 text-[length:var(--text-xs)] font-bold tabular-nums tracking-normal ${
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
              className="flex h-[clamp(20px,3vmin,24px)] w-[clamp(20px,3vmin,24px)] items-center justify-center rounded-md bg-amber-500/12 text-amber-600 transition-colors hover:bg-amber-500/20 dark:bg-amber-400/15 dark:text-amber-300"
            >
              <StickyNote className="h-[clamp(11px,1.7vmin,14px)] w-[clamp(11px,1.7vmin,14px)]" />
            </button>
          )}

          <span
            className={`inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-full border px-2 py-0.5 text-[length:clamp(11.5px,1.75vmin,13px)] font-semibold tracking-normal ${style.badgeBg} ${style.badgeText} ${style.badgeBorder}`}
          >
            <span className={`h-1.5 w-1.5 rounded-full ${style.dot}`} />
            {shift.label}
          </span>
        </div>
      </div>

      {/* Sekcja dwustronnego suwaka (07:00 – 22:00) lub przycisk "Dodaj zmianę" dla dnia WOLNE */}
      <div className="mt-[var(--gap-sm)] border-t border-slate-900/[0.07] pt-[var(--gap-sm)] dark:border-white/[0.08]">
        {isWorking ? (
          <>
            <div className="mb-1 flex items-center justify-between gap-2 text-[length:clamp(11px,1.65vmin,12.5px)]">
              <span
                title={`Wolne stanowiska: 8–16 (${dayEntry.freeStations.morning8_16}) • 15–22 (${dayEntry.freeStations.evening15_22})`}
                className="truncate whitespace-nowrap tabular-nums tracking-normal text-slate-600 dark:text-slate-300"
              >
                <span className="compact-hide-sub">
                  Przesuń Start / Koniec{" "}
                  <span className="text-slate-400 dark:text-slate-500">•</span>{" "}
                </span>
                Stan.:{" "}
                <strong className="font-semibold text-slate-900 dark:text-white">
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
                  className="inline-flex shrink-0 items-center gap-1 whitespace-nowrap rounded-md bg-amber-500/14 px-2 py-0.5 text-[length:var(--text-xs)] font-semibold text-amber-700 transition-colors hover:bg-amber-500/24 dark:bg-amber-400/18 dark:text-amber-300 dark:hover:bg-amber-400/28"
                >
                  <RotateCcw className="h-[clamp(10px,1.5vmin,12px)] w-[clamp(10px,1.5vmin,12px)]" />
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
              className="inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-lg border border-sky-500/35 bg-sky-500/12 px-3 py-1 text-[length:var(--text-sm)] font-semibold text-sky-700 transition-colors hover:bg-sky-500/20 dark:border-sky-400/35 dark:bg-sky-400/15 dark:text-sky-300 dark:hover:bg-sky-400/25"
            >
              <Plus className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
              Dodaj zmianę
            </button>

            <div className="flex min-w-0 items-center gap-2">
              {override && (
                <button
                  id="btn-restore-inline"
                  type="button"
                  onClick={onRestoreDay}
                  title={`Przywróć z grafiku (${originalShift.raw})`}
                  className="inline-flex shrink-0 items-center gap-1 whitespace-nowrap rounded-md bg-amber-500/14 px-2 py-0.5 text-[length:var(--text-xs)] font-semibold text-amber-700 transition-colors hover:bg-amber-500/24 dark:bg-amber-400/18 dark:text-amber-300 dark:hover:bg-amber-400/28"
                >
                  <RotateCcw className="h-[clamp(10px,1.5vmin,12px)] w-[clamp(10px,1.5vmin,12px)]" />
                  Przywróć z grafiku
                </button>
              )}
              <span
                title={`Wolne stanowiska: 8–16 (${dayEntry.freeStations.morning8_16}) • 15–22 (${dayEntry.freeStations.evening15_22})`}
                className="whitespace-nowrap text-[length:var(--text-xs)] tabular-nums tracking-normal text-slate-600 dark:text-slate-300"
              >
                Stan.:{" "}
                <strong className="font-semibold text-slate-900 dark:text-white">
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
