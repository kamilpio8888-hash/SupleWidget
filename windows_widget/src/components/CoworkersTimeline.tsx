import { Users } from "lucide-react";
import type { DayEntry, OverridesMap } from "../types/schedule";
import { getEffectiveShift } from "../utils/overrides";
import {
  computeOverlap,
  computeTimelineBounds,
  formatDecimalHour,
  formatHours,
  formatShortName,
  getShiftStyle,
  toTimelinePercent,
} from "../utils/schedule";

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

  // Zmiana aktywnego użytkownika pobierana WYŁĄCZNIE przez getEffectiveShift do obliczenia wspólnych godzin
  const activeUserShift = getEffectiveShift(
    dayEntry,
    selectedTrainer,
    overrides
  );

  // Każdy współpracownik ma własny, w pełni odizolowany odczyt: overrides[`${colleague}__${dayEntry.date}`]
  const coworkerEntries = coworkers.map((colleague) => ({
    colleague,
    shift: getEffectiveShift(dayEntry, colleague, overrides),
  }));

  const allShifts = [
    activeUserShift,
    ...coworkerEntries.map((item) => item.shift),
  ].filter(Boolean);

  const { start: axisStart, end: axisEnd, ticks } =
    computeTimelineBounds(allShifts);

  const activeUserRange =
    activeUserShift.startHour !== null && activeUserShift.endHour !== null
      ? {
          left: toTimelinePercent(activeUserShift.startHour, axisStart, axisEnd),
          width:
            toTimelinePercent(activeUserShift.endHour, axisStart, axisEnd) -
            toTimelinePercent(activeUserShift.startHour, axisStart, axisEnd),
        }
      : null;

  return (
    <section
      aria-label="Współpracownicy tego dnia"
      className="glass-card flex flex-col rounded-xl px-3 py-2"
    >
      {/* Nagłówek + legenda wspólnych godzin */}
      <div className="mb-1 flex items-center justify-between gap-2">
        <div className="flex items-center gap-1.5">
          <Users className="h-3.5 w-3.5 text-slate-500 dark:text-slate-400" />
          <h2 className="text-[10.5px] font-semibold uppercase tracking-wider text-slate-600 dark:text-slate-300">
            Współpracownicy
          </h2>
        </div>

        <div className="flex items-center gap-2 text-[10px] text-slate-500 dark:text-slate-400">
          {activeUserRange ? (
            <span className="flex items-center gap-1">
              <span className="h-2 w-2 rounded-xs bg-emerald-500 dark:bg-emerald-400" />
              wspólne
            </span>
          ) : (
            <span>
              Oś {String(axisStart).padStart(2, "0")}:00–
              {String(axisEnd).padStart(2, "0")}:00
            </span>
          )}
        </div>
      </div>

      {/* Dynamiczna skala godzinowa (domyślnie 07:00 - 22:00, rozszerzana do 23:00/24:00) */}
      <div className="relative mb-1 h-3 w-full">
        {ticks.map((hour, idx) => {
          const pct = toTimelinePercent(hour, axisStart, axisEnd);
          const alignClass =
            idx === 0
              ? "translate-x-0"
              : idx === ticks.length - 1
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

      {/* Lista 3 współpracowników z niezależnymi paskami osi czasu */}
      <div className="space-y-2">
        {coworkerEntries.map(({ colleague, shift }) => {
          const style = getShiftStyle(shift.type);
          const overlap = computeOverlap(activeUserShift, shift);

          const workLeft =
            shift.startHour !== null
              ? toTimelinePercent(shift.startHour, axisStart, axisEnd)
              : 0;
          const workWidth =
            shift.startHour !== null && shift.endHour !== null
              ? toTimelinePercent(shift.endHour, axisStart, axisEnd) - workLeft
              : 0;

          const overlapLeft = overlap
            ? toTimelinePercent(overlap.startHour, axisStart, axisEnd)
            : 0;
          const overlapWidth = overlap
            ? toTimelinePercent(overlap.endHour, axisStart, axisEnd) -
              overlapLeft
            : 0;

          const shiftHoursText =
            shift.type === "off" ||
            shift.startHour === null ||
            shift.endHour === null
              ? "WOLNE"
              : `${formatDecimalHour(shift.startHour)}–${formatDecimalHour(shift.endHour)}`;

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

                <div className="flex shrink-0 items-center gap-1.5">
                  {overlap && (
                    <span
                      title={`Wspólne godziny z ${colleague}: ${formatDecimalHour(overlap.startHour)}–${formatDecimalHour(overlap.endHour)} (${formatHours(overlap.hours)}h)`}
                      className="rounded-md bg-emerald-500/15 px-1.5 py-0.2 text-[9.5px] font-semibold tabular-nums text-emerald-700 ring-1 ring-emerald-500/25 dark:bg-emerald-400/15 dark:text-emerald-300 dark:ring-emerald-400/30"
                    >
                      wsp. {formatHours(overlap.hours)}h
                    </span>
                  )}
                  <span
                    className={`text-[10.5px] font-semibold tabular-nums ${
                      shift.type === "off"
                        ? "text-slate-400 dark:text-slate-500"
                        : "text-slate-700 dark:text-slate-200"
                    }`}
                  >
                    {shiftHoursText}
                  </span>
                </div>
              </div>

              {/* Pasek osi czasu */}
              <div className="relative h-2 w-full overflow-hidden rounded-full bg-slate-900/[0.07] dark:bg-white/[0.08]">
                {ticks.slice(1, -1).map((tick) => (
                  <span
                    key={tick}
                    style={{
                      left: `${toTimelinePercent(tick, axisStart, axisEnd)}%`,
                    }}
                    className="pointer-events-none absolute inset-y-0 w-px bg-slate-900/[0.06] dark:bg-white/[0.07]"
                  />
                ))}

                {/* Delikatny cień zmiany aktywnej osoby (kontekst) */}
                {activeUserRange && (
                  <div
                    style={{
                      left: `${activeUserRange.left}%`,
                      width: `${activeUserRange.width}%`,
                    }}
                    className="pointer-events-none absolute inset-y-0 border-x border-sky-500/25 bg-sky-500/[0.08] dark:border-sky-400/25 dark:bg-sky-400/[0.08]"
                  />
                )}

                {/* Godziny pracy współpracownika (wyłącznie z getEffectiveShift(dayEntry, colleague, overrides)) */}
                {workWidth > 0 && (
                  <div
                    style={{
                      left: `${workLeft}%`,
                      width: `${workWidth}%`,
                    }}
                    title={`${colleague}: ${shiftHoursText} (${formatHours(shift.hours)}h)`}
                    className={`absolute inset-y-0.5 rounded-full transition-all duration-200 ${style.barFill}`}
                  />
                )}

                {/* Wyraźnie wyróżnione wspólne godziny */}
                {overlap && overlapWidth > 0 && (
                  <div
                    style={{
                      left: `${overlapLeft}%`,
                      width: `${overlapWidth}%`,
                    }}
                    title={`Wspólne godziny z ${colleague}: ${formatDecimalHour(overlap.startHour)}–${formatDecimalHour(overlap.endHour)} (${formatHours(overlap.hours)}h)`}
                    className="absolute inset-y-0 rounded-full bg-emerald-500 shadow-[0_0_8px_rgba(16,185,129,0.55)] ring-1 ring-white/40 transition-all duration-200 dark:bg-emerald-400 dark:shadow-[0_0_10px_rgba(52,211,153,0.5)] dark:ring-slate-950/30"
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
