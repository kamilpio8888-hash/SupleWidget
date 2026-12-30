import type { DayEntry } from "../types/schedule";
import {
  WEEKDAY_SHORT,
  getShiftStyle,
  getShortMonthName,
} from "../utils/schedule";

interface UpcomingStripProps {
  monthNumber: number;
  days: DayEntry[];
  currentIndex: number;
  selectedTrainer: string;
  onSelectDayIndex: (index: number) => void;
}

export function UpcomingStrip({
  monthNumber,
  days,
  currentIndex,
  selectedTrainer,
  onSelectDayIndex,
}: UpcomingStripProps) {
  const shortMonth = getShortMonthName(monthNumber);
  const upcoming = [1, 2, 3].map((offset) => {
    const idx = currentIndex + offset;
    return idx < days.length ? { idx, entry: days[idx] } : null;
  });

  return (
    <section aria-label="Najbliższe 3 dni">
      <div className="mb-1 flex items-center justify-between px-0.5">
        <h2 className="text-[10.5px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
          Najbliższe 3 dni
        </h2>
        <span className="text-[9.5px] text-slate-400 dark:text-slate-500">
          Kliknij, aby przejść
        </span>
      </div>

      <div className="grid grid-cols-3 gap-1.5">
        {upcoming.map((item, slotIdx) => {
          if (!item) {
            return (
              <div
                key={`empty-${slotIdx}`}
                className="glass-card flex h-[48px] flex-col items-center justify-center rounded-xl px-2 py-1 text-center opacity-45"
              >
                <span className="text-[10px] font-medium text-slate-400 dark:text-slate-500">
                  Koniec mies.
                </span>
              </div>
            );
          }

          const { idx, entry } = item;
          const shift = entry.shifts[selectedTrainer];
          const style = getShiftStyle(shift.type);
          const shortDay = WEEKDAY_SHORT[entry.weekday] ?? entry.weekday.slice(0, 3);

          return (
            <button
              key={entry.date}
              type="button"
              onClick={() => onSelectDayIndex(idx)}
              className="glass-card group flex h-[48px] flex-col justify-between rounded-xl px-2.5 py-1.5 text-left transition-all hover:-translate-y-0.5 hover:border-sky-500/35 hover:bg-white/90 dark:hover:border-sky-400/35 dark:hover:bg-white/[0.08]"
            >
              <div className="flex items-center justify-between gap-1">
                <span className="text-[10px] font-semibold text-slate-600 dark:text-slate-300">
                  {shortDay}{" "}
                  <span className="tabular-nums text-slate-400 dark:text-slate-500">
                    {entry.day} {shortMonth}
                  </span>
                </span>
                <span className={`h-1.5 w-1.5 shrink-0 rounded-full ${style.dot}`} />
              </div>

              <div className="flex items-baseline justify-between gap-1">
                <span
                  className={`truncate text-[12px] font-bold tabular-nums ${
                    shift.type === "off"
                      ? "text-slate-400 dark:text-slate-500"
                      : "text-slate-900 dark:text-white"
                  }`}
                >
                  {shift.raw}
                </span>
                {shift.hours > 0 && (
                  <span className="text-[10px] font-medium tabular-nums text-slate-500 dark:text-slate-400">
                    {shift.hours}h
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
