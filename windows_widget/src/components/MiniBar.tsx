import {
  ChevronLeft,
  ChevronRight,
  Maximize2,
  Pencil,
  StickyNote,
  Users,
} from "lucide-react";
import type { DayEntry, ScheduleMeta, ShiftEntry } from "../types/schedule";
import type { DayNoteEntry } from "../utils/notes";
import {
  WEEKDAY_SHORT,
  formatHours,
  formatUniformShiftRange,
  getLiveShiftStatus,
  getShiftStyle,
  getShortMonthName,
  isSameLocalDate,
} from "../utils/schedule";
import type { DayStaffingInfo } from "../utils/staffing";
import type { DayEditTab } from "./DayEditModal";

interface MiniBarProps {
  meta: ScheduleMeta;
  dayEntry: DayEntry;
  shift: ShiftEntry;
  staffing: DayStaffingInfo;
  dayNote: DayNoteEntry | null;
  now: Date;
  canPrev: boolean;
  canNext: boolean;
  onPrevDay: () => void;
  onNextDay: () => void;
  onJumpToday: () => void;
  onOpenDayEdit: (dateKey: string, initialTab?: DayEditTab) => void;
  onExitMiniMode: () => void;
}

export function MiniBar({
  meta,
  dayEntry,
  shift,
  staffing,
  dayNote,
  now,
  canPrev,
  canNext,
  onPrevDay,
  onNextDay,
  onJumpToday,
  onOpenDayEdit,
  onExitMiniMode,
}: MiniBarProps) {
  const style = getShiftStyle(shift.type);
  const shortDay =
    WEEKDAY_SHORT[dayEntry.weekday] ?? dayEntry.weekday.slice(0, 3);
  const shortMonth = getShortMonthName(meta.monthNumber);
  const isToday = isSameLocalDate(dayEntry.date, now);
  const liveStatus = getLiveShiftStatus(dayEntry.date, shift, now);
  const shiftRange = formatUniformShiftRange(
    shift.startHour,
    shift.endHour,
    "WOLNE"
  );

  const compactLiveLabel = liveStatus
    ? liveStatus.label.replace("do końca ", "")
    : null;

  return (
    <div
      id="mini-mode-bar"
      style={{ padding: "var(--pad-shell)" }}
      className="flex w-full shrink-0 items-start"
    >
      <div className="glass-card flex min-h-[56px] max-h-[72px] w-full min-w-0 items-center justify-between gap-1.5 rounded-xl px-2 py-1.5">
        {/* Lewa strona: nawigacja dni + data + przycisk Dziś */}
        <div className="flex shrink-0 items-center gap-1">
          <button
            id="mini-btn-prev"
            type="button"
            onClick={onPrevDay}
            disabled={!canPrev}
            title="Poprzedni dzień"
            className="flex h-6 w-6 shrink-0 items-center justify-center rounded-md border border-slate-900/10 bg-white/75 text-slate-700 transition-colors hover:border-sky-500/35 hover:bg-white disabled:cursor-not-allowed disabled:opacity-35 dark:border-white/10 dark:bg-white/[0.06] dark:text-slate-200 dark:hover:border-cyan-400/35 dark:hover:bg-white/[0.12]"
          >
            <ChevronLeft className="h-3.5 w-3.5" />
          </button>

          <span className="shrink-0 whitespace-nowrap text-[12px] font-bold tabular-nums text-slate-900 dark:text-white">
            {shortDay} {dayEntry.day} {shortMonth}
          </span>

          <button
            id="mini-btn-next"
            type="button"
            onClick={onNextDay}
            disabled={!canNext}
            title="Następny dzień"
            className="flex h-6 w-6 shrink-0 items-center justify-center rounded-md border border-slate-900/10 bg-white/75 text-slate-700 transition-colors hover:border-sky-500/35 hover:bg-white disabled:cursor-not-allowed disabled:opacity-35 dark:border-white/10 dark:bg-white/[0.06] dark:text-slate-200 dark:hover:border-cyan-400/35 dark:hover:bg-white/[0.12]"
          >
            <ChevronRight className="h-3.5 w-3.5" />
          </button>

          {!isToday && (
            <button
              id="mini-btn-today"
              type="button"
              onClick={onJumpToday}
              title="Przejdź do dzisiejszej daty"
              className="ml-0.5 shrink-0 whitespace-nowrap rounded-full border border-sky-500/35 bg-sky-500/12 px-1.5 py-0.5 text-[11px] font-semibold text-sky-700 transition-colors hover:bg-sky-500/22 dark:border-cyan-400/35 dark:bg-cyan-400/15 dark:text-cyan-300 dark:hover:bg-cyan-400/25"
            >
              Dziś
            </button>
          )}
        </div>

        {/* Środek: kropka + godziny zmiany + status na żywo */}
        <div className="flex min-w-0 items-center gap-1.5 overflow-hidden">
          <div className="flex shrink-0 items-center gap-1">
            <span className={`h-2 w-2 shrink-0 rounded-full ${style.dot}`} />
            <span className="whitespace-nowrap text-[12.5px] font-bold tabular-nums tracking-normal text-slate-950 dark:text-white">
              {shiftRange}
              {shift.hours > 0 ? ` • ${formatHours(shift.hours)}h` : ""}
            </span>
          </div>

          {liveStatus && compactLiveLabel && (
            <span
              id="mini-live-status"
              title={liveStatus.label}
              className={`hidden shrink-0 items-center gap-1 whitespace-nowrap rounded-full border px-1.5 py-0.5 text-[10.5px] font-semibold tabular-nums min-[485px]:inline-flex ${
                liveStatus.state === "active"
                  ? "border-emerald-500/35 bg-emerald-500/15 text-emerald-700 dark:border-emerald-400/35 dark:bg-emerald-400/15 dark:text-emerald-300"
                  : liveStatus.state === "upcoming"
                  ? "border-sky-500/30 bg-sky-500/12 text-sky-700 dark:border-cyan-400/30 dark:bg-cyan-400/12 dark:text-cyan-300"
                  : "border-slate-500/25 bg-slate-500/10 text-slate-600 dark:border-white/12 dark:bg-white/[0.06] dark:text-slate-300"
              }`}
            >
              {liveStatus.state === "active" && (
                <span className="h-1.5 w-1.5 animate-pulse rounded-full bg-emerald-500 dark:bg-emerald-400" />
              )}
              {liveStatus.state === "active" ? (
                <>
                  <span className="hidden min-[555px]:inline">Trwa • </span>
                  <span>{compactLiveLabel.replace(/^Trwa • /, "")}</span>
                </>
              ) : (
                compactLiveLabel
              )}
            </span>
          )}
        </div>

        {/* Prawa strona: obsada + kropka notatki + ołówek edycji + Rozwiń */}
        <div className="flex shrink-0 items-center gap-1">
          <span
            id="mini-staffing-badge"
            title={
              staffing.workingNames.length > 0
                ? `Obsada ${staffing.label}: ${staffing.workingNames.join(", ")}`
                : `Obsada ${staffing.label} (brak pracujących)`
            }
            className="inline-flex items-center gap-1 whitespace-nowrap rounded-md border border-slate-900/[0.08] bg-slate-900/[0.04] px-1.5 py-0.5 text-[11px] font-semibold tabular-nums text-slate-700 dark:border-white/[0.09] dark:bg-white/[0.05] dark:text-slate-200"
          >
            <Users className="h-3 w-3 shrink-0 text-slate-500 dark:text-slate-400" />
            {staffing.label}
          </span>

          {dayNote && (
            <button
              id="mini-note-badge"
              type="button"
              onClick={() => onOpenDayEdit(dayEntry.date, "note")}
              title={`Notatka: ${dayNote.text} (kliknij, aby edytować)`}
              aria-label={`Notatka: ${dayNote.text}`}
              className="flex h-6 w-6 shrink-0 items-center justify-center rounded-md border border-violet-600/30 bg-violet-500/[0.14] text-violet-700 transition-colors hover:bg-violet-500/25 dark:border-violet-400/35 dark:bg-violet-500/[0.18] dark:text-violet-300 dark:hover:bg-violet-500/30"
            >
              <StickyNote className="h-3.5 w-3.5" />
            </button>
          )}

          <button
            id="mini-btn-edit"
            type="button"
            onClick={() => onOpenDayEdit(dayEntry.date, "note")}
            title="Edytuj dzień (Notatka, Godziny, Zamiana)"
            aria-label="Edytuj dzień"
            className="flex h-6 w-6 shrink-0 items-center justify-center rounded-full border border-slate-900/10 bg-white/75 text-slate-600 transition-colors hover:border-sky-500/40 hover:bg-sky-500/15 hover:text-sky-700 dark:border-white/10 dark:bg-white/[0.06] dark:text-slate-300 dark:hover:border-cyan-400/40 dark:hover:bg-cyan-400/20 dark:hover:text-cyan-200"
          >
            <Pencil className="h-3.5 w-3.5" />
          </button>

          <button
            id="mini-btn-expand"
            type="button"
            onClick={onExitMiniMode}
            title="Rozwiń do pełnego widoku"
            aria-label="Rozwiń do pełnego widoku"
            className="inline-flex h-6 shrink-0 items-center gap-1 whitespace-nowrap rounded-md border border-sky-500/35 bg-sky-500/12 px-1.5 text-[11px] font-semibold text-sky-700 transition-colors hover:bg-sky-500/22 dark:border-cyan-400/35 dark:bg-cyan-400/15 dark:text-cyan-300 dark:hover:bg-cyan-400/25"
          >
            <Maximize2 className="h-3.5 w-3.5" />
            <span className="hidden min-[590px]:inline">Rozwiń</span>
          </button>
        </div>
      </div>
    </div>
  );
}
