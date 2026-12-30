import { CalendarCheck2, RotateCcw, TrendingUp } from "lucide-react";
import type { ScheduleMeta } from "../types/schedule";
import {
  formatHours,
  getShortMonthName,
  roundHalfHour,
  type NextSaturdayInfo,
} from "../utils/schedule";

interface FooterStatsProps {
  meta: ScheduleMeta;
  isCustomData: boolean;
  workedHours: number;
  baseHours: number;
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
  baseHours,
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
  const roundedDelta = roundHalfHour(monthDeltaHours);
  const overtimeText =
    roundedDelta > 0
      ? `+${formatHours(roundedDelta)} h`
      : roundedDelta < 0
      ? `${formatHours(roundedDelta)} h`
      : "0 h";

  const overtimeColorClass =
    roundedDelta > 0
      ? "text-emerald-600 dark:text-emerald-400"
      : roundedDelta < 0
      ? "text-rose-600 dark:text-rose-400"
      : "text-slate-600 dark:text-slate-300";

  const overtimeBorderClass =
    roundedDelta > 0
      ? "border-emerald-500/25 bg-emerald-500/[0.06] dark:border-emerald-400/25 dark:bg-emerald-400/[0.07]"
      : roundedDelta < 0
      ? "border-rose-500/25 bg-rose-500/[0.06] dark:border-rose-400/25 dark:bg-rose-400/[0.07]"
      : "border-slate-900/[0.07] bg-slate-900/[0.025] dark:border-white/[0.07] dark:bg-white/[0.03]";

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
    <section
      aria-label="Podsumowanie miesiąca"
      style={{ padding: "var(--pad-card)" }}
      className="glass-card shrink-0 min-w-0 rounded-xl"
    >
      {/* Nagłówek + postęp do wybranego dnia */}
      <div className="flex items-center justify-between gap-2 text-[length:var(--text-xs)]">
        <div className="flex min-w-0 items-center gap-1.5 font-semibold uppercase tracking-wider text-slate-600 dark:text-slate-300">
          <TrendingUp className="h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-sky-500 dark:text-sky-400" />
          <span className="truncate whitespace-nowrap">
            Podsumowanie • {meta.month}
          </span>
        </div>
        <div className="flex shrink-0 items-center gap-1.5 whitespace-nowrap tabular-nums">
          <span className="text-[length:var(--text-2xs)] text-slate-500 dark:text-slate-400">
            do dziś:{" "}
            <strong className="font-semibold text-slate-800 dark:text-slate-100">
              {formatHours(workedHours)} h
            </strong>
          </span>
          <span className="rounded-md bg-sky-500/15 px-1.5 py-0.2 text-[length:var(--text-2xs)] font-semibold text-sky-700 dark:bg-sky-400/15 dark:text-sky-300">
            {pct}%
          </span>
        </div>
      </div>

      {/* 3 kafelki: Z grafiku | Łącznie | Nadgodziny */}
      <div className="mt-[var(--gap-sm)] grid grid-cols-3 gap-[var(--gap-sm)]">
        {/* Kafelek 1: Z grafiku */}
        <div
          id="tile-base-hours"
          style={{ padding: "var(--pad-tile-y) var(--pad-tile-x)" }}
          className="flex min-w-0 flex-col justify-between rounded-lg border border-slate-900/[0.07] bg-slate-900/[0.025] dark:border-white/[0.07] dark:bg-white/[0.03]"
        >
          <span className="truncate whitespace-nowrap text-[length:var(--text-2xs)] font-medium text-slate-500 dark:text-slate-400">
            Z grafiku
          </span>
          <span className="mt-0.5 truncate whitespace-nowrap text-[length:var(--text-lg)] font-bold leading-tight tabular-nums text-slate-800 dark:text-slate-100">
            {formatHours(baseHours)} h
          </span>
          <span className="compact-hide-sub mt-0.5 truncate whitespace-nowrap text-[length:var(--text-2xs)] text-slate-400 dark:text-slate-500">
            Nominalnie
          </span>
        </div>

