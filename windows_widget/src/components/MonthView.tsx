import { useMemo, useState } from "react";
import { Building2, Calendar, Pencil, StickyNote } from "lucide-react";
import type {
  DayEntry,
  OverridesMap,
  ScheduleMeta,
  TrainerSummary,
} from "../types/schedule";
import { getNoteForDay, type NotesMap } from "../utils/notes";
import { getEffectiveShift, getOverrideForDay } from "../utils/overrides";
import {
  formatHours,
  formatHoursDelta,
  formatPlNumber,
  formatShortPaddedShift,
  formatUniformShiftRange,
  getMonthLeadingEmptyCells,
  getShiftStyle,
  getShortMonthName,
  roundHalfHour,
} from "../utils/schedule";
import {
  computeDayPeakOccupancy,
  computeDayStaffing,
} from "../utils/staffing";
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
  includeWeekendsInLowStaffing: boolean;
  onChangeLowStaffingThreshold: (nextThreshold: number) => void;
  onToggleIncludeWeekendsInLowStaffing: () => void;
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
  includeWeekendsInLowStaffing,
  onChangeLowStaffingThreshold,
  onToggleIncludeWeekendsInLowStaffing,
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

  // Szczyt jednoczesnej obsady wybranego dnia (z uwzględnieniem nadpisań i kroku 30 min)
  const selectedPeak = useMemo(
    () =>
      computeDayPeakOccupancy(selectedDay, trainerNames, overrides, MAX_STATIONS),
    [selectedDay, trainerNames, overrides]
  );

  // Statystyki wolnych stanowisk w dni robocze (dni z pracującą obsadą) — polski przecinek dziesiętny
  const activeDays = days.filter((d) =>
    Object.values(d.shifts).some((s) => s.hours > 0)
  );
  const avgMorning =
    activeDays.length > 0
      ? formatPlNumber(
          activeDays.reduce((acc, d) => acc + d.freeStations.morning8_16, 0) /
            activeDays.length,
          1
        )
      : formatPlNumber(0, 1);
  const avgEvening =
    activeDays.length > 0
      ? formatPlNumber(
          activeDays.reduce((acc, d) => acc + d.freeStations.evening15_22, 0) /
            activeDays.length,
          1
        )
      : formatPlNumber(0, 1);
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

      {/* Pasek narzędzi: szybkie filtry + próg słabej obsady + przełącznik "+ week." */}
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
                  title={`Oznacz dni robocze z obsadą ≤ ${val} osób jako słabą obsadę`}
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

          <button
            id="btn-toggle-weekends-low-staffing"
            type="button"
            aria-pressed={includeWeekendsInLowStaffing}
            onClick={onToggleIncludeWeekendsInLowStaffing}
            title={
              includeWeekendsInLowStaffing
                ? "Ostrzeganie „Słaba obsada” obejmuje także soboty i niedziele (kliknij, aby wykluczyć weekendy)"
                : "Ostrzeganie „Słaba obsada” dotyczy wyłącznie dni roboczych pn–pt (kliknij, aby uwzględnić też weekendy)"
            }
            className={`whitespace-nowrap rounded-lg border px-1.5 py-0.5 text-[length:var(--text-2xs)] font-semibold transition-colors ${
              includeWeekendsInLowStaffing
                ? "border-amber-500/45 bg-amber-500/18 text-amber-800 dark:border-amber-400/45 dark:bg-amber-400/20 dark:text-amber-200"
                : "border-slate-900/10 bg-slate-900/[0.03] text-slate-500 hover:bg-slate-900/[0.07] hover:text-slate-800 dark:border-white/10 dark:bg-white/[0.04] dark:text-slate-400 dark:hover:bg-white/[0.08] dark:hover:text-slate-200"
            }`}
          >
            + week.
          </button>
        </div>
      </div>

      {/* Legenda zmian — spójny zapis 08:00–16:00 */}
      <div className="flex shrink-0 flex-wrap items-center justify-between gap-x-2 gap-y-0.5 text-[length:var(--text-2xs)] tabular-nums text-slate-500 dark:text-slate-400">
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-1.5 w-1.5 rounded-full bg-sky-500 dark:bg-sky-400" />
          I zm. ({formatUniformShiftRange(8, 16)})
        </span>
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-1.5 w-1.5 rounded-full bg-amber-500 dark:bg-amber-400" />
          II zm. ({formatUniformShiftRange(15, 21)})
        </span>
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-1.5 w-1.5 rounded-full bg-cyan-500 dark:bg-cyan-400" />
          I+II ({formatUniformShiftRange(8, 21)})
        </span>
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-1.5 w-1.5 rounded-full bg-emerald-500 dark:bg-emerald-400" />
          Sob. ({formatUniformShiftRange(8, 20)})
        </span>
        <span className="flex items-center gap-1 whitespace-nowrap">
          <span className="h-1.5 w-1.5 rounded-full bg-violet-600 dark:bg-violet-400" />
          Notatka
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

      {/* Siatka dni wybranego miesiąca — 100% elastyczna wysokość */}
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

          // Domyślnie ostrzeganie "Słaba obsada" dotyczy wyłącznie dni roboczych (pn–pt),
          // chyba że użytkownik włączył przełącznik "+ week."
          const isLowStaffing =
            staffing.workingCount > 0 &&
            staffing.workingCount <= lowStaffingThreshold &&
            (includeWeekendsInLowStaffing || !entry.isWeekend);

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

          const fullShiftLabel = formatUniformShiftRange(
            shift.startHour,
            shift.endHour,
            "WOLNE"
          );
          const cellShiftShort =
            shift.type === "off" ? "—" : formatShortPaddedShift(shift);

          const tooltipParts = [
            `${entry.weekday}, ${entry.day} ${shortMonth} — ${shift.label} (${fullShiftLabel}, ${formatHours(shift.hours)}h)`,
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
            `Wolne stan.: 08:00–16:00 (${entry.freeStations.morning8_16}), 15:00–21:00 (${entry.freeStations.evening15_22})`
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
                  : dayNote
                  ? `border-violet-600/45 hover:border-violet-500 dark:border-violet-400/45 dark:hover:border-violet-300 ${style.cellBg}`
                  : override
                  ? `border-amber-500/60 ring-1 ring-amber-500/35 hover:border-amber-500 dark:border-amber-400/60 dark:ring-amber-400/30 ${style.cellBg}`
                  : `border-slate-900/[0.06] hover:border-slate-900/20 dark:border-white/[0.07] dark:hover:border-white/20 ${style.cellBg}`
              }`}
            >
              {/* Subtelny fioletowy pasek na górze komórki, gdy dzień ma notatkę */}
              {dayNote && (
                <span
                  aria-hidden="true"
                  className="pointer-events-none absolute inset-x-0 top-0 h-[2px] bg-gradient-to-r from-violet-600/80 via-violet-400 to-violet-600/80 dark:from-violet-400/80 dark:via-violet-300 dark:to-violet-400/80"
                />
              )}

              {/* Górny wiersz: dzień + badge notatki + kropki + powiększony ołówek */}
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
                    <button
                      type="button"
                      data-month-note-badge={entry.date}
                      onClick={(e) => {
                        e.stopPropagation();
                        onOpenDayEdit(entry.date, "note");
                      }}
                      title={`Notatka: ${dayNote.text} (kliknij, aby edytować)`}
                      aria-label={`Edytuj notatkę dla ${entry.day} ${shortMonth}`}
                      className="inline-flex h-[19px] min-w-[19px] shrink-0 items-center justify-center rounded-md border border-violet-600/35 bg-violet-500/[0.16] text-violet-700 transition-colors hover:bg-violet-500/28 dark:border-violet-400/40 dark:bg-violet-500/[0.2] dark:text-violet-300 dark:hover:bg-violet-500/32"
                    >
                      <StickyNote className="h-3 w-3 shrink-0" />
                    </button>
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
                      onOpenDayEdit(entry.date, "note");
                    }}
                    title={`Edytuj ${entry.day} ${shortMonth} (Notatka, Godziny, Zamiana)`}
                    aria-label={`Edytuj ${entry.day} ${shortMonth}`}
                    className="flex h-[22px] w-[22px] shrink-0 items-center justify-center rounded-full p-1 text-slate-600 opacity-65 transition-all duration-150 hover:bg-sky-500/20 hover:text-sky-700 hover:opacity-100 group-hover:opacity-100 dark:text-slate-300 dark:hover:bg-cyan-400/25 dark:hover:text-cyan-200"
                  >
                    <Pencil className="h-3.5 w-3.5" />
                  </button>
                </span>
              </div>

              {/* Środkowy wiersz (gdy istnieje notatka): krótki klikalny podgląd notatki */}
              {dayNote && (
                <button
                  type="button"
                  data-month-note-text={entry.date}
                  onClick={(e) => {
                    e.stopPropagation();
                    onOpenDayEdit(entry.date, "note");
                  }}
                  title={`Notatka: ${dayNote.text}`}
                  className="compact-hide-sub w-full truncate rounded bg-violet-500/[0.12] px-1 py-[1px] text-left text-[9.5px] font-medium leading-tight text-violet-800 transition-colors hover:bg-violet-500/22 dark:bg-violet-500/[0.18] dark:text-violet-300 dark:hover:bg-violet-500/28"
                >
                  {dayNote.text}
                </button>
              )}

              {/* Dolny wiersz: spójny krótki zapis godzin (08–16) + licznik obsady (3/4) */}
              <div className="flex w-full min-w-0 items-baseline justify-between gap-0.5 px-0.5">
                <span
                  className={`truncate whitespace-nowrap text-[length:var(--text-2xs)] font-semibold leading-none tabular-nums ${
                    isSelected
                      ? "text-sky-800 dark:text-white"
                      : style.cellText
                  }`}
                >
                  {cellShiftShort}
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

      {/* Podsumowanie wolnych stanowisk + realny szczyt w godzinie wspólnej (np. 15:00–16:00) */}
      <div
        id="free-stations-card"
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
          <span
            id="free-stations-avg"
            className="shrink-0 whitespace-nowrap text-[length:var(--text-2xs)] tabular-nums text-slate-500 dark:text-slate-400"
          >
            śr. rob.: {avgMorning} / {avgEvening}
          </span>
        </div>

        <div className="mt-[var(--gap-sm)] grid grid-cols-2 gap-2.5">
          {/* Blok 08:00–16:00 */}
          <div className="min-w-0">
            <div className="flex items-center justify-between text-[length:var(--text-2xs)] tabular-nums">
              <span className="truncate whitespace-nowrap text-slate-500 dark:text-slate-400">
                Blok {formatUniformShiftRange(8, 16)}
              </span>
              <span className="shrink-0 whitespace-nowrap font-bold text-slate-800 dark:text-slate-100">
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

          {/* Blok 15:00–21:00 (spójny z legendą i faktyczną II zmianą) */}
          <div className="min-w-0">
            <div className="flex items-center justify-between text-[length:var(--text-2xs)] tabular-nums">
              <span className="truncate whitespace-nowrap text-slate-500 dark:text-slate-400">
                Blok {formatUniformShiftRange(15, 21)}
              </span>
              <span className="shrink-0 whitespace-nowrap font-bold text-slate-800 dark:text-slate-100">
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

        {/* Dynamiczny szczyt jednoczesnej obsady w godzinie zazębiania się zmian (np. Szczyt 15:00–16:00) */}
        {selectedPeak.hasOverlapPeak && selectedPeak.rangeLabel && (
          <div
            id="free-stations-peak-row"
            title={`Zazębianie zmian (${selectedPeak.rangeLabel}): pracuje jednocześnie ${selectedPeak.peakOccupied} z ${MAX_STATIONS} stanowisk (${selectedPeak.peakNames.join(", ")}), zostaje ${selectedPeak.freeAtPeak} wolnych`}
            className="mt-[var(--gap-sm)] border-t border-slate-900/[0.07] pt-[var(--gap-sm)] dark:border-white/[0.08]"
          >
            <div className="flex items-center justify-between gap-2 text-[length:var(--text-2xs)] tabular-nums">
              <div className="flex min-w-0 items-center gap-1.5">
                <span className="truncate whitespace-nowrap font-semibold text-orange-700 dark:text-amber-300">
                  Szczyt {selectedPeak.rangeLabel}
                </span>
                <span className="hidden truncate whitespace-nowrap text-slate-500 min-[820px]:inline dark:text-slate-400">
                  • zazębianie zmian ({selectedPeak.peakOccupied} os. naraz)
                </span>
              </div>
              <span
                id="free-stations-peak-value"
                className={`shrink-0 whitespace-nowrap font-bold ${
                  selectedPeak.freeAtPeak <= 2
                    ? "text-orange-700 dark:text-amber-300"
                    : "text-slate-800 dark:text-slate-100"
                }`}
              >
                {selectedPeak.freeAtPeak} / {MAX_STATIONS}
              </span>
            </div>
            <div className="mt-1 flex gap-1">
              {Array.from({ length: MAX_STATIONS }).map((_, i) => (
                <span
                  key={i}
                  className={`h-1.5 flex-1 rounded-full transition-colors ${
                    i < selectedPeak.freeAtPeak
                      ? selectedPeak.freeAtPeak <= 2
                        ? "bg-gradient-to-r from-amber-500 to-rose-500 dark:from-amber-400 dark:to-rose-400"
                        : "bg-emerald-500 dark:bg-emerald-400"
                      : "bg-slate-900/10 dark:bg-white/10"
                  }`}
                />
              ))}
            </div>
          </div>
        )}
      </div>
    </aside>
  );
}
