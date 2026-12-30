import type { DayEntry, OverridesMap } from "../types/schedule";
import { getNoteForDay, type NotesMap } from "../utils/notes";
import { getEffectiveShift, getOverrideForDay } from "../utils/overrides";
import {
  WEEKDAY_SHORT,
  formatHours,
  formatShortPaddedShift,
  formatUniformShiftRange,
  getShiftStyle,
  getShortMonthName,
} from "../utils/schedule";

interface UpcomingStripProps {
  monthNumber: number;
  days: DayEntry[];
  currentIndex: number;
  selectedTrainer: string;
  overrides: OverridesMap;
  notes: NotesMap;
  onSelectDayIndex: (index: number) => void;
}

export function UpcomingStrip({
  monthNumber,
  days,
  currentIndex,
  selectedTrainer,
  overrides,
  notes,
  onSelectDayIndex,
}: UpcomingStripProps) {
  const shortMonth = getShortMonthName(monthNumber);
  const upcoming = [1, 2, 3].map((offset) => {
    const idx = currentIndex + offset;
    return idx < days.length ? { idx, entry: days[idx] } : null;
  });

  return (
    <section aria-label="Najbliższe 3 dni" className="shrink-0 min-w-0">
      <div className="mb-1 flex items-center justify-between gap-2 px-0.5">
        <h2 className="truncate whitespace-nowrap text-[length:var(--text-xs)] font-semibold uppercase tracking-wider text-slate-700 dark:text-slate-200">
          Najbliższe 3 dni
        </h2>
        <span className="compact-hide-sub shrink-0 whitespace-nowrap text-[length:var(--text-xs)] text-slate-600 dark:text-slate-300">
          Kliknij, aby przejść
        </span>
      </div>

      <div className="grid grid-cols-3 gap-[var(--gap-sm)]">
        {upcoming.map((item, slotIdx) => {
          if (!item) {
            return (
              <div
                key={`empty-${slotIdx}`}
                style={{
                  padding: "var(--pad-tile-y) var(--pad-tile-x)",
                }}
                className="glass-card flex min-h-[clamp(36px,5.8vh,54px)] min-w-0 flex-col items-center justify-center rounded-xl text-center opacity-50"
              >
                <span className="truncate whitespace-nowrap text-[length:var(--text-xs)] font-medium text-slate-500 dark:text-slate-300">
                  Koniec mies.
                </span>
              </div>
            );
          }

          const { idx, entry } = item;
          const shift = getEffectiveShift(entry, selectedTrainer, overrides);
          const style = getShiftStyle(shift.type);
          const shortDay =
            WEEKDAY_SHORT[entry.weekday] ?? entry.weekday.slice(0, 3);
          const override = getOverrideForDay(
            overrides,
            selectedTrainer,
            entry.date
          );
          const dayNote = getNoteForDay(notes, selectedTrainer, entry.date);

          const fullShiftText = formatUniformShiftRange(
            shift.startHour,
            shift.endHour,
            "WOLNE"
          );
          const shortShiftText = formatShortPaddedShift(shift);

          const tooltipLines = [
            override
              ? `Zmodyfikowano ręcznie (${fullShiftText}, baza: ${override.originalShift})${override.note ? ` • ${override.note}` : ""}`
              : `${entry.weekday}, ${entry.day} ${shortMonth}: ${fullShiftText}`,
          ];
          if (dayNote) {
            tooltipLines.push(`Notatka: ${dayNote.text}`);
          }

          return (
            <button
              key={entry.date}
              type="button"
              data-has-note={dayNote ? "true" : undefined}
              onClick={() => onSelectDayIndex(idx)}
              title={tooltipLines.join(" | ")}
              style={{
                padding: "var(--pad-tile-y) var(--pad-tile-x)",
              }}
              className={`upcoming-tile glass-card group flex min-h-[clamp(36px,5.8vh,54px)] min-w-0 flex-col justify-between gap-1 rounded-xl text-left transition-all duration-150 hover:border-sky-500/45 hover:bg-white/95 hover:shadow-[0_4px_16px_-4px_rgba(14,165,233,0.22)] dark:hover:border-cyan-400/45 dark:hover:bg-white/[0.09] dark:hover:shadow-[0_4px_16px_-4px_rgba(34,211,238,0.22)] ${
                override ? "ring-1 ring-amber-500/45 dark:ring-amber-400/40" : ""
              }`}
            >
              <div className="flex w-full min-w-0 items-center justify-between gap-1">
                <span className="truncate whitespace-nowrap text-[length:clamp(11.5px,1.8vmin,13.5px)] leading-tight">
                  <strong className="font-bold text-slate-900 dark:text-white">
                    {shortDay}
                  </strong>{" "}
                  <span className="font-medium tabular-nums tracking-normal text-slate-600 dark:text-slate-300">
                    {entry.day} {shortMonth}
                  </span>
                </span>
                <span className="flex shrink-0 items-center gap-0.5">
                  {dayNote && (
                    <span
                      data-upcoming-note-dot="true"
                      title={`Notatka: ${dayNote.text}`}
                      className="h-1.5 w-1.5 shrink-0 rounded-full bg-violet-500 ring-1 ring-violet-300/60 dark:bg-violet-400"
                    />
                  )}
                  {override && (
                    <span className="h-1.5 w-1.5 shrink-0 rounded-full bg-amber-500 dark:bg-amber-400" />
                  )}
                  <span
                    className={`h-2 w-2 shrink-0 rounded-full ${style.dot}`}
                  />
                </span>
              </div>

              <div className="flex w-full min-w-0 items-baseline justify-between gap-2">
                <span
                  className={`truncate whitespace-nowrap text-[length:clamp(13px,2.1vmin,15px)] font-bold leading-tight tabular-nums tracking-normal ${
                    shift.type === "off"
                      ? "text-slate-500 dark:text-slate-400"
                      : "text-slate-950 dark:text-white"
                  }`}
                >
                  <span className="upcoming-shift-full">{fullShiftText}</span>
                  <span className="upcoming-shift-short">{shortShiftText}</span>
                </span>
                {shift.hours > 0 && (
                  <span className="shrink-0 whitespace-nowrap text-[length:clamp(11.5px,1.75vmin,12.5px)] font-semibold leading-tight tabular-nums tracking-normal text-slate-600 dark:text-slate-300">
                    {formatHours(shift.hours)}h
                  </span>
                )}
              </div>
            </button>
          );
        })}
      </div>
    </section>
  );
}