        {/* Kafelek 2: Łącznie (wyróżniony) */}
        <div
          id="tile-total-hours"
          style={{ padding: "var(--pad-tile-y) var(--pad-tile-x)" }}
          className="flex min-w-0 flex-col justify-between rounded-lg border border-sky-500/25 bg-sky-500/[0.08] dark:border-sky-400/25 dark:bg-sky-400/[0.09]"
        >
          <span className="truncate whitespace-nowrap text-[length:var(--text-2xs)] font-semibold text-sky-700 dark:text-sky-300">
            Łącznie
          </span>
          <span className="mt-0.5 truncate whitespace-nowrap text-[length:var(--text-kpi)] font-extrabold leading-tight tracking-tight tabular-nums text-slate-950 dark:text-white">
            {formatHours(totalHours)} h
          </span>
          <span className="compact-hide-sub mt-0.5 truncate whitespace-nowrap text-[length:var(--text-2xs)] text-sky-700/75 dark:text-sky-300/75">
            Aktualny czas
          </span>
        </div>

        {/* Kafelek 3: Nadgodziny */}
        <div
          id="tile-overtime-hours"
          style={{ padding: "var(--pad-tile-y) var(--pad-tile-x)" }}
          className={`flex min-w-0 flex-col justify-between rounded-lg border transition-colors ${overtimeBorderClass}`}
        >
          <span className="truncate whitespace-nowrap text-[length:var(--text-2xs)] font-medium text-slate-500 dark:text-slate-400">
            Nadgodziny
          </span>
          <span
            className={`mt-0.5 truncate whitespace-nowrap text-[length:var(--text-lg)] font-bold leading-tight tabular-nums ${overtimeColorClass}`}
          >
            {overtimeText}
          </span>
          <span className="compact-hide-sub mt-0.5 truncate whitespace-nowrap text-[length:var(--text-2xs)] text-slate-400 dark:text-slate-500">
            Różnica
          </span>
        </div>
      </div>

      {/* Pasek postępu */}
      <div className="mt-[var(--gap-sm)] h-1 w-full overflow-hidden rounded-full bg-slate-900/[0.08] dark:bg-white/[0.08]">
        <div
          style={{ width: `${pct}%` }}
          className="h-full rounded-full bg-gradient-to-r from-sky-500 to-cyan-400 transition-all duration-300"
        />
      </div>

      {/* Najbliższa pracująca sobota (8-20) + dni wolne / reset */}
      <div className="mt-[var(--gap-sm)] flex items-center justify-between gap-2 border-t border-slate-900/[0.06] pt-[var(--gap-sm)] text-[length:var(--text-2xs)] dark:border-white/[0.07]">
        <button
          type="button"
          disabled={!jumpTargetDay || !onJumpToDay}
          onClick={() => jumpTargetDay && onJumpToDay?.(jumpTargetDay)}
          title={
            jumpTargetDay
              ? `Przejdź do soboty ${jumpTargetDay} ${shortMonth}`
              : undefined
          }
          className="flex min-w-0 items-center gap-1 text-left transition-colors hover:text-emerald-600 disabled:cursor-default dark:hover:text-emerald-300"
        >
          <CalendarCheck2 className="h-[clamp(10px,1.6vmin,13px)] w-[clamp(10px,1.6vmin,13px)] shrink-0 text-emerald-600 dark:text-emerald-400" />
          <span className="shrink-0 whitespace-nowrap text-slate-500 dark:text-slate-400">
            Sobota 8-20:
          </span>
          <span
            className={`truncate whitespace-nowrap font-semibold tabular-nums ${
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
              className="inline-flex items-center gap-1 whitespace-nowrap rounded bg-amber-500/12 px-1.5 py-0.5 text-[length:var(--text-2xs)] font-semibold text-amber-700 transition-colors hover:bg-amber-500/20 dark:bg-amber-400/15 dark:text-amber-300 dark:hover:bg-amber-400/25"
            >
              <RotateCcw className="h-2.5 w-2.5" />
              Reset
            </button>
          )}
          <span className="whitespace-nowrap text-[length:var(--text-2xs)] font-medium tabular-nums text-slate-400 dark:text-slate-500">
            {daysOff} wolnych
          </span>
        </div>
      </div>
    </section>
  );
}
