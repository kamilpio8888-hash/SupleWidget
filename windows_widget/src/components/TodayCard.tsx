import {
  ArrowLeftRight,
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
import type { DayNoteEntry } from "../utils/notes";
import {
  formatHours,
  formatHoursDelta,
  formatShiftRange,
  getLiveShiftStatus,
  getShiftStyle,
  getShortMonthName,
  isSameLocalDate,
  roundHalfHour,
} from "../utils/schedule";
import type { DayStaffingInfo } from "../utils/staffing";
import { DualRangeSlider } from "./DualRangeSlider";

interface TodayCardProps {
  meta: ScheduleMeta;
  selectedTrainer: string;
  dayEntry: DayEntry;
  canPrev: boolean;
  canNext: boolean;
  shift: ShiftEntry;
  originalShift: ShiftEntry;
  override: ShiftOverride | null;
  dayNote: DayNoteEntry | null;
  staffing: DayStaffingInfo;
  now: Date;
  onPrevDay: () => void;
  onNextDay: () => void;
  onJumpToday: () => void;
  onSliderChange: (nextStart: number, nextEnd: number) => void;
  onAddDefaultShift: () => void;
  onRestoreDay: () => void;
  onOpenEditor: () => void;
  onOpenNote: () => void;
  onOpenSwap: () => void;
}

export function TodayCard({
  meta,
  selectedTrainer,
  dayEntry,
  canPrev,
  canNext,
  shift,
  originalShift,
  override,
  dayNote,
  staffing,
  now,
  onPrevDay,
  onNextDay,
  onJumpToday,
  onSliderChange,
  onAddDefaultShift,
  onRestoreDay,
  onOpenEditor,
  onOpenNote,
  onOpenSwap,
}: TodayCardProps) {
  const style = getShiftStyle(shift.type);
  const shortMonth = getShortMonthName(meta.monthNumber);
  const isToday = isSameLocalDate(dayEntry.date, now);

  const deltaHours = override
    ? roundHalfHour(shift.hours - originalShift.hours)
    : 0;
  const deltaLabel = formatHoursDelta(deltaHours);
  const isWorking =
    shift.type !== "off" &&
    shift.startHour !== null &&
    shift.endHour !== null;

  const liveStatus = getLiveShiftStatus(dayEntry.date, shift, now);

  const glowClass =
    shift.type === "morning"
      ? "today-glow-morning"
      : shift.type === "afternoon"
      ? "today-glow-afternoon"
      : shift.type === "saturday"
      ? "today-glow-saturday"
      : shift.type === "full"
      ? "today-glow-full"
      : "today-glow-off";

  const staffingTooltip =
    staffing.workingNames.length > 0
      ? `Obsada: ${staffing.label} (${staffing.workingNames.join(", ")}) • Wolne stanowiska: 8–16 (${dayEntry.freeStations.morning8_16}), 15–22 (${dayEntry.freeStations.evening15_22})`
      : `Obsada: ${staffing.label} (brak pracujących) • Wolne stanowiska: 8–16 (${dayEntry.freeStations.morning8_16}), 15–22 (${dayEntry.freeStations.evening15_22})`;

  const noteText = dayNote?.text ?? "";

  return (
    <section
      aria-label="Wybrany dzień"
      style={{ padding: "var(--pad-card)" }}
      className={`glass-card ${glowClass} shrink-0 min-w-0 rounded-xl transition-all duration-200 ${
        override
          ? "ring-1 ring-amber-500/40 dark:ring-amber-400/35"
          : ""
      }`}
    >
      {/* Górny wiersz: nawigacja dni + szybki powrót "Dziś" */}
      <div className="flex items-center justify-between gap-[var(--gap-sm)]">
        <button
          id="btn-prev-day"
          type="button"
          onClick={onPrevDay}
          disabled={!canPrev}
          title="Poprzedni dzień (←)"
          className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] shrink-0 items-center justify-center rounded-lg border border-slate-900/[0.09] bg-white/75 text-slate-700 transition-all duration-150 hover:border-sky-500/35 hover:bg-white disabled:cursor-not-allowed disabled:opacity-35 dark:border-white/[0.1] dark:bg-white/[0.06] dark:text-slate-200 dark:hover:border-cyan-400/35 dark:hover:bg-white/[0.12]"
        >
          <ChevronLeft className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
        </button>

        <div
          key={dayEntry.date}
          className="day-fade-enter flex min-w-0 items-center justify-center gap-1.5 text-center"
        >
          <span className="truncate whitespace-nowrap text-[length:clamp(12.5px,2vmin,15px)] font-bold uppercase tracking-wide text-slate-800 dark:text-slate-100">
            {dayEntry.weekday}
          </span>
          <span className="text-[length:var(--text-xs)] text-slate-400 dark:text-slate-500">
            •
          </span>
          <span className="whitespace-nowrap text-[length:clamp(12.5px,2vmin,15px)] font-medium tabular-nums tracking-normal text-slate-600 dark:text-slate-300">
            {dayEntry.day} {shortMonth} {meta.year}
          </span>
          {!isToday && (
            <button
              id="btn-jump-today"
              type="button"
              onClick={onJumpToday}
              title="Wróć do dzisiejszej daty (T)"
              className="ml-0.5 shrink-0 whitespace-nowrap rounded-full border border-sky-500/35 bg-sky-500/12 px-2 py-0.5 text-[length:var(--text-2xs)] font-semibold text-sky-700 backdrop-blur-md transition-colors duration-150 hover:bg-sky-500/22 dark:border-cyan-400/35 dark:bg-cyan-400/15 dark:text-cyan-300 dark:hover:bg-cyan-400/25"
            >
              Dziś
            </button>
          )}
        </div>

        <button
          id="btn-next-day"
          type="button"
          onClick={onNextDay}
          disabled={!canNext}
          title="Następny dzień (→)"
          className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] shrink-0 items-center justify-center rounded-lg border border-slate-900/[0.09] bg-white/75 text-slate-700 transition-all duration-150 hover:border-sky-500/35 hover:bg-white disabled:cursor-not-allowed disabled:opacity-35 dark:border-white/[0.1] dark:bg-white/[0.06] dark:text-slate-200 dark:hover:border-cyan-400/35 dark:hover:bg-white/[0.12]"
        >
          <ChevronRight className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
        </button>
      </div>

      {/* Główna linia: zakres godzin + czas + ikony (edycja, notatka, zamiana) + status na żywo + badge zmiany */}
      <div
        key={`shift-${dayEntry.date}`}
        className="day-fade-enter mt-[var(--gap-sm)] flex flex-wrap items-center justify-between gap-x-2 gap-y-1"
      >
        <div className="flex min-w-0 items-center gap-2">
          <div
            className={`flex h-[var(--btn-sz)] w-[var(--btn-sz)] shrink-0 items-center justify-center rounded-lg border transition-colors duration-200 ${style.badgeBg} ${style.badgeBorder} ${style.badgeText}`}
          >
            {shift.type === "off" ? (
              <Coffee className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
            ) : (
              <Clock className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
            )}
          </div>
          <div className="flex min-w-0 items-baseline gap-1.5">
            <h1 className="truncate whitespace-nowrap text-[length:var(--text-shift)] font-bold leading-tight tabular-nums tracking-normal text-slate-950 dark:text-white">
              {formatShiftRange(shift)}
            </h1>
            {shift.hours > 0 && (
              <span className="shrink-0 whitespace-nowrap text-[length:clamp(12.5px,1.95vmin,14.5px)] font-semibold tabular-nums tracking-normal text-slate-600 dark:text-slate-300">
                • {formatHours(shift.hours)}h
              </span>
            )}
            <div className="flex shrink-0 items-center gap-0.5 self-center">
              <button
                id="btn-edit-shift"
                type="button"
                onClick={onOpenEditor}
                title="Edytuj godziny zmiany (presety)"
                className={`inline-flex h-[clamp(20px,3vmin,24px)] w-[clamp(20px,3vmin,24px)] shrink-0 items-center justify-center rounded-md transition-colors duration-150 ${
                  override
                    ? "bg-amber-500/15 text-amber-700 hover:bg-amber-500/25 dark:bg-amber-400/18 dark:text-amber-300 dark:hover:bg-amber-400/28"
                    : "text-slate-500 hover:bg-slate-900/[0.06] hover:text-sky-600 dark:text-slate-300 dark:hover:bg-white/[0.08] dark:hover:text-cyan-300"
                }`}
              >
                <Pencil className="h-[clamp(11px,1.7vmin,14px)] w-[clamp(11px,1.7vmin,14px)]" />
              </button>

              <button
                id="btn-open-note"
                type="button"
                onClick={onOpenNote}
                title={
                  noteText
                    ? `Notatka: ${noteText} (N)`
                    : "Dodaj krótką notatkę do dnia (N)"
                }
                aria-pressed={Boolean(noteText)}
                className={`inline-flex h-[clamp(20px,3vmin,24px)] w-[clamp(20px,3vmin,24px)] shrink-0 items-center justify-center rounded-md transition-colors duration-150 ${
                  noteText
                    ? "bg-amber-500/18 text-amber-700 ring-1 ring-amber-500/35 hover:bg-amber-500/26 dark:bg-amber-400/20 dark:text-amber-300 dark:ring-amber-400/35 dark:hover:bg-amber-400/30"
                    : "text-slate-500 hover:bg-slate-900/[0.06] hover:text-amber-600 dark:text-slate-300 dark:hover:bg-white/[0.08] dark:hover:text-amber-300"
                }`}
              >
                <StickyNote className="h-[clamp(11px,1.7vmin,14px)] w-[clamp(11px,1.7vmin,14px)]" />
              </button>

              <button
                id="btn-open-swap"
                type="button"
                onClick={onOpenSwap}
                title="Z kim mogę się zamienić? (S)"
                className="inline-flex h-[clamp(20px,3vmin,24px)] w-[clamp(20px,3vmin,24px)] shrink-0 items-center justify-center rounded-md text-slate-500 transition-colors duration-150 hover:bg-slate-900/[0.06] hover:text-sky-600 dark:text-slate-300 dark:hover:bg-white/[0.08] dark:hover:text-cyan-300"
              >
                <ArrowLeftRight className="h-[clamp(11px,1.7vmin,14px)] w-[clamp(11px,1.7vmin,14px)]" />
              </button>
            </div>
          </div>
        </div>

        <div className="flex shrink-0 flex-wrap items-center gap-1.5">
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

          {/* Status na żywo — wyświetlany WYŁĄCZNIE dla dzisiejszej daty */}
          {liveStatus && (
            <span
              id="live-shift-status"
              data-live-state={liveStatus.state}
              className={`inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-full border px-2 py-0.5 text-[length:var(--text-2xs)] font-semibold tabular-nums tracking-normal ${
                liveStatus.state === "active"
                  ? "border-emerald-500/35 bg-emerald-500/15 text-emerald-700 shadow-[0_0_12px_rgba(16,185,129,0.28)] dark:border-emerald-400/35 dark:bg-emerald-400/15 dark:text-emerald-300"
                  : liveStatus.state === "upcoming"
                  ? "border-sky-500/30 bg-sky-500/12 text-sky-700 dark:border-cyan-400/30 dark:bg-cyan-400/12 dark:text-cyan-300"
                  : "border-slate-500/25 bg-slate-500/10 text-slate-600 dark:border-white/12 dark:bg-white/[0.06] dark:text-slate-300"
              }`}
            >
              {liveStatus.state === "active" && (
                <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-emerald-500 shadow-[0_0_6px_rgba(52,211,153,0.9)] dark:bg-emerald-400" />
              )}
              {liveStatus.label}
            </span>
          )}

          <span
            className={`inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-full border px-2 py-0.5 text-[length:clamp(11.5px,1.75vmin,13px)] font-semibold tracking-normal ${style.badgeBg} ${style.badgeText} ${style.badgeBorder}`}
          >
            <span className={`h-1.5 w-1.5 rounded-full ${style.dot}`} />
            {shift.label}
          </span>
        </div>
      </div>

      {/* Subtelna 1-linijkowa kapsułka podglądu notatki (tylko gdy dzień ma notatkę — zero pustego miejsca bez niej) */}
      {noteText && (
        <button
          id="day-note-preview"
          type="button"
          onClick={onOpenNote}
          title={noteText}
          className="mt-1.5 flex w-full min-w-0 items-center gap-1.5 rounded-lg border border-amber-500/25 bg-amber-500/[0.08] px-2 py-0.5 text-left text-[length:var(--text-2xs)] font-medium text-amber-800 transition-colors hover:bg-amber-500/[0.14] dark:border-amber-400/25 dark:bg-amber-400/[0.1] dark:text-amber-200 dark:hover:bg-amber-400/[0.16]"
        >
          <StickyNote className="h-3 w-3 shrink-0 text-amber-600 dark:text-amber-300" />
          <span className="truncate whitespace-nowrap">{noteText}</span>
        </button>
      )}

      {/* Sekcja dwustronnego suwaka (07:00 – 22:00) lub przycisk "Dodaj zmianę" dla dnia WOLNE */}
      <div className="mt-[var(--gap-sm)] border-t border-slate-900/[0.07] pt-[var(--gap-sm)] dark:border-white/[0.08]">
        {isWorking ? (
          <>
            <div className="mb-1 flex items-center justify-between gap-2 text-[length:clamp(11px,1.65vmin,12.5px)]">
              <span
                id="today-staffing-label"
                title={staffingTooltip}
                className="truncate whitespace-nowrap tabular-nums tracking-normal text-slate-600 dark:text-slate-300"
              >
                <span className="compact-hide-sub">
                  Przesuń Start / Koniec{" "}
                  <span className="text-slate-400 dark:text-slate-500">•</span>{" "}
                </span>
                Stan.:{" "}
                <strong className="font-semibold text-slate-900 dark:text-white">
                  {staffing.label}
                </strong>
              </span>

              {override && (
                <button
                  id="btn-restore-inline"
                  type="button"
                  onClick={onRestoreDay}
                  title={`Przywróć z grafiku (${originalShift.raw})`}
                  className="inline-flex shrink-0 items-center gap-1 whitespace-nowrap rounded-md bg-amber-500/14 px-2 py-0.5 text-[length:var(--text-xs)] font-semibold text-amber-700 transition-colors duration-150 hover:bg-amber-500/24 dark:bg-amber-400/18 dark:text-amber-300 dark:hover:bg-amber-400/28"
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
              className="inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-lg border border-sky-500/35 bg-sky-500/12 px-3 py-1 text-[length:var(--text-sm)] font-semibold text-sky-700 transition-colors duration-150 hover:bg-sky-500/20 dark:border-cyan-400/35 dark:bg-cyan-400/15 dark:text-cyan-300 dark:hover:bg-cyan-400/25"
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
                  className="inline-flex shrink-0 items-center gap-1 whitespace-nowrap rounded-md bg-amber-500/14 px-2 py-0.5 text-[length:var(--text-xs)] font-semibold text-amber-700 transition-colors duration-150 hover:bg-amber-500/24 dark:bg-amber-400/18 dark:text-amber-300 dark:hover:bg-amber-400/28"
                >
                  <RotateCcw className="h-[clamp(10px,1.5vmin,12px)] w-[clamp(10px,1.5vmin,12px)]" />
                  Przywróć z grafiku
                </button>
              )}
              <span
                id="today-staffing-label"
                title={staffingTooltip}
                className="whitespace-nowrap text-[length:var(--text-xs)] tabular-nums tracking-normal text-slate-600 dark:text-slate-300"
              >
                Stan.:{" "}
                <strong className="font-semibold text-slate-900 dark:text-white">
                  {staffing.label}
                </strong>
              </span>
            </div>
          </div>
        )}
      </div>
    </section>
  );
}
