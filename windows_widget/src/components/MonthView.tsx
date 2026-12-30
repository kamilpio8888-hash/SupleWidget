import { useState } from "react";
import { Building2, Calendar, Pencil } from "lucide-react";
import type {
  DayEntry,
  OverridesMap,
  ScheduleMeta,
  TrainerSummary,
} from "../types/schedule";
import { getNoteForDay, type NotesMap } from "../utils/notes";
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
import { computeDayStaffing } from "../utils/staffing";
import type { DayEditTab } from "./DayEditModal";

export type MonthFilter = "all" | "low" | "saturday" | "afternoon" | "off";

interface MonthViewProps {
  inTauri?: boolean;
  meta: ScheduleMeta;
  days: DayEntry[];
  selectedIndex: number;
  selectedTrainer: string;
  trainerNames: string[];
  trainerSummary: TrainerSummary;
  monthDeltaHours: number;
  overrides: OverridesMap;
  notes: NotesMap;
  lowStaffingThreshold: number;
  onChangeLowStaffingThreshold: (nextThreshold: number) => void;
  onSelectDayIndex: (index: number) => void;
  onOpenDayEdit: (dateKey: string, initialTab?: DayEditTab) => void;
}

const WEEKDAY_HEADERS = ["Pn", "Wt", "Śr", "Cz", "Pt", "So", "Nd"];
const MAX_STATIONS = 6;

const FILTER_OPTIONS: Array<{ id: MonthFilter; label: string }> = [
  { id: "all", label: "Wszystkie" },
  { id: "low", label: "Słaba obsada" },
  { id: "saturday", label: "Soboty" },
  { id: "afternoon", label: "II zmiany" },
  { id: "off", label: "Wolne" },
];

