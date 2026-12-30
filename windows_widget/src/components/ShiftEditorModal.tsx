import { useEffect, useMemo, useRef, useState } from "react";
import { Clock, RotateCcw, StickyNote, X } from "lucide-react";
import type {
  DayEntry,
  ScheduleMeta,
  ShiftEntry,
  ShiftOverride,
} from "../types/schedule";
import {
  buildShiftString,
  generateHalfHourOptions,
} from "../utils/overrides";
import {
  formatHours,
  formatHoursDelta,
  getShortMonthName,
  roundHalfHour,
} from "../utils/schedule";

interface ShiftEditorModalProps {
  meta: ScheduleMeta;
  dayEntry: DayEntry;
  currentShift: ShiftEntry;
  originalShift: ShiftEntry;
  existingOverride: ShiftOverride | null;
  onSave: (payload: {
    startHour: number | null;
    endHour: number | null;
    note: string;
  }) => void;
  onRestore: () => void;
  onClose: () => void;
}

const PRESETS: Array<{
  id: string;
  label: string;
  start: number | null;
  end: number | null;
}> = [
  { id: "8-16", label: "8-16", start: 8, end: 16 },
  { id: "15-21", label: "15-21", start: 15, end: 21 },
  { id: "8-20", label: "8-20", start: 8, end: 20 },
  { id: "WOLNE", label: "WOLNE", start: null, end: null },
];

