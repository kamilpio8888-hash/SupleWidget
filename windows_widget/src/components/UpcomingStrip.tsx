import type { DayEntry, OverridesMap } from "../types/schedule";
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
  onSelectDayIndex: (index: number) => void;
}

export function UpcomingStrip({
  monthNumber,
  days,
  currentIndex,
  selectedTrainer,
  overrides,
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
        <h2 className="truncate whitespace-nowrap text-[length:var(--text-xs)] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
          Najbliższe 3 dni
        </h2>
        <span className="compact-hide-sub shrink-0 whitespace-nowrap text-[length:var(--text-2xs)] text-slate-400 dark:text-slate-500">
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
                className="glass-card flex min-h-[clamp(30px,5.4vh,46px)] min-w-0 flex-col items-center justify-center rounded-xl text-center opacity-45"
              >
                <span className="truncate whitespace-nowrap text-[length:var(--text-2xs)] font-medium text-slate-400 dark:text-slate-500">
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

          const fullShiftText = formatUniformShiftRange(
            shift.startHour,
            shift.endHour,
            "WOLNE"
          );
          const shortShiftText = formatShortPaddedShift(shift);

          return (
            <button
              key={entry.date}
              type="button"
              onClick={() => onSelectDayIndex(idx)}
              title={
                override
                  ? `Zmodyfikowano ręcznie (${fullShiftText}, baza: ${override.originalShift})${override.note ? ` • ${override.note}` : ""}`
                  : `${entry.weekday}, ${entry.day} ${shortMonth}: ${fullShiftText}`
              }
              style={{
                padding: "var(--pad-tile-y) var(--pad-tile-x)",
              }}
              className={`upcoming-tile glass-card group flex min-h-[clamp(30px,5.4vh,46px)] min-w-0 flex-col justify-between rounded-xl text-left transition-colors hover:border-sky-500/35 hover:bg-white/90 dark:hover:border-sky-400/35 dark:hover:bg-white/[0.08] ${
                override ? "ring-1 ring-amber-500/40 dark:ring-amber-400/35" : ""
              }`}
            >
              <div className="flex w-full min-w-0 items-center justify-between gap-1">
                <span className="truncate whitespace-nowrap text-[length:var(--text-2xs)] font-semibold leading-tight text-slate-600 dark:text-slate-300">
                  {shortDay}{" "}
                  <span className="tabular-nums text-slate-400 dark:text-slate-500">
                    {entry.day} {shortMonth}
                  </span>
                </span>
                <span className="flex shrink-0 items-center gap-0.5">
                  {override && (
                    <span className="h-1.5 w-1.5 shrink-0 rounded-full bg-amber-500 dark:bg-amber-400" />
                  )}
                  <span
                    className={`h-1.5 w-1.5 shrink-0 rounded-full ${style.dot}`}
                  />
                </span>
              </div>

              <div className="mt-0.5 flex w-full min-w-0 items-baseline justify-between gap-1">
                <span
                  className={`truncate whitespace-nowrap text-[length:clamp(8.5px,1.45vmin,10.5px)] font-bold leading-tight tabular-nums ${
                    shift.type === "off"
                      ? "text-slate-400 dark:text-slate-500"
                      : "text-slate-900 dark:text-white"
                  }`}
                >
                  <span className="upcoming-shift-full">{fullShiftText}</span>
                  <span className="upcoming-shift-short">{shortShiftText}</span>
                </span>
                {shift.hours > 0 && (
                  <span className="shrink-0 whitespace-nowrap text-[length:var(--text-2xs)] font-medium leading-tight tabular-nums text-slate-500 dark:text-slate-400">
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
