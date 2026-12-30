import { Pencil, StickyNote } from "lucide-react";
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
import type { DayEditTab } from "./DayEditModal";

interface UpcomingStripProps {
  monthNumber: number;
  days: DayEntry[];
  currentIndex: number;
  selectedTrainer: string;
  overrides: OverridesMap;
  notes: NotesMap;
  onSelectDayIndex: (index: number) => void;
  onOpenDayEdit: (dateKey: string, initialTab?: DayEditTab) => void;
}

export function UpcomingStrip({
  monthNumber,
  days,
  currentIndex,
  selectedTrainer,
  overrides,
  notes,
  onSelectDayIndex,
  onOpenDayEdit,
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
            <div
              key={entry.date}
              role="button"
              tabIndex={0}
              data-upcoming-date={entry.date}
              data-has-note={dayNote ? "true" : undefined}
              onClick={() => onSelectDayIndex(idx)}
              onKeyDown={(e) => {
                if (e.key === "Enter" || e.key === " ") {
                  e.preventDefault();
                  onSelectDayIndex(idx);
                }
              }}
              title={tooltipLines.join(" | ")}
              style={{
                padding: "var(--pad-tile-y) var(--pad-tile-x)",
              }}
              className={`upcoming-tile glass-card group relative flex min-h-[clamp(36px,5.8vh,54px)] min-w-0 cursor-pointer flex-col justify-between gap-1 overflow-hidden rounded-xl text-left transition-all duration-150 hover:border-sky-500/45 hover:bg-white/95 hover:shadow-[0_4px_16px_-4px_rgba(14,165,233,0.22)] dark:hover:border-cyan-400/45 dark:hover:bg-white/[0.09] dark:hover:shadow-[0_4px_16px_-4px_rgba(34,211,238,0.22)] ${
                dayNote
                  ? "border-violet-600/35 dark:border-violet-400/35"
                  : override
                  ? "ring-1 ring-amber-500/45 dark:ring-amber-400/40"
                  : ""
              }`}
            >
              {/* Subtelny fioletowy pasek na górze kafelka, gdy dzień ma notatkę */}
              {dayNote && (
                <span
                  aria-hidden="true"
                  className="pointer-events-none absolute inset-x-0 top-0 h-[2px] bg-gradient-to-r from-violet-600/80 via-violet-400 to-violet-600/80 dark:from-violet-400/75 dark:via-violet-300 dark:to-violet-400/75"
                />
              )}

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
                    <button
                      type="button"
                      data-upcoming-note-badge={entry.date}
                      onClick={(e) => {
                        e.stopPropagation();
                        onOpenDayEdit(entry.date, "note");
                      }}
                      title={`Notatka: ${dayNote.text} (kliknij, aby edytować)`}
                      aria-label={`Edytuj notatkę dla ${entry.day} ${shortMonth}`}
                      className="inline-flex h-[20px] min-w-[20px] shrink-0 items-center justify-center rounded-full border border-violet-600/30 bg-violet-500/[0.14] px-1 text-violet-700 transition-colors duration-150 hover:bg-violet-500/25 dark:border-violet-400/35 dark:bg-violet-500/[0.18] dark:text-violet-300 dark:hover:bg-violet-500/30"
                    >
                      <StickyNote className="h-3 w-3 shrink-0" />
                    </button>
                  )}
                  {override && (
                    <span className="h-1.5 w-1.5 shrink-0 rounded-full bg-amber-500 dark:bg-amber-400" />
                  )}
                  <span
                    className={`h-2 w-2 shrink-0 rounded-full ${style.dot}`}
                  />
                  <button
                    type="button"
                    data-edit-upcoming-day={entry.date}
                    onClick={(e) => {
                      e.stopPropagation();
                      onOpenDayEdit(entry.date, "note");
                    }}
                    title={`Edytuj ${entry.day} ${shortMonth} (Notatka, Godziny, Zamiana)`}
                    aria-label={`Edytuj ${entry.day} ${shortMonth}`}
                    className="flex h-[22px] w-[22px] shrink-0 items-center justify-center rounded-full p-1 text-slate-600 opacity-65 transition-all duration-150 hover:bg-sky-500/20 hover:text-sky-700 hover:opacity-100 group-hover:opacity-100 dark:text-slate-300 dark:hover:bg-cyan-400/25 dark:hover:text-cyan-200"
                  >
                    <Pencil className="h-3.5 w-3.5" />
                  </button>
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
            </div>
          );
        })}
      </div>
    </section>
  );
}
