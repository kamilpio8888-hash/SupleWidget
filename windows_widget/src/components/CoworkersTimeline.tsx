import { Users } from "lucide-react";
import type { DayEntry, ShiftEntry } from "../types/schedule";
import {
  computeOverlap,
  formatShortName,
  getShiftStyle,
  toTimelinePercent,
} from "../utils/schedule";

interface CoworkersTimelineProps {
  dayEntry: DayEntry;
  selectedTrainer: string;
  trainerNames: string[];
  primaryShift: ShiftEntry;
}

const AXIS_TICKS = [8, 12, 15, 18, 21];

export function CoworkersTimeline({
  dayEntry,
  selectedTrainer,
  trainerNames,
  primaryShift,
}: CoworkersTimelineProps) {
  const coworkers = trainerNames.filter((name) => name !== selectedTrainer);

  const primaryRange =
    primaryShift.startHour !== null && primaryShift.endHour !== null
      ? {
          left: toTimelinePercent(primaryShift.startHour),
          width:
            toTimelinePercent(primaryShift.endHour) -
            toTimelinePercent(primaryShift.startHour),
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
          {primaryRange ? (
            <span className="flex items-center gap-1">
              <span className="h-2 w-2 rounded-xs bg-emerald-500 dark:bg-emerald-400" />
              wspólne
            </span>
          ) : (
            <span>Oś 8:00–21:00</span>
          )}
        </div>
      </div>

      {/* Skala godzinowa 8:00 - 21:00 */}
      <div className="relative mb-1 h-3 w-full">
        {AXIS_TICKS.map((hour) => {
          const pct = toTimelinePercent(hour);
          const alignClass =
            hour === 8
              ? "translate-x-0"
              : hour === 21
              ? "-translate-x-full"
              : "-translate-x-1/2";
          return (
            <span
              key={hour}
              style={{ left: `${pct}%` }}
              className={`absolute top-0 text-[9px] font-medium tabular-nums text-slate-400 dark:text-slate-500 ${alignClass}`}
            >
              {hour}:00
            </span>
          );
        })}
      </div>

      {/* Lista 3 współpracowników z paskiem osi czasu */}
      <div className="space-y-2">
        {coworkers.map((name) => {
          const shift = dayEntry.shifts[name];
          const style = getShiftStyle(shift.type);
          const overlap = computeOverlap(primaryShift, shift);

          const workLeft =
            shift.startHour !== null ? toTimelinePercent(shift.startHour) : 0;
          const workWidth =
            shift.startHour !== null && shift.endHour !== null
              ? toTimelinePercent(shift.endHour) - workLeft
              : 0;

          const overlapLeft = overlap ? toTimelinePercent(overlap.startHour) : 0;
          const overlapWidth = overlap
            ? toTimelinePercent(overlap.endHour) - overlapLeft
            : 0;

          return (
            <div key={name} className="space-y-1">
              <div className="flex items-center justify-between gap-2 text-[11px]">
                <div className="flex items-center gap-1.5 min-w-0">
                  <span className={`h-1.5 w-1.5 shrink-0 rounded-full ${style.dot}`} />
                  <span
                    className="truncate font-medium text-slate-800 dark:text-slate-200"
                    title={name}
                  >
                    {formatShortName(name)}
                  </span>
                </div>

                <div className="flex shrink-0 items-center gap-1.5">
                  {overlap && (
                    <span
                      title={`Wspólne godziny: ${overlap.startHour}:00–${overlap.endHour}:00 (${overlap.hours}h)`}
                      className="rounded-md bg-emerald-500/15 px-1.5 py-0.2 text-[9.5px] font-semibold tabular-nums text-emerald-700 ring-1 ring-emerald-500/25 dark:bg-emerald-400/15 dark:text-emerald-300 dark:ring-emerald-400/30"
                    >
                      {overlap.startHour}–{overlap.endHour} ({overlap.hours}h)
                    </span>
                  )}
                  <span
                    className={`text-[10.5px] font-medium tabular-nums ${
                      shift.type === "off"
                        ? "text-slate-400 dark:text-slate-500"
                        : "text-slate-600 dark:text-slate-300"
                    }`}
                  >
                    {shift.type === "off"
                      ? "WOLNE"
                      : `${shift.startHour}:00–${shift.endHour}:00`}
                  </span>
                </div>
              </div>

              {/* Pasek osi czasu 8:00 - 21:00 */}
              <div className="relative h-2 w-full overflow-hidden rounded-full bg-slate-900/[0.07] dark:bg-white/[0.08]">
                {/* Delikatne znaczniki podziału osi */}
                {AXIS_TICKS.slice(1, -1).map((tick) => (
                  <span
                    key={tick}
                    style={{ left: `${toTimelinePercent(tick)}%` }}
                    className="pointer-events-none absolute inset-y-0 w-px bg-slate-900/[0.06] dark:bg-white/[0.07]"
                  />
                ))}

                {/* Delikatny cień zmiany wybranej osoby (kontekst) */}
                {primaryRange && (
                  <div
                    style={{
                      left: `${primaryRange.left}%`,
                      width: `${primaryRange.width}%`,
                    }}
                    className="pointer-events-none absolute inset-y-0 border-x border-sky-500/25 bg-sky-500/[0.08] dark:border-sky-400/25 dark:bg-sky-400/[0.08]"
                  />
                )}

                {/* Godziny pracy współpracownika */}
                {workWidth > 0 && (
                  <div
                    style={{
                      left: `${workLeft}%`,
                      width: `${workWidth}%`,
                    }}
                    title={`${name}: ${shift.startHour}:00–${shift.endHour}:00 (${shift.hours}h)`}
                    className={`absolute inset-y-0.5 rounded-full transition-all duration-200 ${style.barFill}`}
                  />
                )}

                {/* Wyraźnie wyróżnione wspólne godziny z wybraną osobą */}
                {overlap && overlapWidth > 0 && (
                  <div
                    style={{
                      left: `${overlapLeft}%`,
                      width: `${overlapWidth}%`,
                    }}
                    title={`Wspólne godziny z ${name}: ${overlap.startHour}:00–${overlap.endHour}:00 (${overlap.hours}h)`}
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
