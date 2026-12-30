import { Building2, Calendar } from "lucide-react";
import type {
  DayEntry,
  OverridesMap,
  ScheduleMeta,
  TrainerSummary,
} from "../types/schedule";
import { getEffectiveShift, getOverrideForDay } from "../utils/overrides";
import {
  formatCompactShift,
  formatHours,
  formatHoursDelta,
  getMonthLeadingEmptyCells,
  getShiftStyle,
  getShortMonthName,
  roundHalfHour,
} from "../utils/schedule";

interface MonthViewProps {
  inTauri?: boolean;
  meta: ScheduleMeta;
  days: DayEntry[];
  selectedIndex: number;
  selectedTrainer: string;
  trainerSummary: TrainerSummary;
  monthDeltaHours: number;
  overrides: OverridesMap;
  onSelectDayIndex: (index: number) => void;
}

const WEEKDAY_HEADERS = ["Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd"];
const MAX_STATIONS = 6;

export function MonthView({
  inTauri = false,
  meta,
  days,
  selectedIndex,
  selectedTrainer,
  trainerSummary,
  monthDeltaHours,
  overrides,
  onSelectDayIndex,
}: MonthViewProps) {
  const leadingEmpty = getMonthLeadingEmptyCells(meta.year, meta.monthNumber);
  const selectedDay = days[selectedIndex];
  const shortMonth = getShortMonthName(meta.monthNumber);
  const deltaLabel = formatHoursDelta(monthDeltaHours);
  const totalCalendarRows = Math.ceil((leadingEmpty + days.length) / 7);
  const rowGridClass =
    totalCalendarRows <= 4
      ? "grid-rows-4"
      : totalCalendarRows === 5
      ? "grid-rows-5"
      : "grid-rows-6";

  // Statystyki wolnych stanowisk w dni robocze (dni z pracującą obsadą)
  const activeDays = days.filter((d) =>
    Object.values(d.shifts).some((s) => s.hours > 0)
  );
  const avgMorning =
    activeDays.length > 0
      ? (
          activeDays.reduce((acc, d) => acc + d.freeStations.morning8_16, 0) /
          activeDays.length
        ).toFixed(1)
      : "0.0";
  const avgEvening =
    activeDays.length > 0
      ? (
          activeDays.reduce((acc, d) => acc + d.freeStations.evening15_22, 0) /
          activeDays.length
        ).toFixed(1)
      : "0.0";
  const minMorning =
    activeDays.length > 0
      ? Math.min(...activeDays.map((d) => d.freeStations.morning8_16))
      : 0;
  const minEvening =
    activeDays.length > 0
      ? Math.min(...activeDays.map((d) => d.freeStations.evening15_22))
      : 0;

  return (
    <aside
      aria-label="Widok miesiąca"
      className={
        inTauri
          ? "flex h-full flex-1 flex-col border-l border-slate-900/[0.07] p-3.5 dark:border-white/[0.07]"
          : "flex min-w-0 flex-1 flex-col border-t border-slate-900/[0.07] p-3 sm:p-4 min-[720px]:border-t-0 min-[720px]:border-l dark:border-white/[0.07]"
      }
    >
      {/* Nagłówek widoku miesiąca */}
      <div className="flex flex-wrap items-center justify-between gap-2">
        <div className="flex items-center gap-2">
          <Calendar className="h-4 w-4 text-sky-500 dark:text-sky-400" />
          <h2 className="text-[13px] font-bold tracking-tight text-slate-900 sm:text-[14px] dark:text-white">
            {meta.month} {meta.year}
          </h2>
        </div>

        <div className="flex items-center gap-1.5 text-[10px] font-medium tabular-nums text-slate-500 dark:text-slate-400">
          <span className="rounded-md bg-slate-900/[0.05] px-1.5 py-0.5 dark:bg-white/[0.06]">
            {trainerSummary.workingDays} pracy
          </span>
          <span className="rounded-md bg-slate-900/[0.05] px-1.5 py-0.5 dark:bg-white/[0.06]">
            {trainerSummary.daysOff} wolnych
          </span>
          <span className="rounded-md bg-sky-500/12 px-1.5 py-0.5 font-semibold text-sky-700 dark:bg-sky-400/15 dark:text-sky-300">
            {formatHours(trainerSummary.totalHours)}h
            {deltaLabel ? ` (${deltaLabel})` : ""}
          </span>
        </div>
      </div>

      {/* Legenda zmian */}
      <div className="mt-2 flex flex-wrap items-center justify-between gap-x-2.5 gap-y-1 text-[9.5px] text-slate-500 sm:text-[10.5px] dark:text-slate-400">
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-2 w-2 rounded-full bg-sky-500 dark:bg-sky-400" />
          I zm. (8-16)
        </span>
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-2 w-2 rounded-full bg-amber-500 dark:bg-amber-400" />
          II zm. (15-21)
        </span>
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-2 w-2 rounded-full bg-cyan-500 dark:bg-cyan-400" />
          I+II (8-21)
        </span>
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-2 w-2 rounded-full bg-emerald-500 dark:bg-emerald-400" />
          Sob. (8-20)
        </span>
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-2 w-2 rounded-full bg-slate-400 dark:bg-slate-600" />
          Wolne
        </span>
      </div>

      {/* Nagłówki dni tygodnia */}
      <div className="mt-2.5 grid grid-cols-7 gap-1 sm:gap-1.5 text-center">
        {WEEKDAY_HEADERS.map((wd, idx) => (
          <div
            key={wd}
            className={`text-[10px] font-semibold uppercase tracking-wider ${
              idx >= 5
                ? "text-slate-400 dark:text-slate-500"
                : "text-slate-500 dark:text-slate-400"
            }`}
          >
            {wd}
          </div>
        ))}
      </div>

      {/* Siatka dni wybranego miesiąca */}
      <div
        className={`mt-1.5 grid flex-1 grid-cols-7 ${rowGridClass} ${
          inTauri ? "gap-1.5" : "gap-1 sm:gap-1.5 lg:gap-2"
        }`}
      >
        {Array.from({ length: leadingEmpty }).map((_, idx) => (
          <div key={`pad-${idx}`} className="rounded-lg" />
        ))}

        {days.map((entry, idx) => {
          const shift = getEffectiveShift(entry, selectedTrainer, overrides);
          const style = getShiftStyle(shift.type);
          const isSelected = idx === selectedIndex;
          const override = getOverrideForDay(
            overrides,
            selectedTrainer,
            entry.date
          );
          const dayDelta = override
            ? formatHoursDelta(roundHalfHour(shift.hours - override.originalHours))
            : "";

          const tooltipParts = [
            `${entry.weekday}, ${entry.day} ${shortMonth} — ${shift.label} (${formatCompactShift(shift)}, ${formatHours(shift.hours)}h)`,
          ];
          if (override) {
            tooltipParts.push(
              `Korekta ręczna${dayDelta ? ` (${dayDelta})` : ""}, baza: ${override.originalShift}${override.note ? ` • ${override.note}` : ""}`
            );
          }
          tooltipParts.push(
            `Wolne stan.: 8-16 (${entry.freeStations.morning8_16}), 15-22 (${entry.freeStations.evening15_22})`
          );

          return (
            <button
              key={entry.date}
              type="button"
              data-overridden={override ? "true" : undefined}
              onClick={() => onSelectDayIndex(idx)}
              title={tooltipParts.join(" | ")}
              className={`group relative flex flex-col items-center justify-between rounded-lg border transition-all ${
                inTauri
                  ? "px-1 py-1.5"
                  : "min-h-[46px] px-1 py-1.5 sm:min-h-[54px] sm:px-2 sm:py-2"
              } ${
                isSelected
                  ? "border-sky-500 bg-sky-500/15 ring-2 ring-sky-500/35 dark:border-sky-400 dark:bg-sky-400/20 dark:ring-sky-400/30"
                  : override
                  ? `border-amber-500/60 ring-1 ring-amber-500/35 hover:border-amber-500 dark:border-amber-400/60 dark:ring-amber-400/30 ${style.cellBg}`
                  : `border-slate-900/[0.06] hover:border-slate-900/20 dark:border-white/[0.07] dark:hover:border-white/20 ${style.cellBg}`
              }`}
            >
              <div className="flex w-full items-center justify-between px-0.5">
                <span
                  className={`text-[11px] font-bold leading-none tabular-nums sm:text-[12px] ${
                    isSelected
                      ? "text-sky-700 dark:text-sky-200"
                      : entry.isWeekend
                      ? "text-slate-500 dark:text-slate-400"
                      : "text-slate-800 dark:text-slate-200"
                  }`}
                >
                  {entry.day}
                </span>
                <span className="flex items-center gap-0.5">
                  {override && (
                    <span
                      className="h-1.5 w-1.5 rounded-full bg-amber-500 ring-1 ring-white/50 dark:bg-amber-400 dark:ring-slate-900"
                      title="Dzień edytowany ręcznie"
                    />
                  )}
                  <span className={`h-1.5 w-1.5 rounded-full ${style.dot}`} />
                </span>
              </div>

              <span
                className={`mt-1 max-w-full truncate text-[9px] font-semibold leading-none tabular-nums sm:text-[10px] ${
                  isSelected
                    ? "text-sky-800 dark:text-white"
                    : style.cellText
                }`}
              >
                {shift.type === "off" ? "—" : formatCompactShift(shift)}
              </span>
            </button>
          );
        })}
      </div>

      {/* Podsumowanie wolnych stanowisk */}
      <div className="glass-card mt-2.5 rounded-xl px-3 py-2.5">
        <div className="flex items-center justify-between gap-2">
          <div className="flex items-center gap-1.5 text-[11px] font-semibold text-slate-700 dark:text-slate-200">
            <Building2 className="h-3.5 w-3.5 text-sky-500 dark:text-sky-400" />
            <span>
              Wolne stanowiska • {selectedDay.day} {shortMonth}
            </span>
          </div>
          <span className="text-[10px] tabular-nums text-slate-400 dark:text-slate-500">
            śr. rob.: {avgMorning} / {avgEvening}
          </span>
        </div>

        <div className="mt-2 grid grid-cols-2 gap-2.5">
          {/* Blok 8-16 */}
          <div>
            <div className="flex items-center justify-between text-[10.5px]">
              <span className="text-slate-500 dark:text-slate-400">Blok 8–16</span>
              <span className="font-bold tabular-nums text-slate-800 dark:text-slate-100">
                {selectedDay.freeStations.morning8_16} / {MAX_STATIONS}
              </span>
            </div>
            <div className="mt-1 flex gap-1">
              {Array.from({ length: MAX_STATIONS }).map((_, i) => (
                <span
                  key={i}
                  className={`h-1.5 flex-1 rounded-full transition-colors ${
                    i < selectedDay.freeStations.morning8_16
                      ? "bg-sky-500 dark:bg-sky-400"
                      : "bg-slate-900/10 dark:bg-white/10"
                  }`}
                />
              ))}
            </div>
            <div className="mt-1 text-[9.5px] tabular-nums text-slate-400 dark:text-slate-500">
              Min. w mies.: {minMorning} wolnych
            </div>
          </div>

          {/* Blok 15-22 */}
          <div>
            <div className="flex items-center justify-between text-[10.5px]">
              <span className="text-slate-500 dark:text-slate-400">Blok 15–22</span>
              <span className="font-bold tabular-nums text-slate-800 dark:text-slate-100">
                {selectedDay.freeStations.evening15_22} / {MAX_STATIONS}
              </span>
            </div>
            <div className="mt-1 flex gap-1">
              {Array.from({ length: MAX_STATIONS }).map((_, i) => (
                <span
                  key={i}
                  className={`h-1.5 flex-1 rounded-full transition-colors ${
                    i < selectedDay.freeStations.evening15_22
                      ? "bg-amber-500 dark:bg-amber-400"
                      : "bg-slate-900/10 dark:bg-white/10"
                  }`}
                />
              ))}
            </div>
            <div className="mt-1 text-[9.5px] tabular-nums text-slate-400 dark:text-slate-500">
              Min. w mies.: {minEvening} wolnych
            </div>
          </div>
        </div>
      </div>
    </aside>
  );
}
