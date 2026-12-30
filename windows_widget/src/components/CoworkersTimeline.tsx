import { useState } from "react";
import { Users } from "lucide-react";
import type { DayEntry, OverridesMap, ShiftEntry } from "../types/schedule";
import { getEffectiveShift } from "../utils/overrides";
import {
  computeOverlap,
  formatHours,
  formatShortName,
  formatUniformShiftRange,
  getShiftStyle,
  isSameLocalDate,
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
  /** Aktywna zmiana wybranego użytkownika — używana WYŁĄCZNIE do tooltipu wspólnych godzin po hoverze */
  activeShift: ShiftEntry;
  now: Date;
}

export function CoworkersTimeline({
  dayEntry,
  selectedTrainer,
  trainerNames,
  overrides,
  activeShift,
  now,
}: CoworkersTimelineProps) {
  const [hoveredColleague, setHoveredColleague] = useState<string | null>(null);
  const coworkers = trainerNames.filter((name) => name !== selectedTrainer);

  // Każdy współpracownik ma własny, w pełni odizolowany odczyt: overrides[`${colleague}__${dayEntry.date}`]
  const coworkerEntries = coworkers.map((colleague) => ({
    colleague,
    shift: getEffectiveShift(dayEntry, colleague, overrides),
  }));

  // Linia "Teraz" — renderowana WYŁĄCZNIE dla dzisiejszej daty oraz godziny w zakresie 07:00–22:00
  const nowDecimal = now.getHours() + now.getMinutes() / 60;
  const showNowLine =
    isSameLocalDate(dayEntry.date, now) &&
    nowDecimal >= AXIS_START &&
    nowDecimal <= AXIS_END;
  const nowPct = showNowLine ? toFixedAxisPercent(nowDecimal) : 0;
  const nowLabelPct = Math.max(9, Math.min(91, nowPct));

  return (
    <section
      aria-label="Współpracownicy tego dnia"
      style={{
        padding: "var(--pad-card)",
        gap: "var(--gap-sm)",
      }}
      className="glass-card relative flex shrink-0 min-w-0 flex-col rounded-xl"
    >
      {/* Nagłówek + stały zakres osi */}
      <div className="flex shrink-0 items-center justify-between gap-2">
        <div className="flex min-w-0 items-center gap-1.5">
          <Users className="h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-slate-600 dark:text-slate-300" />
          <h2 className="truncate whitespace-nowrap text-[length:var(--text-xs)] font-semibold uppercase tracking-wider text-slate-700 dark:text-slate-200">
            Współpracownicy
          </h2>
        </div>

        <span className="shrink-0 whitespace-nowrap text-[length:var(--text-xs)] font-medium tabular-nums tracking-normal text-slate-600 dark:text-slate-300">
          Oś 07:00–22:00
        </span>
      </div>

      {/* Wspólny 3-kolumnowy grid: [Nazwisko] [Tor 07:00–22:00] [Godziny] */}
      <div
        id="coworkers-grid"
        style={{
          gridTemplateColumns: "minmax(98px, 0.95fr) minmax(0, 1.55fr) auto",
          columnGap: "10px",
          rowGap: "var(--gap-sm)",
        }}
        className="relative grid shrink-0 items-center"
      >
        {/* Ciągłe pionowe przerywane linie siatki (07:00, 12:00, 17:00, 22:00) w środkowej kolumnie */}
        <div
          aria-hidden="true"
          style={{
            gridColumn: "2 / 3",
            gridRow: `2 / ${coworkerEntries.length + 2}`,
          }}
          className="pointer-events-none relative z-0 h-full w-full"
        >
          {AXIS_TICKS.map((hour, idx) => {
            const pct = toFixedAxisPercent(hour);
            return (
              <span
                key={`grid-${hour}`}
                style={{ left: `${pct}%` }}
                className={`absolute inset-y-0 border-l border-dashed border-slate-900/[0.14] dark:border-white/[0.13] ${
                  idx === AXIS_TICKS.length - 1 ? "-translate-x-px" : ""
                }`}
              />
            );
          })}
        </div>

        {/* Pionowa linia "Teraz" ze świecącą kropką — WYŁĄCZNIE dla dzisiejszej daty i 07:00–22:00 */}
        {showNowLine && (
          <div
            id="coworkers-now-line"
            aria-hidden="true"
            style={{
              gridColumn: "2 / 3",
              gridRow: `1 / ${coworkerEntries.length + 2}`,
            }}
            className="pointer-events-none relative z-[15] h-full w-full"
          >
            {/* Subtelny podpis "Teraz" na górze (trzymany w granicach osi) */}
            <span
              id="coworkers-now-label"
              style={{ left: `${nowLabelPct}%` }}
              className="absolute -top-0.5 -translate-x-1/2 whitespace-nowrap rounded-full bg-rose-500/18 px-1.5 py-[0.5px] text-[length:clamp(9px,1.35vmin,10.5px)] font-bold leading-none text-rose-600 ring-1 ring-rose-500/35 backdrop-blur-sm dark:bg-rose-500/22 dark:text-rose-300 dark:ring-rose-400/40"
            >
              Teraz
            </span>
            {/* Świecąca kropka + linia pionowa przez wszystkie tory */}
            <span
              style={{ left: `${nowPct}%` }}
              className="absolute bottom-0 top-[clamp(11px,1.6vh,14px)] w-[1.5px] -translate-x-1/2 bg-gradient-to-b from-rose-500 via-rose-400/80 to-rose-400/30 shadow-[0_0_8px_rgba(244,63,94,0.75)] dark:from-rose-400 dark:via-rose-400/75 dark:to-rose-400/25"
            >
              <span className="absolute -top-1 left-1/2 h-2 w-2 -translate-x-1/2 rounded-full bg-rose-500 shadow-[0_0_8px_rgba(244,63,94,0.95)] ring-2 ring-rose-300/60 dark:bg-rose-400" />
            </span>
          </div>
        )}

        {/* Wiersz 1: Skala godzinowa wyłącznie w środkowej kolumnie */}
        <div
          aria-hidden="true"
          style={{ gridColumn: "1 / 2", gridRow: "1 / 2" }}
          className="shrink-0"
        />
        <div
          id="coworkers-scale-row"
          style={{ gridColumn: "2 / 3", gridRow: "1 / 2" }}
          className="relative z-10 h-[clamp(12px,1.7vh,15px)] w-full shrink-0"
        >
          {AXIS_TICKS.map((hour, idx) => {
            const pct = toFixedAxisPercent(hour);
            const alignClass =
              idx === 0
                ? "translate-x-0"
                : idx === AXIS_TICKS.length - 1
                ? "-translate-x-full"
                : "-translate-x-1/2";
            const nearNow = showNowLine && Math.abs(pct - nowLabelPct) < 13;
            return (
              <span
                key={hour}
                style={{ left: `${pct}%` }}
                className={`absolute top-0 whitespace-nowrap text-[length:clamp(10.5px,1.5vmin,11.5px)] font-medium leading-none tabular-nums tracking-normal transition-opacity duration-200 ${
                  nearNow
                    ? "text-slate-400/25 dark:text-slate-500/25"
                    : "text-slate-600 dark:text-slate-300"
                } ${alignClass}`}
              >
                {String(hour).padStart(2, "0")}:00
              </span>
            );
          })}
        </div>
        <div
          aria-hidden="true"
          style={{ gridColumn: "3 / 4", gridRow: "1 / 2" }}
          className="shrink-0"
        />

        {/* Wiersze współpracowników (1 linia na osobę, jawne wiersze siatki 2..N+1) */}
        {coworkerEntries.map(({ colleague, shift }, rowIdx) => {
          const gridRow = `${rowIdx + 2} / ${rowIdx + 3}`;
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

          // Pozycja i szerokość paska zależą WYŁĄCZNIE od godzin tego współpracownika
          const workLeft = ((barStart - AXIS_START) / AXIS_SPAN) * 100;
          const workWidth = ((barEnd - barStart) / AXIS_SPAN) * 100;

          const shiftHoursText = !hasWorkBar
            ? "WOLNE"
            : formatUniformShiftRange(shift.startHour, shift.endHour, "WOLNE");

          // Tooltip wspólnych godzin liczony tylko na potrzeby podglądu hover
          const isHovered = hoveredColleague === colleague;
          const overlap = isHovered ? computeOverlap(activeShift, shift) : null;
          const tooltipText = overlap
            ? `Wspólnie: ${formatUniformShiftRange(overlap.startHour, overlap.endHour)} (${formatHours(overlap.hours)}h)`
            : "Brak wspólnych godzin";
          const tooltipLeftPct = Math.max(
            18,
            Math.min(82, workLeft + workWidth / 2)
          );

          return (
            <div
              key={colleague}
              data-colleague={colleague}
              data-colleague-shift={shiftHoursText}
              className="contents"
            >
              {/* Kolumna 1: kolorowa kropka + skrócone nazwisko */}
              <div
                style={{ gridColumn: "1 / 2", gridRow }}
                className="flex min-w-0 shrink-0 items-center gap-1.5 text-[length:clamp(12.5px,1.9vmin,14px)] leading-tight"
              >
                <span
                  className={`h-2 w-2 shrink-0 rounded-full ${style.dot}`}
                />
                <span
                  className="truncate whitespace-nowrap font-medium text-slate-800 dark:text-slate-100"
                  title={colleague}
                >
                  {formatShortName(colleague)}
                </span>
              </div>

              {/* Kolumna 2: sztywny tor osi czasu 07:00 – 22:00 + pigułka + tooltip na hover */}
              <div
                style={{ gridColumn: "2 / 3", gridRow }}
                className={`relative flex h-[var(--bar-h)] w-full shrink-0 items-center ${
                  isHovered ? "z-40" : "z-10"
                }`}
              >
                <div className="relative h-full w-full overflow-hidden rounded-full bg-slate-900/[0.08] shadow-[inset_0_1px_2px_rgba(0,0,0,0.12)] dark:bg-white/[0.07] dark:shadow-[inset_0_1px_2px_rgba(0,0,0,0.35)]">
                  {/* Nieruchomy gradientowy pasek godzin pracy współpracownika */}
                  {hasWorkBar && workWidth > 0 && (
                    <div
                      data-colleague-bar={colleague}
                      onMouseEnter={() => setHoveredColleague(colleague)}
                      onMouseLeave={() =>
                        setHoveredColleague((curr) =>
                          curr === colleague ? null : curr
                        )
                      }
                      style={{
                        left: `${workLeft}%`,
                        width: `${workWidth}%`,
                      }}
                      className={`absolute inset-y-0 cursor-default rounded-full transition-[filter] duration-150 hover:brightness-110 ${style.barFill}`}
                    />
                  )}
                </div>

                {/* Oszklony tooltip wspólnych godzin widoczny WYŁĄCZNIE po hoverze na pasek */}
                {isHovered && hasWorkBar && (
                  <div
                    role="tooltip"
                    data-colleague-tooltip={colleague}
                    style={{ left: `${tooltipLeftPct}%` }}
                    className="pointer-events-none absolute bottom-[calc(100%+6px)] z-30 -translate-x-1/2 whitespace-nowrap rounded-lg border border-slate-900/12 bg-white/95 px-2.5 py-1 text-[length:var(--text-2xs)] font-semibold tabular-nums tracking-normal text-slate-800 shadow-lg backdrop-blur-xl dark:border-white/15 dark:bg-slate-900/92 dark:text-slate-100"
                  >
                    {tooltipText}
                  </div>
                )}
              </div>

              {/* Kolumna 3: godziny zmiany wyrównane do prawej */}
              <span
                data-colleague-hours={colleague}
                style={{ gridColumn: "3 / 4", gridRow }}
                className={`shrink-0 whitespace-nowrap text-right text-[length:clamp(12.5px,1.9vmin,14px)] font-semibold leading-tight tabular-nums tracking-normal ${
                  shift.type === "off"
                    ? "text-slate-500 dark:text-slate-400"
                    : "text-slate-800 dark:text-slate-100"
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
