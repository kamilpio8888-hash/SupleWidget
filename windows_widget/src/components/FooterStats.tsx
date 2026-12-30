import { CalendarCheck2, RotateCcw, TrendingUp } from "lucide-react";
import type { ScheduleMeta } from "../types/schedule";
import {
  formatHours,
  formatHoursDelta,
  getShortMonthName,
  type NextSaturdayInfo,
} from "../utils/schedule";

interface FooterStatsProps {
  meta: ScheduleMeta;
  isCustomData: boolean;
  workedHours: number;
  totalHours: number;
  monthDeltaHours: number;
  daysOff: number;
  nextSaturday: NextSaturdayInfo;
  onJumpToDay?: (dayNumber: number) => void;
  onResetSchedule?: () => void;
}

export function FooterStats({
  meta,
  isCustomData,
  workedHours,
  totalHours,
  monthDeltaHours,
  daysOff,
  nextSaturday,
  onJumpToDay,
  onResetSchedule,
}: FooterStatsProps) {
  const pct =
    totalHours > 0
      ? Math.min(100, Math.round((workedHours / totalHours) * 100))
      : 0;
  const shortMonth = getShortMonthName(meta.monthNumber);
  const deltaLabel = formatHoursDelta(monthDeltaHours);

  const saturdayLabel = (() => {
    if (nextSaturday.isToday && nextSaturday.day) {
      return `Dziś (${nextSaturday.day.day} ${shortMonth})`;
    }
    if (nextSaturday.day && nextSaturday.daysUntil !== null) {
      const unit = nextSaturday.daysUntil === 1 ? "dzień" : "dni";
      return `${nextSaturday.day.day} ${shortMonth} (za ${nextSaturday.daysUntil} ${unit})`;
    }
    if (nextSaturday.wasEarlier && nextSaturday.earlierDay) {
      return `Zrealizowana (${nextSaturday.earlierDay.day} ${shortMonth})`;
    }
    return "Brak w miesiącu";
  })();

  const jumpTargetDay =
    nextSaturday.day?.day ?? nextSaturday.earlierDay?.day ?? null;

  return (
    <footer
      aria-label="Podsumowanie miesiąca"
      className="glass-card mt-auto rounded-xl px-3 py-2"
    >
      {/* Postęp godzin */}
      <div className="flex items-center justify-between gap-2 text-[11px]">
        <div className="flex items-center gap-1.5 font-medium text-slate-600 dark:text-slate-300">
          <TrendingUp className="h-3.5 w-3.5 text-sky-500 dark:text-sky-400" />
          <span>Postęp • {meta.month}</span>
        </div>
        <div className="flex items-center gap-1 tabular-nums">
          <span className="font-bold text-slate-900 dark:text-white">
            {formatHours(workedHours)}h
          </span>
          <span className="text-slate-400 dark:text-slate-500">
            / {formatHours(totalHours)}h
          </span>
          {deltaLabel && (
            <span
              id="footer-month-delta"
              title="Suma ręcznych korekt w tym miesiącu"
              className={`rounded px-1 py-0.2 text-[9.5px] font-semibold ${
                monthDeltaHours > 0
                  ? "bg-amber-500/15 text-amber-700 dark:bg-amber-400/18 dark:text-amber-300"
                  : "bg-rose-500/15 text-rose-700 dark:bg-rose-400/18 dark:text-rose-300"
              }`}
            >
              ({deltaLabel})
            </span>
          )}
          <span className="rounded-md bg-sky-500/15 px-1.5 py-0.2 text-[10px] font-semibold text-sky-700 dark:bg-sky-400/15 dark:text-sky-300">
            {pct}%
          </span>
        </div>
      </div>

      {/* Pasek postępu */}
      <div className="mt-1.5 h-1.5 w-full overflow-hidden rounded-full bg-slate-900/[0.08] dark:bg-white/[0.08]">
        <div
          style={{ width: `${pct}%` }}
          className="h-full rounded-full bg-gradient-to-r from-sky-500 to-cyan-400 transition-all duration-300"
        />
      </div>

      {/* Najbliższa pracująca sobota (8-20) + dni wolne / reset */}
      <div className="mt-1.5 flex items-center justify-between gap-2 border-t border-slate-900/[0.06] pt-1.5 text-[10.5px] dark:border-white/[0.07]">
        <button
          type="button"
          disabled={!jumpTargetDay || !onJumpToDay}
          onClick={() => jumpTargetDay && onJumpToDay?.(jumpTargetDay)}
          title={
            jumpTargetDay
              ? `Przejdź do soboty ${jumpTargetDay} ${shortMonth}`
              : undefined
          }
          className="flex items-center gap-1.5 truncate text-left transition-colors hover:text-emerald-600 disabled:cursor-default dark:hover:text-emerald-300"
        >
          <CalendarCheck2 className="h-3.5 w-3.5 shrink-0 text-emerald-600 dark:text-emerald-400" />
          <span className="text-slate-500 dark:text-slate-400">Sobota 8-20:</span>
          <span
            className={`truncate font-semibold tabular-nums ${
              nextSaturday.isToday
                ? "text-emerald-600 dark:text-emerald-300"
                : "text-slate-800 dark:text-slate-100"
            }`}
          >
            {saturdayLabel}
          </span>
        </button>

        <div className="flex shrink-0 items-center gap-1.5">
          {isCustomData && onResetSchedule && (
            <button
              type="button"
              onClick={onResetSchedule}
              title="Przywróć domyślny grafik wbudowany w plik"
              className="inline-flex items-center gap-1 rounded bg-amber-500/12 px-1.5 py-0.5 text-[9.5px] font-semibold text-amber-700 transition-colors hover:bg-amber-500/20 dark:bg-amber-400/15 dark:text-amber-300 dark:hover:bg-amber-400/25"
            >
              <RotateCcw className="h-2.5 w-2.5" />
              Reset
            </button>
          )}
          <span className="text-[10px] font-medium tabular-nums text-slate-400 dark:text-slate-500">
            {daysOff} wolnych
          </span>
        </div>
      </div>
    </footer>
  );
}
