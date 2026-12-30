import { Users } from "lucide-react";
import type { DayEntry, OverridesMap } from "../types/schedule";
import { getEffectiveShift } from "../utils/overrides";
import {
  formatHours,
  formatShortName,
  formatUniformShiftRange,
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
      style={{
        padding: "var(--pad-card)",
        gap: "clamp(3px, 0.8vh, 8px)",
      }}
      className="glass-card flex shrink-0 min-w-0 flex-col overflow-hidden rounded-xl"
    >
      {/* Nagłówek + stały zakres osi */}
      <div className="flex shrink-0 items-center justify-between gap-2">
        <div className="flex min-w-0 items-center gap-1.5">
          <Users className="h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-slate-500 dark:text-slate-400" />
          <h2 className="truncate whitespace-nowrap text-[length:var(--text-xs)] font-semibold uppercase tracking-wider text-slate-600 dark:text-slate-300">
            Współpracownicy
          </h2>
        </div>

        <span className="shrink-0 whitespace-nowrap text-[length:var(--text-2xs)] font-medium tabular-nums text-slate-400 dark:text-slate-500">
          Oś 07:00–22:00
        </span>
      </div>

      {/* Wspólny 3-kolumnowy grid: [Nazwisko] [Tor 07:00–22:00] [Godziny] */}
      <div
        id="coworkers-grid"
        style={{
          gridTemplateColumns: "minmax(86px, 0.9fr) minmax(0, 1.8fr) auto",
          columnGap: "8px",
          rowGap: "clamp(3px, 0.8vh, 8px)",
        }}
        className="grid shrink-0 items-center"
      >
        {/* Wiersz skali — etykiety wyłącznie w środkowej kolumnie nad torem pasków */}
        <div aria-hidden="true" className="shrink-0" />
        <div
          id="coworkers-scale-row"
          className="relative h-[clamp(10px,1.5vh,13px)] w-full shrink-0"
        >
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
                className={`absolute top-0 whitespace-nowrap text-[length:var(--text-2xs)] font-medium leading-none tabular-nums text-slate-400 dark:text-slate-500 ${alignClass}`}
              >
                {String(hour).padStart(2, "0")}:00
              </span>
            );
          })}
        </div>
        <div aria-hidden="true" className="shrink-0" />

        {/* Wiersze współpracowników (1 linia na osobę) */}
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
            : formatUniformShiftRange(shift.startHour, shift.endHour, "WOLNE");

          return (
            <div
              key={colleague}
              data-colleague={colleague}
              data-colleague-shift={shiftHoursText}
              className="contents"
            >
              {/* Kolumna 1: kolorowa kropka + skrócone nazwisko */}
              <div className="flex min-w-0 shrink-0 items-center gap-1.5 text-[length:var(--text-xs)] leading-tight">
                <span
                  className={`h-1.5 w-1.5 shrink-0 rounded-full ${style.dot}`}
                />
                <span
                  className="truncate whitespace-nowrap font-medium text-slate-800 dark:text-slate-200"
                  title={colleague}
                >
                  {formatShortName(colleague)}
                </span>
              </div>

              {/* Kolumna 2: sztywny tor osi czasu 07:00 – 22:00 */}
              <div className="relative h-[var(--bar-h)] w-full shrink-0 overflow-hidden rounded-full bg-slate-900/[0.07] dark:bg-white/[0.08]">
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

              {/* Kolumna 3: godziny zmiany wyrównane do prawej */}
              <span
                data-colleague-hours={colleague}
                className={`shrink-0 whitespace-nowrap text-right text-[length:var(--text-xs)] font-semibold leading-tight tabular-nums ${
                  shift.type === "off"
                    ? "text-slate-400 dark:text-slate-500"
                    : "text-slate-700 dark:text-slate-200"
                }`}
              >
                {shiftHoursText}
              </span>
            </div>
          );
        })}
      </div>
    </section>
  );
}