export function ShiftEditorModal({
  meta,
  dayEntry,
  currentShift,
  originalShift,
  existingOverride,
  onSave,
  onRestore,
  onClose,
}: ShiftEditorModalProps) {
  const [isOff, setIsOff] = useState<boolean>(currentShift.type === "off");
  const [startHour, setStartHour] = useState<number>(
    currentShift.startHour ?? 8
  );
  const [endHour, setEndHour] = useState<number>(currentShift.endHour ?? 16);
  const [note, setNote] = useState<string>(existingOverride?.note ?? "");
  const backdropRef = useRef<HTMLDivElement>(null);

  const startOptions = useMemo(() => generateHalfHourOptions(6, 23.5), []);
  const endOptions = useMemo(
    () => generateHalfHourOptions(Math.min(23.5, startHour + 0.5), 24),
    [startHour]
  );

  useEffect(() => {
    const targetWin = backdropRef.current?.ownerDocument.defaultView ?? window;
    function handleKeyDown(e: KeyboardEvent) {
      if (e.key === "Escape") {
        e.stopPropagation();
        onClose();
      }
    }
    targetWin.addEventListener("keydown", handleKeyDown, true);
    return () => targetWin.removeEventListener("keydown", handleKeyDown, true);
  }, [onClose]);

  const handleStartChange = (nextStart: number) => {
    setStartHour(nextStart);
    if (endHour <= nextStart) {
      setEndHour(Math.min(24, roundHalfHour(nextStart + 0.5)));
    }
  };

  const applyPreset = (start: number | null, end: number | null) => {
    if (start === null || end === null) {
      setIsOff(true);
    } else {
      setIsOff(false);
      setStartHour(start);
      setEndHour(end);
    }
  };

  const previewHours = isOff ? 0 : roundHalfHour(Math.max(0, endHour - startHour));
  const deltaHours = roundHalfHour(previewHours - originalShift.hours);
  const shortMonth = getShortMonthName(meta.monthNumber);

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    if (isOff) {
      onSave({ startHour: null, endHour: null, note: note.trim() });
    } else {
      onSave({
        startHour: roundHalfHour(startHour),
        endHour: roundHalfHour(Math.max(startHour + 0.5, endHour)),
        note: note.trim(),
      });
    }
  };

  return (
    <div
      ref={backdropRef}
      id="shift-editor-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Edycja godzin zmiany"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-3 backdrop-blur-sm"
    >
      <form
        onSubmit={handleSubmit}
        className="w-full max-w-[min(340px,92vw)] max-h-[92vh] overflow-y-auto rounded-2xl border border-slate-900/12 bg-white/95 shadow-2xl backdrop-blur-2xl dark:border-white/12 dark:bg-slate-900/95"
      >
        {/* Nagłówek */}
        <div
          style={{ padding: "var(--pad-card)" }}
          className="flex items-center justify-between gap-2 border-b border-slate-900/[0.08] dark:border-white/[0.08]"
        >
          <div className="flex min-w-0 items-center gap-2">
            <Clock className="h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-sky-500 dark:text-sky-400" />
            <div className="min-w-0">
              <h2 className="truncate text-[length:var(--text-sm)] font-bold text-slate-900 dark:text-white">
                Edycja zmiany • {dayEntry.day} {shortMonth}
              </h2>
              <p className="truncate text-[length:var(--text-2xs)] text-slate-500 dark:text-slate-400">
                {dayEntry.weekday} • grafik bazowy:{" "}
                <strong className="font-semibold text-slate-700 dark:text-slate-200">
                  {originalShift.raw} ({formatHours(originalShift.hours)}h)
                </strong>
              </p>
            </div>
          </div>
          <button
            type="button"
            onClick={onClose}
            title="Zamknij"
            className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] shrink-0 items-center justify-center rounded-lg text-slate-400 transition-colors hover:bg-slate-900/[0.06] hover:text-slate-700 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
          >
            <X className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          </button>
        </div>

        <div
          style={{ padding: "var(--pad-card)", gap: "var(--gap-main)" }}
          className="flex flex-col"
        >
          {/* Szybkie presety */}
          <div>
            <div className="mb-1 text-[length:var(--text-2xs)] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
              Szybkie presety
            </div>
            <div className="grid grid-cols-4 gap-1.5">
              {PRESETS.map((preset) => {
                const active =
                  preset.start === null
                    ? isOff
                    : !isOff &&
                      startHour === preset.start &&
                      endHour === preset.end;
                return (
                  <button
                    key={preset.id}
                    type="button"
                    data-preset={preset.id}
                    onClick={() => applyPreset(preset.start, preset.end)}
                    className={`rounded-lg border px-1.5 py-1 text-[length:var(--text-xs)] font-semibold tabular-nums transition-all ${
                      active
                        ? "border-sky-500 bg-sky-500/15 text-sky-700 dark:border-sky-400 dark:bg-sky-400/20 dark:text-sky-200"
                        : "border-slate-900/10 bg-slate-900/[0.03] text-slate-700 hover:border-sky-500/40 dark:border-white/10 dark:bg-white/[0.04] dark:text-slate-200 dark:hover:border-sky-400/40"
                    }`}
                  >
                    {preset.label}
                  </button>
                );
              })}
            </div>
          </div>

          {/* Godziny Od / Do co 30 min */}
          <div className="grid grid-cols-2 gap-2">
            <label className="block">
              <span className="mb-1 block text-[length:var(--text-2xs)] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                Od (co 30 min)
              </span>
              <select
                id="select-shift-start"
                disabled={isOff}
                value={startHour}
                onChange={(e) => handleStartChange(Number(e.target.value))}
                className="w-full rounded-lg border border-slate-900/12 bg-white px-2.5 py-1.5 text-[length:var(--text-sm)] font-semibold tabular-nums text-slate-900 outline-none focus:border-sky-500 disabled:opacity-40 dark:border-white/12 dark:bg-slate-800 dark:text-white dark:focus:border-sky-400"
              >
                {startOptions.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </label>

            <label className="block">
              <span className="mb-1 block text-[length:var(--text-2xs)] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                Do (co 30 min)
              </span>
              <select
                id="select-shift-end"
                disabled={isOff}
                value={endHour}
                onChange={(e) => setEndHour(Number(e.target.value))}
                className="w-full rounded-lg border border-slate-900/12 bg-white px-2.5 py-1.5 text-[length:var(--text-sm)] font-semibold tabular-nums text-slate-900 outline-none focus:border-sky-500 disabled:opacity-40 dark:border-white/12 dark:bg-slate-800 dark:text-white dark:focus:border-sky-400"
              >
                {endOptions.map((opt) => (
                  <option key={opt.value} value={opt.value}>
                    {opt.label}
                  </option>
                ))}
              </select>
            </label>
          </div>

          {/* Podgląd sumy godzin i różnicy */}
          <div className="flex items-center justify-between rounded-xl border border-slate-900/[0.07] bg-slate-900/[0.03] px-3 py-1.5 text-[length:var(--text-xs)] dark:border-white/[0.07] dark:bg-white/[0.04]">
            <span className="text-slate-500 dark:text-slate-400">
              {isOff ? "WOLNE" : buildShiftString(startHour, endHour)}
            </span>
            <div className="flex items-center gap-1.5 tabular-nums">
              <strong className="font-bold text-slate-900 dark:text-white">
                {formatHours(previewHours)}h
              </strong>
              {deltaHours !== 0 && (
                <span
                  className={`rounded-md px-1.5 py-0.5 text-[length:var(--text-2xs)] font-semibold ${
                    deltaHours > 0
                      ? "bg-amber-500/15 text-amber-700 dark:bg-amber-400/18 dark:text-amber-300"
                      : "bg-rose-500/15 text-rose-700 dark:bg-rose-400/18 dark:text-rose-300"
                  }`}
                >
                  {formatHoursDelta(deltaHours)}
                </span>
              )}
            </div>
          </div>

          {/* Opcjonalna notatka */}
          <label className="block">
            <span className="mb-1 flex items-center gap-1 text-[length:var(--text-2xs)] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
              <StickyNote className="h-3 w-3" />
              Notatka (opcjonalnie)
            </span>
            <input
              id="input-shift-note"
              type="text"
              maxLength={80}
              value={note}
              onChange={(e) => setNote(e.target.value)}
              placeholder="np. nadgodziny, zamiana zmiany..."
              className="w-full rounded-lg border border-slate-900/12 bg-white px-2.5 py-1.5 text-[length:var(--text-sm)] text-slate-900 placeholder:text-slate-400 outline-none focus:border-sky-500 dark:border-white/12 dark:bg-slate-800 dark:text-white dark:placeholder:text-slate-500 dark:focus:border-sky-400"
            />
          </label>
        </div>

        {/* Stopka akcji */}
        <div
          style={{ padding: "var(--pad-card)" }}
          className="flex items-center justify-between gap-2 border-t border-slate-900/[0.08] bg-slate-900/[0.02] dark:border-white/[0.08] dark:bg-white/[0.02]"
        >
          {existingOverride ? (
            <button
              id="btn-restore-shift"
              type="button"
              onClick={onRestore}
              className="inline-flex items-center gap-1 whitespace-nowrap rounded-lg border border-amber-500/30 bg-amber-500/12 px-2.5 py-1.5 text-[length:var(--text-xs)] font-semibold text-amber-700 transition-colors hover:bg-amber-500/20 dark:border-amber-400/30 dark:bg-amber-400/15 dark:text-amber-300 dark:hover:bg-amber-400/25"
            >
              <RotateCcw className="h-3 w-3" />
              Przywróć z grafiku
            </button>
          ) : (
            <span className="text-[length:var(--text-2xs)] text-slate-400 dark:text-slate-500">
              Skok co 30 min
            </span>
          )}

          <div className="flex shrink-0 items-center gap-1.5">
            <button
              type="button"
              onClick={onClose}
              className="rounded-lg px-2.5 py-1.5 text-[length:var(--text-xs)] font-medium text-slate-600 transition-colors hover:bg-slate-900/[0.06] dark:text-slate-300 dark:hover:bg-white/[0.08]"
            >
              Anuluj
            </button>
            <button
              id="btn-save-shift"
              type="submit"
              className="rounded-lg bg-sky-500 px-3 py-1.5 text-[length:var(--text-xs)] font-semibold text-white shadow-sm transition-colors hover:bg-sky-600 dark:bg-sky-400 dark:text-slate-950 dark:hover:bg-sky-300"
            >
              Zapisz
            </button>
          </div>
        </div>
      </form>
    </div>
  );
}