export function MonthView({
  meta,
  days,
  selectedIndex,
  selectedTrainer,
  trainerNames,
  trainerSummary,
  monthDeltaHours,
  overrides,
  notes,
  lowStaffingThreshold,
  onChangeLowStaffingThreshold,
  onSelectDayIndex,
  onOpenDayEdit,
}: MonthViewProps) {
  const [activeFilter, setActiveFilter] = useState<MonthFilter>("all");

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

  const maxThresholdChoices = Math.max(1, Math.min(4, trainerNames.length));
  const thresholdOptions = Array.from(
    { length: maxThresholdChoices },
    (_, i) => i + 1
  );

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
      style={{ padding: "var(--pad-shell)" }}
      className="flex h-full min-h-0 min-w-0 flex-1 flex-col gap-[var(--gap-sm)] border-t border-slate-900/[0.07] min-[680px]:border-t-0 min-[680px]:border-l dark:border-white/[0.07]"
    >
      {/* Nagłówek widoku miesiąca */}
      <div className="flex shrink-0 items-center justify-between gap-2">
        <div className="flex min-w-0 items-center gap-1.5">
          <Calendar className="h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-sky-500 dark:text-sky-400" />
          <h2 className="truncate whitespace-nowrap text-[length:var(--text-base)] font-bold tracking-tight text-slate-900 dark:text-white">
            {meta.month} {meta.year}
          </h2>
        </div>

        <div className="flex shrink-0 items-center gap-1 text-[length:var(--text-2xs)] font-medium tabular-nums text-slate-500 dark:text-slate-400">
          <span className="whitespace-nowrap rounded-md bg-slate-900/[0.05] px-1.5 py-0.5 dark:bg-white/[0.06]">
            {trainerSummary.workingDays} pracy
          </span>
          <span className="whitespace-nowrap rounded-md bg-slate-900/[0.05] px-1.5 py-0.5 dark:bg-white/[0.06]">
            {trainerSummary.daysOff} wolnych
          </span>
          <span className="whitespace-nowrap rounded-md bg-sky-500/12 px-1.5 py-0.5 font-semibold text-sky-700 dark:bg-sky-400/15 dark:text-sky-300">
            {formatHours(trainerSummary.totalHours)}h
            {deltaLabel ? ` (${deltaLabel})` : ""}
          </span>
        </div>
      </div>

      {/* Pasek narzędzi: szybkie filtry + próg słabej obsady */}
      <div
        id="month-view-toolbar"
        className="flex shrink-0 flex-wrap items-center justify-between gap-1.5"
      >
        <div className="flex flex-wrap items-center gap-1">
          {FILTER_OPTIONS.map((opt) => {
            const active = activeFilter === opt.id;
            return (
              <button
                key={opt.id}
                type="button"
                data-month-filter={opt.id}
                aria-pressed={active}
                onClick={() => setActiveFilter(opt.id)}
                className={`whitespace-nowrap rounded-full border px-2 py-0.5 text-[length:var(--text-2xs)] font-semibold transition-colors ${
                  active
                    ? opt.id === "low"
                      ? "border-amber-500/45 bg-amber-500/18 text-amber-800 dark:border-amber-400/45 dark:bg-amber-400/20 dark:text-amber-200"
                      : "border-sky-500/45 bg-sky-500/16 text-sky-800 dark:border-cyan-400/45 dark:bg-cyan-400/18 dark:text-cyan-200"
                    : "border-slate-900/[0.08] bg-slate-900/[0.03] text-slate-600 hover:bg-slate-900/[0.07] dark:border-white/[0.08] dark:bg-white/[0.03] dark:text-slate-300 dark:hover:bg-white/[0.08]"
                }`}
              >
                {opt.label}
              </button>
            );
          })}
        </div>

        <div className="flex shrink-0 items-center gap-1 text-[length:var(--text-2xs)] text-slate-500 dark:text-slate-400">
          <span className="whitespace-nowrap">Próg obsady:</span>
          <div
            id="low-staffing-threshold-group"
            className="inline-flex items-center rounded-lg border border-slate-900/10 bg-slate-900/[0.03] p-0.5 dark:border-white/10 dark:bg-white/[0.04]"
          >
            {thresholdOptions.map((val) => {
              const selected = lowStaffingThreshold === val;
              return (
                <button
                  key={val}
                  type="button"
                  data-threshold-opt={val}
                  aria-pressed={selected}
                  onClick={() => onChangeLowStaffingThreshold(val)}
                  title={`Oznacz dni z obsadą ≤ ${val} osób jako słabą obsadę`}
                  className={`rounded-md px-1.5 py-0.5 text-[length:var(--text-2xs)] font-bold tabular-nums leading-none transition-colors ${
                    selected
                      ? "bg-amber-500/25 text-amber-800 dark:bg-amber-400/25 dark:text-amber-200"
                      : "text-slate-500 hover:text-slate-800 dark:text-slate-400 dark:hover:text-slate-100"
                  }`}
                >
                  ≤{val}
                </button>
              );
            })}
          </div>
        </div>
      </div>

      {/* Legenda zmian */}
      <div className="flex shrink-0 flex-wrap items-center justify-between gap-x-2 gap-y-0.5 text-[length:var(--text-2xs)] text-slate-500 dark:text-slate-400">
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-1.5 w-1.5 rounded-full bg-sky-500 dark:bg-sky-400" />
          I zm. (8-16)
        </span>
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-1.5 w-1.5 rounded-full bg-amber-500 dark:bg-amber-400" />
          II zm. (15-21)
        </span>
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-1.5 w-1.5 rounded-full bg-cyan-500 dark:bg-cyan-400" />
          I+II (8-21)
        </span>
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-1.5 w-1.5 rounded-full bg-emerald-500 dark:bg-emerald-400" />
          Sob. (8-20)
        </span>
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-1.5 w-1.5 rounded-full bg-orange-500 dark:bg-rose-400" />
          Słaba obsada (≤{lowStaffingThreshold})
        </span>
      </div>

      {/* Nagłówki dni tygodnia */}
      <div className="grid shrink-0 grid-cols-7 gap-[var(--gap-sm)] text-center">
        {WEEKDAY_HEADERS.map((wd, idx) => (
          <div
            key={wd}
            className={`text-[length:var(--text-2xs)] font-semibold uppercase tracking-wider ${
              idx >= 5
                ? "text-slate-400 dark:text-slate-500"
                : "text-slate-500 dark:text-slate-400"
            }`}
          >
            {wd}
          </div>
        ))}
      </div>

      {/* Siatka dni wybranego miesiąca — 100% elastyczna wysokość bez sztywnego min-h */}
      <div
        className={`grid min-h-0 min-w-0 flex-1 grid-cols-7 ${rowGridClass} gap-[var(--gap-sm)]`}
      >
        {Array.from({ length: leadingEmpty }).map((_, idx) => (
          <div key={`pad-${idx}`} className="min-h-0 min-w-0 rounded-lg" />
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
          const dayNote = getNoteForDay(notes, selectedTrainer, entry.date);
          const staffing = computeDayStaffing(entry, trainerNames, overrides);
          const isLowStaffing =
            staffing.workingCount > 0 &&
            staffing.workingCount <= lowStaffingThreshold;

          const matchesFilter = (() => {
            switch (activeFilter) {
              case "low":
                return isLowStaffing;
              case "saturday":
                return entry.weekday.trim().toLowerCase() === "sobota";
              case "afternoon":
                return shift.type === "afternoon";
              case "off":
                return shift.type === "off";
              case "all":
              default:
                return true;
            }
          })();

          const dayDelta = override
            ? formatHoursDelta(roundHalfHour(shift.hours - override.originalHours))
            : "";

          const tooltipParts = [
            `${entry.weekday}, ${entry.day} ${shortMonth} — ${shift.label} (${formatCompactShift(shift)}, ${formatHours(shift.hours)}h)`,
            staffing.workingNames.length > 0
              ? `Obsada: ${staffing.label} (${staffing.workingNames.join(", ")})`
              : `Obsada: ${staffing.label} (brak pracujących)`,
          ];
          if (dayNote) {
            tooltipParts.push(`Notatka: ${dayNote.text}`);
          }
          if (override) {
            tooltipParts.push(
              `Korekta ręczna${dayDelta ? ` (${dayDelta})` : ""}, baza: ${override.originalShift}${override.note ? ` • ${override.note}` : ""}`
            );
          }
          tooltipParts.push(
            `Wolne stan.: 8-16 (${entry.freeStations.morning8_16}), 15-22 (${entry.freeStations.evening15_22})`
          );

          return (
            <div
              key={entry.date}
              role="button"
              tabIndex={0}
              data-month-date={entry.date}
              data-overridden={override ? "true" : undefined}
              data-has-note={dayNote ? "true" : undefined}
              data-low-staffing={isLowStaffing ? "true" : undefined}
              data-cell-staffing={staffing.label}
              data-filter-dimmed={!matchesFilter ? "true" : undefined}
              onClick={() => onSelectDayIndex(idx)}
              onKeyDown={(e) => {
                if (e.key === "Enter" || e.key === " ") {
                  e.preventDefault();
                  onSelectDayIndex(idx);
                }
              }}
              title={tooltipParts.join(" | ")}
              style={{
                padding: "clamp(2px, 0.5vh, 6px) clamp(2px, 0.45vw, 6px)",
              }}
              className={`group relative flex min-h-0 min-w-0 cursor-pointer flex-col items-center justify-between overflow-hidden rounded-lg border transition-all duration-150 ${
                !matchesFilter ? "opacity-25" : "opacity-100"
              } ${
                isSelected
                  ? "border-sky-500 bg-sky-500/15 ring-2 ring-sky-500/35 dark:border-sky-400 dark:bg-sky-400/20 dark:ring-sky-400/30"
                  : isLowStaffing
                  ? `border-orange-500/55 ring-1 ring-rose-500/25 hover:border-orange-500 dark:border-orange-400/55 dark:ring-rose-400/25 ${style.cellBg}`
                  : override
                  ? `border-amber-500/60 ring-1 ring-amber-500/35 hover:border-amber-500 dark:border-amber-400/60 dark:ring-amber-400/30 ${style.cellBg}`
                  : `border-slate-900/[0.06] hover:border-slate-900/20 dark:border-white/[0.07] dark:hover:border-white/20 ${style.cellBg}`
              }`}
            >
              <div className="flex w-full min-w-0 items-center justify-between gap-0.5 px-0.5">
                <span
                  className={`text-[length:var(--text-xs)] font-bold leading-none tabular-nums ${
                    isSelected
                      ? "text-sky-700 dark:text-sky-200"
                      : entry.isWeekend
                      ? "text-slate-500 dark:text-slate-400"
                      : "text-slate-800 dark:text-slate-200"
                  }`}
                >
                  {entry.day}
                </span>
                <span className="flex shrink-0 items-center gap-0.5">
                  {dayNote && (
                    <span
                      className="h-1.5 w-1.5 rounded-full bg-violet-500 ring-1 ring-white/40 dark:bg-violet-400 dark:ring-slate-900"
                      title={`Notatka: ${dayNote.text}`}
                    />
                  )}
                  {isLowStaffing && (
                    <span
                      className="h-1.5 w-1.5 rounded-full bg-gradient-to-br from-amber-400 to-rose-500 ring-1 ring-white/40 dark:ring-slate-900"
                      title={`Słaba obsada: ${staffing.label}`}
                    />
                  )}
                  {override && (
                    <span
                      className="h-1.5 w-1.5 rounded-full bg-amber-500 ring-1 ring-white/50 dark:bg-amber-400 dark:ring-slate-900"
                      title="Dzień edytowany ręcznie"
                    />
                  )}
                  <span className={`h-1.5 w-1.5 rounded-full ${style.dot}`} />
                  <button
                    type="button"
                    data-edit-month-day={entry.date}
                    onClick={(e) => {
                      e.stopPropagation();
                      onOpenDayEdit(entry.date, "hours");
                    }}
                    title={`Edytuj ${entry.day} ${shortMonth} (Godziny, Notatka, Zamiana)`}
                    aria-label={`Edytuj ${entry.day} ${shortMonth}`}
                    className="flex h-3.5 w-3.5 shrink-0 items-center justify-center rounded text-slate-500 opacity-35 transition-all duration-150 hover:bg-sky-500/20 hover:text-sky-700 hover:opacity-100 group-hover:opacity-95 dark:text-slate-300 dark:hover:bg-cyan-400/25 dark:hover:text-cyan-200"
                  >
                    <Pencil className="h-2.5 w-2.5" />
                  </button>
                </span>
              </div>

              <div className="flex w-full min-w-0 items-baseline justify-between gap-0.5 px-0.5">
                <span
                  className={`truncate whitespace-nowrap text-[length:var(--text-2xs)] font-semibold leading-none tabular-nums ${
                    isSelected
                      ? "text-sky-800 dark:text-white"
                      : style.cellText
                  }`}
                >
                  {shift.type === "off" ? "—" : formatCompactShift(shift)}
                </span>
                <span
                  className={`shrink-0 whitespace-nowrap text-[length:clamp(8.5px,1.15vmin,10px)] font-semibold leading-none tabular-nums ${
                    isLowStaffing
                      ? "text-orange-700 dark:text-amber-300"
                      : "text-slate-500/80 dark:text-slate-400/80"
                  }`}
                >
                  {staffing.label}
                </span>
              </div>
            </div>
          );
        })}
      </div>

      {/* Podsumowanie wolnych stanowisk */}
      <div
        style={{ padding: "var(--pad-card)" }}
        className="glass-card shrink-0 min-w-0 rounded-xl"
      >
        <div className="flex items-center justify-between gap-2">
          <div className="flex min-w-0 items-center gap-1.5 text-[length:var(--text-xs)] font-semibold text-slate-700 dark:text-slate-200">
            <Building2 className="h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-sky-500 dark:text-sky-400" />
            <span className="truncate whitespace-nowrap">
              Wolne stanowiska • {selectedDay.day} {shortMonth}
            </span>
          </div>
          <span className="shrink-0 whitespace-nowrap text-[length:var(--text-2xs)] tabular-nums text-slate-400 dark:text-slate-500">
            śr. rob.: {avgMorning} / {avgEvening}
          </span>
        </div>

        <div className="mt-[var(--gap-sm)] grid grid-cols-2 gap-2.5">
          {/* Blok 8-16 */}
          <div className="min-w-0">
            <div className="flex items-center justify-between text-[length:var(--text-2xs)]">
              <span className="truncate whitespace-nowrap text-slate-500 dark:text-slate-400">
                Blok 8–16
              </span>
              <span className="shrink-0 whitespace-nowrap font-bold tabular-nums text-slate-800 dark:text-slate-100">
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
            <div className="compact-hide-sub mt-1 truncate whitespace-nowrap text-[length:var(--text-2xs)] tabular-nums text-slate-400 dark:text-slate-500">
              Min. w mies.: {minMorning} wolnych
            </div>
          </div>

          {/* Blok 15-22 */}
          <div className="min-w-0">
            <div className="flex items-center justify-between text-[length:var(--text-2xs)]">
              <span className="truncate whitespace-nowrap text-slate-500 dark:text-slate-400">
                Blok 15–22
              </span>
              <span className="shrink-0 whitespace-nowrap font-bold tabular-nums text-slate-800 dark:text-slate-100">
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
            <div className="compact-hide-sub mt-1 truncate whitespace-nowrap text-[length:var(--text-2xs)] tabular-nums text-slate-400 dark:text-slate-500">
              Min. w mies.: {minEvening} wolnych
            </div>
          </div>
        </div>
      </div>
    </aside>
  );
}
