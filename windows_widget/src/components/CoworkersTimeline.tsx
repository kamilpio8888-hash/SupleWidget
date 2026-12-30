import { Users } from "lucide-react";
import type { DayEntry, OverridesMap } from "../types/schedule";
import { getEffectiveShift } from "../utils/overrides";
import {
  formatDecimalHour,
  formatHours,
  formatShortName,
  getShiftStyle,
} from "../utils/schedule";

const AXIS_START = 7;
const AXIS_END = 22;
const AXIS_SPAN = AXIS_END - AXIS_START; // 15 godzin = 100% szerokości
const AXIS_TICKS = [7, 12, 17, 22];

function toFixedAxisPercent(hour: number): number {
  const clamped = Math.max(AXIS_START, Math.min(AXIS_END, hour));
  return ((clamped - AXIS_START) / AXIS_SPAN) * 100;
}

interface CoworkersTimelineProps {
  /** Oryginalny, niemutowany obiekt dnia z grafiku */
  dayEntry: DayEntry;
  selectedTrainer: string;
  trainerNames: string[];
  overrides: OverridesMap;
}

export function CoworkersTimeline({
  dayEntry,
  selectedTrainer,
  trainerNames,
  overrides,
}: CoworkersTimelineProps) {
  const coworkers = trainerNames.filter((name) => name !== selectedTrainer);

  // Każdy współpracownik ma własny, w pełni odizolowany odczyt: overrides[`${colleague}__${dayEntry.date}`]
  const coworkerEntries = coworkers.map((colleague) => ({
    colleague,
    shift: getEffectiveShift(dayEntry, colleague, overrides),
  }));

  return (
    <section
      aria-label="Współpracownicy tego dnia"
      className="glass-card flex flex-col rounded-xl px-3 py-2"
    >
      {/* Nagłówek + stały zakres osi */}
      <div className="mb-1 flex items-center justify-between gap-2">
        <div className="flex items-center gap-1.5">
          <Users className="h-3.5 w-3.5 text-slate-500 dark:text-slate-400" />
          <h2 className="text-[10.5px] font-semibold uppercase tracking-wider text-slate-600 dark:text-slate-300">
            Współpracownicy
          </h2>
        </div>

        <span className="text-[9.5px] font-medium tabular-nums text-slate-400 dark:text-slate-500">
          Oś 07:00–22:00
        </span>
      </div>

      {/* Sztywna skala godzinowa 07:00 – 22:00 (15h = 100%) */}
      <div className="relative mb-1 h-3 w-full">
        {AXIS_TICKS.map((hour, idx) => {
          const pct = toFixedAxisPercent(hour);
          const alignClass =
            idx === 0
              ? "translate-x-0"
              : idx === AXIS_TICKS.length - 1
              ? "-translate-x-full"
              : "-translate-x-1/2";
          return (
            <span
              key={hour}
              style={{ left: `${pct}%` }}
              className={`absolute top-0 text-[9px] font-medium tabular-nums text-slate-400 dark:text-slate-500 ${alignClass}`}
            >
              {String(hour).padStart(2, "0")}:00
            </span>
          );
        })}
      </div>

      {/* Lista 3 współpracowników — każdy pasek liczony WYŁĄCZNIE z jego własnych godzin */}
      <div className="space-y-2">
        {coworkerEntries.map(({ colleague, shift }) => {
          const style = getShiftStyle(shift.type);

          const hasWorkBar =
            shift.type !== "off" &&
            shift.startHour !== null &&
            shift.endHour !== null &&
            shift.endHour > shift.startHour;

          const barStart = hasWorkBar
            ? Math.max(AXIS_START, Math.min(AXIS_END, shift.startHour!))
            : AXIS_START;
          const barEnd = hasWorkBar
            ? Math.max(barStart, Math.min(AXIS_END, shift.endHour!))
            : AXIS_START;

          const workLeft = ((barStart - AXIS_START) / AXIS_SPAN) * 100;
          const workWidth = ((barEnd - barStart) / AXIS_SPAN) * 100;

          const shiftHoursText = !hasWorkBar
            ? "WOLNE"
            : `${formatDecimalHour(shift.startHour!)}–${formatDecimalHour(shift.endHour!)}`;

          return (
            <div
              key={colleague}
              data-colleague={colleague}
              data-colleague-shift={shiftHoursText}
              className="space-y-1"
            >
              <div className="flex items-center justify-between gap-2 text-[11px]">
                <div className="flex min-w-0 items-center gap-1.5">
                  <span
                    className={`h-1.5 w-1.5 shrink-0 rounded-full ${style.dot}`}
                  />
                  <span
                    className="truncate font-medium text-slate-800 dark:text-slate-200"
                    title={colleague}
                  >
                    {formatShortName(colleague)}
                  </span>
                </div>

                <span
                  className={`shrink-0 text-[10.5px] font-semibold tabular-nums ${
                    shift.type === "off"
                      ? "text-slate-400 dark:text-slate-500"
                      : "text-slate-700 dark:text-slate-200"
                  }`}
                >
                  {shiftHoursText}
                </span>
              </div>

              {/* Sztywny tor osi czasu 07:00 – 22:00 */}
              <div className="relative h-2 w-full overflow-hidden rounded-full bg-slate-900/[0.07] dark:bg-white/[0.08]">
                {AXIS_TICKS.slice(1, -1).map((tick) => (
                  <span
                    key={tick}
                    style={{ left: `${toFixedAxisPercent(tick)}%` }}
                    className="pointer-events-none absolute inset-y-0 w-px bg-slate-900/[0.07] dark:bg-white/[0.08]"
                  />
                ))}

                {/* Nieruchomy pasek godzin pracy współpracownika */}
                {hasWorkBar && workWidth > 0 && (
                  <div
                    data-colleague-bar={colleague}
                    style={{
                      left: `${workLeft}%`,
                      width: `${workWidth}%`,
                    }}
                    title={`${colleague}: ${shiftHoursText} (${formatHours(shift.hours)}h)`}
                    className={`absolute inset-y-0 rounded-full ${style.barFill}`}
                  />
                )}
              </div>
            </div>
          );
        })}
      </div>
    </section>
  );
}
