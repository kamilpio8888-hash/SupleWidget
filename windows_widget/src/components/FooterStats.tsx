import { CalendarCheck2, RotateCcw, TrendingUp } from "lucide-react";
import type { ScheduleMeta } from "../types/schedule";
import {
  formatHours,
  formatUniformShiftRange,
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
      : "text-slate-700 dark:text-slate-200";

  const overtimeBorderClass =
    roundedDelta > 0
      ? "border-emerald-500/25 bg-emerald-500/[0.06] dark:border-emerald-400/25 dark:bg-emerald-400/[0.08]"
      : roundedDelta < 0
      ? "border-rose-500/25 bg-rose-500/[0.06] dark:border-rose-400/25 dark:bg-rose-400/[0.08]"
      : "border-slate-900/[0.08] bg-slate-900/[0.03] dark:border-white/[0.08] dark:bg-white/[0.035]";

  const saturdayRangeLabel = formatUniformShiftRange(8, 20);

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
      <div className="flex items-center justify-between gap-2 text-[length:clamp(11.5px,1.8vmin,13px)]">
        <div className="flex min-w-0 items-center gap-1.5 font-semibold uppercase tracking-wider text-slate-700 dark:text-slate-200">
          <TrendingUp className="h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-sky-500 dark:text-sky-400" />
          <span className="truncate whitespace-nowrap text-[length:var(--text-xs)]">
            Podsumowanie • {meta.month}
          </span>
        </div>
        <div className="flex shrink-0 items-center gap-1.5 whitespace-nowrap tabular-nums tracking-normal">
          <span className="text-[length:clamp(11.5px,1.8vmin,13px)] text-slate-600 dark:text-slate-300">
            do dziś:{" "}
            <strong className="font-semibold text-slate-900 dark:text-white">
              {formatHours(workedHours)} h
            </strong>
          </span>
          <span className="rounded-md bg-sky-500/15 px-1.5 py-0.5 text-[length:var(--text-xs)] font-semibold text-sky-700 dark:bg-sky-400/18 dark:text-sky-300">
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
          className="flex min-w-0 flex-col justify-between gap-0.5 rounded-lg border border-slate-900/[0.08] bg-slate-900/[0.03] dark:border-white/[0.08] dark:bg-white/[0.035]"
        >
          <span className="truncate whitespace-nowrap text-[length:clamp(11px,1.7vmin,12.5px)] font-semibold text-slate-600 dark:text-slate-300">
            Z grafiku
          </span>
          <span className="truncate whitespace-nowrap text-[length:var(--text-lg)] font-bold leading-tight tabular-nums tracking-normal text-slate-900 dark:text-white">
            {formatHours(baseHours)} h
          </span>
          <span className="compact-hide-sub truncate whitespace-nowrap text-[length:var(--text-2xs)] text-slate-500 dark:text-slate-300/85">
            Nominalnie
          </span>
        </div>

        {/* Kafelek 2: Łącznie (wyróżniony) */}
        <div
          id="tile-total-hours"
          style={{ padding: "var(--pad-tile-y) var(--pad-tile-x)" }}
          className="flex min-w-0 flex-col justify-between gap-0.5 rounded-lg border border-sky-500/30 bg-sky-500/[0.09] dark:border-sky-400/30 dark:bg-sky-400/[0.1]"
        >
          <span className="truncate whitespace-nowrap text-[length:clamp(11px,1.7vmin,12.5px)] font-semibold text-sky-700 dark:text-sky-300">
            Łącznie
          </span>
          <span className="truncate whitespace-nowrap text-[length:var(--text-kpi)] font-extrabold leading-tight tabular-nums tracking-normal text-slate-950 dark:text-white">
            {formatHours(totalHours)} h
          </span>
          <span className="compact-hide-sub truncate whitespace-nowrap text-[length:var(--text-2xs)] text-sky-700/90 dark:text-sky-300/90">
            Aktualny czas
          </span>
        </div>

        {/* Kafelek 3: Nadgodziny */}
        <div
          id="tile-overtime-hours"
          style={{ padding: "var(--pad-tile-y) var(--pad-tile-x)" }}
          className={`flex min-w-0 flex-col justify-between gap-0.5 rounded-lg border transition-colors ${overtimeBorderClass}`}
        >
          <span className="truncate whitespace-nowrap text-[length:clamp(11px,1.7vmin,12.5px)] font-semibold text-slate-600 dark:text-slate-300">
            Nadgodziny
          </span>
          <span
            className={`truncate whitespace-nowrap text-[length:var(--text-lg)] font-bold leading-tight tabular-nums tracking-normal ${overtimeColorClass}`}
          >
            {overtimeText}
          </span>
          <span className="compact-hide-sub truncate whitespace-nowrap text-[length:var(--text-2xs)] text-slate-500 dark:text-slate-300/85">
            Różnica
          </span>
        </div>
      </div>

      {/* Pasek postępu */}
      <div className="mt-[var(--gap-sm)] h-1.5 w-full overflow-hidden rounded-full bg-slate-900/[0.08] dark:bg-white/[0.1]">
        <div
          style={{ width: `${pct}%` }}
          className="h-full rounded-full bg-gradient-to-r from-sky-500 to-cyan-400 transition-all duration-300"
        />
      </div>

      {/* Najbliższa pracująca sobota (08:00–20:00) + dni wolne / reset */}
      <div className="mt-[var(--gap-sm)] flex items-center justify-between gap-2 border-t border-slate-900/[0.07] pt-[var(--gap-sm)] text-[length:clamp(11.5px,1.8vmin,13px)] dark:border-white/[0.08]">
        <button
          id="btn-next-saturday"
          type="button"
          disabled={!jumpTargetDay || !onJumpToDay}
          onClick={() => jumpTargetDay && onJumpToDay?.(jumpTargetDay)}
          title={
            jumpTargetDay
              ? `Przejdź do soboty ${jumpTargetDay} ${shortMonth}`
              : undefined
          }
          className="flex min-w-0 items-center gap-1.5 text-left transition-colors hover:text-emerald-600 disabled:cursor-default dark:hover:text-emerald-300"
        >
          <CalendarCheck2 className="h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-emerald-600 dark:text-emerald-400" />
          <span className="shrink-0 whitespace-nowrap tabular-nums tracking-normal text-slate-600 dark:text-slate-300">
            Sobota {saturdayRangeLabel}:
          </span>
          <span
            className={`truncate whitespace-nowrap font-semibold tabular-nums tracking-normal ${
              nextSaturday.isToday
                ? "text-emerald-600 dark:text-emerald-300"
                : "text-slate-900 dark:text-white"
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
              className="inline-flex items-center gap-1 whitespace-nowrap rounded bg-amber-500/14 px-1.5 py-0.5 text-[length:var(--text-xs)] font-semibold text-amber-700 transition-colors hover:bg-amber-500/24 dark:bg-amber-400/18 dark:text-amber-300 dark:hover:bg-amber-400/28"
            >
              <RotateCcw className="h-3 w-3" />
              Reset
            </button>
          )}
          <span className="whitespace-nowrap text-[length:clamp(11.5px,1.8vmin,13px)] font-medium tabular-nums tracking-normal text-slate-600 dark:text-slate-300">
            {daysOff} wolnych
          </span>
        </div>
      </div>
    </section>
  );
}
