import { useEffect, useMemo, useRef, useState } from "react";
import {
  AlertTriangle,
  ArrowLeftRight,
  Check,
  ChevronDown,
  Clock,
  Copy,
  Info,
  Pencil,
  RotateCcw,
  StickyNote,
  Trash2,
  X,
} from "lucide-react";
import type {
  DayEntry,
  OverridesMap,
  ScheduleMeta,
} from "../types/schedule";
import {
  MAX_NOTE_LENGTH,
  NOTE_QUICK_TAGS,
  type DayNoteEntry,
} from "../utils/notes";
import {
  buildShiftString,
  generateHalfHourOptions,
  getEffectiveShift,
  getOverrideForDay,
} from "../utils/overrides";
import {
  formatHours,
  formatHoursDelta,
  formatUniformShiftRange,
  getShiftStyle,
  getShortMonthName,
  roundHalfHour,
} from "../utils/schedule";
import {
  analyzeSwapCandidates,
  type SwapCandidate,
} from "../utils/staffing";

export type DayEditTab = "hours" | "note" | "swap";

interface DayEditModalProps {
  meta: ScheduleMeta;
  dayEntry: DayEntry;
  prevDay: DayEntry | null;
  nextDay: DayEntry | null;
  selectedTrainer: string;
  trainerNames: string[];
  overrides: OverridesMap;
  existingNote: DayNoteEntry | null;
  initialTab?: DayEditTab;
  onSaveShift: (payload: {
    startHour: number | null;
    endHour: number | null;
    note: string;
  }) => void;
  onRestoreShift: () => void;
  onSaveNote: (text: string) => void;
  onDeleteNote: () => void;
  onClose: () => void;
}

const PRESETS: Array<{
  id: string;
  label: string;
  start: number | null;
  end: number | null;
}> = [
  { id: "8-16", label: "08:00–16:00", start: 8, end: 16 },
  { id: "15-21", label: "15:00–21:00", start: 15, end: 21 },
  { id: "8-20", label: "08:00–20:00", start: 8, end: 20 },
  { id: "WOLNE", label: "WOLNE", start: null, end: null },
];

async function copyTextToClipboard(text: string): Promise<boolean> {
  try {
    if (
      navigator.clipboard &&
      typeof navigator.clipboard.writeText === "function"
    ) {
      await navigator.clipboard.writeText(text);
      return true;
    }
  } catch {
    // fallback dla file://
  }
  try {
    const ta = document.createElement("textarea");
    ta.value = text;
    ta.setAttribute("readonly", "");
    ta.style.position = "fixed";
    ta.style.opacity = "0";
    document.body.appendChild(ta);
    ta.select();
    const ok = document.execCommand("copy");
    document.body.removeChild(ta);
    return ok;
  } catch {
    return false;
  }
}

export function DayEditModal({
  meta,
  dayEntry,
  prevDay,
  nextDay,
  selectedTrainer,
  trainerNames,
  overrides,
  existingNote,
  initialTab = "note",
  onSaveShift,
  onRestoreShift,
  onSaveNote,
  onDeleteNote,
  onClose,
}: DayEditModalProps) {
  const originalShift = dayEntry.shifts[selectedTrainer];
  const effectiveShift = getEffectiveShift(dayEntry, selectedTrainer, overrides);
  const existingOverride = getOverrideForDay(
    overrides,
    selectedTrainer,
    dayEntry.date
  );

  const [activeTab, setActiveTab] = useState<DayEditTab>(initialTab);

  // Stan zakładki Godziny
  const [isOff, setIsOff] = useState<boolean>(effectiveShift.type === "off");
  const [startHour, setStartHour] = useState<number>(
    effectiveShift.startHour ?? 8
  );
  const [endHour, setEndHour] = useState<number>(effectiveShift.endHour ?? 16);
  const [shiftNote, setShiftNote] = useState<string>(
    existingOverride?.note ?? ""
  );

  // Stan zakładki Notatka
  const [noteDraft, setNoteDraft] = useState<string>(
    () => existingNote?.text ?? ""
  );
  const noteTextareaRef = useRef<HTMLTextAreaElement>(null);

  // Stan zakładki Zamiana
  const [sameExpanded, setSameExpanded] = useState(false);
  const [copiedName, setCopiedName] = useState<string | null>(null);
  const copyTimerRef = useRef<number | null>(null);

  const backdropRef = useRef<HTMLDivElement>(null);
  const shortMonth = getShortMonthName(meta.monthNumber);

  const startOptions = useMemo(() => generateHalfHourOptions(6, 23.5), []);
  const endOptions = useMemo(
    () => generateHalfHourOptions(Math.min(23.5, startHour + 0.5), 24),
    [startHour]
  );

  // Standardowe zamykanie aktywnego modalu klawiszem Escape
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

  useEffect(() => {
    if (activeTab === "note") {
      const el = noteTextareaRef.current;
      if (el) {
        el.focus();
        const len = el.value.length;
        el.setSelectionRange(len, len);
      }
    }
  }, [activeTab]);

  useEffect(() => {
    return () => {
      if (copyTimerRef.current !== null) {
        window.clearTimeout(copyTimerRef.current);
      }
    };
  }, []);

  // Analiza kandydatów do zamiany wyłącznie dla targetDateKey (dayEntry)
  const swapAnalysis = useMemo(
    () =>
      analyzeSwapCandidates({
        dayEntry,
        monthNumber: meta.monthNumber,
        prevDay,
        nextDay,
        selectedTrainer,
        trainerNames,
        overrides,
      }),
    [
      dayEntry,
      meta.monthNumber,
      prevDay,
      nextDay,
      selectedTrainer,
      trainerNames,
      overrides,
    ]
  );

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

  const previewHours = isOff
    ? 0
    : roundHalfHour(Math.max(0, endHour - startHour));
  const deltaHours = roundHalfHour(previewHours - originalShift.hours);

  const handleSubmitShift = (e: React.FormEvent) => {
    e.preventDefault();
    if (isOff) {
      onSaveShift({ startHour: null, endHour: null, note: shiftNote.trim() });
    } else {
      onSaveShift({
        startHour: roundHalfHour(startHour),
        endHour: roundHalfHour(Math.max(startHour + 0.5, endHour)),
        note: shiftNote.trim(),
      });
    }
  };

  const handleInsertTag = (tag: string) => {
    setNoteDraft((prev) => {
      const trimmed = prev.trim();
      if (!trimmed) return tag.slice(0, MAX_NOTE_LENGTH);
      if (trimmed.toLowerCase().includes(tag.toLowerCase())) return prev;
      return `${trimmed} • ${tag}`.slice(0, MAX_NOTE_LENGTH);
    });
    noteTextareaRef.current?.focus();
  };

  const handleSubmitNote = (e: React.FormEvent) => {
    e.preventDefault();
    onSaveNote(noteDraft);
  };

  const handleCopySwap = async (candidate: SwapCandidate) => {
    await copyTextToClipboard(candidate.copyMessage);
    setCopiedName(candidate.name);
    if (copyTimerRef.current !== null) {
      window.clearTimeout(copyTimerRef.current);
    }
    copyTimerRef.current = window.setTimeout(() => {
      setCopiedName(null);
      copyTimerRef.current = null;
    }, 2000);
  };

  const renderCandidateCard = (candidate: SwapCandidate, muted = false) => {
    const style = getShiftStyle(candidate.theirShift.type);
    const isCopied = copiedName === candidate.name;
    const myH = swapAnalysis.myShift.hours;
    const theirH = candidate.theirShift.hours;
    const deltaStr =
      candidate.hoursDelta === 0
        ? "±0h"
        : `${candidate.hoursDelta > 0 ? "+" : ""}${formatHours(
            candidate.hoursDelta
          )}h`;

    return (
      <div
        key={candidate.name}
        data-swap-candidate={candidate.name}
        className={`rounded-xl border p-2.5 transition-colors ${
          muted
            ? "border-slate-900/[0.06] bg-slate-900/[0.02] opacity-75 dark:border-white/[0.06] dark:bg-white/[0.02]"
            : "border-slate-900/[0.09] bg-slate-900/[0.03] dark:border-white/[0.09] dark:bg-white/[0.04]"
        }`}
      >
        <div className="flex items-start justify-between gap-2">
          <div className="min-w-0">
            <div className="flex flex-wrap items-center gap-1.5">
              <span className={`h-2 w-2 shrink-0 rounded-full ${style.dot}`} />
              <span className="truncate text-[length:var(--text-sm)] font-bold text-slate-900 dark:text-white">
                {candidate.name}
              </span>
              <span
                className={`rounded-full border px-1.5 py-0.5 text-[length:var(--text-2xs)] font-semibold tabular-nums ${style.badgeBg} ${style.badgeBorder} ${style.badgeText}`}
              >
                {candidate.theirRangeLabel}
              </span>
            </div>

            {candidate.group === "otherShift" && (
              <div className="mt-1 flex flex-wrap items-center gap-1.5 text-[length:var(--text-2xs)] tabular-nums text-slate-600 dark:text-slate-300">
                <span>
                  Twój czas:{" "}
                  <strong className="text-slate-900 dark:text-white">
                    {swapAnalysis.myRangeLabel}
                  </strong>
                </span>
                <span className="text-slate-400">↔</span>
                <span>
                  Ich czas:{" "}
                  <strong className="text-slate-900 dark:text-white">
                    {candidate.theirRangeLabel}
                  </strong>
                </span>
                <span
                  className={`rounded px-1.5 py-0.5 font-semibold ${
                    candidate.hoursDelta === 0
                      ? "bg-emerald-500/12 text-emerald-700 dark:bg-emerald-400/15 dark:text-emerald-300"
                      : "bg-sky-500/12 text-sky-700 dark:bg-cyan-400/15 dark:text-cyan-300"
                  }`}
                >
                  {formatHours(myH)}h ↔ {formatHours(theirH)}h ({deltaStr})
                </span>
              </div>
            )}

            {(candidate.prevDayLabel || candidate.nextDayLabel) && (
              <div className="mt-1 text-[length:var(--text-2xs)] tabular-nums text-slate-500 dark:text-slate-400">
                {candidate.prevDayLabel && (
                  <span>wczoraj: {candidate.prevDayLabel}</span>
                )}
                {candidate.prevDayLabel && candidate.nextDayLabel && (
                  <span className="mx-1.5 text-slate-400">•</span>
                )}
                {candidate.nextDayLabel && (
                  <span>jutro: {candidate.nextDayLabel}</span>
                )}
              </div>
            )}

            {candidate.restWarningHours !== null && (
              <div
                data-rest-warning="true"
                title={candidate.restWarningDetail ?? undefined}
                className="mt-1.5 inline-flex items-center gap-1 rounded-md border border-amber-500/35 bg-amber-500/14 px-2 py-0.5 text-[length:var(--text-2xs)] font-semibold tabular-nums text-amber-800 dark:border-amber-400/35 dark:bg-amber-400/15 dark:text-amber-300"
              >
                <AlertTriangle className="h-3 w-3 shrink-0" />
                Uwaga: przerwa {formatHours(candidate.restWarningHours)}h
              </div>
            )}
          </div>

          <button
            type="button"
            data-copy-swap={candidate.name}
            onClick={() => void handleCopySwap(candidate)}
            title={candidate.copyMessage}
            className={`inline-flex shrink-0 items-center gap-1 rounded-lg border px-2 py-1 text-[length:var(--text-2xs)] font-semibold transition-colors ${
              isCopied
                ? "border-emerald-500/40 bg-emerald-500/15 text-emerald-700 dark:border-emerald-400/40 dark:bg-emerald-400/20 dark:text-emerald-300"
                : "border-slate-900/12 bg-white/80 text-slate-700 hover:border-sky-500/40 hover:bg-sky-500/10 hover:text-sky-700 dark:border-white/12 dark:bg-white/[0.06] dark:text-slate-200 dark:hover:border-cyan-400/40 dark:hover:bg-cyan-400/15 dark:hover:text-cyan-200"
            }`}
          >
            {isCopied ? (
              <>
                <Check className="h-3 w-3" />
                Skopiowano!
              </>
            ) : (
              <>
                <Copy className="h-3 w-3" />
                Kopiuj wiadomość
              </>
            )}
          </button>
        </div>
      </div>
    );
  };

  return (
    <div
      ref={backdropRef}
      id="day-edit-modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label={`Edycja dnia ${dayEntry.date}`}
      data-target-date={dayEntry.date}
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-3 backdrop-blur-sm"
    >
      <div
        id="day-edit-modal-card"
        className="flex w-full max-w-[min(450px,94vw)] max-h-[92vh] flex-col overflow-hidden rounded-2xl border border-slate-900/12 bg-white/95 shadow-2xl backdrop-blur-2xl dark:border-white/12 dark:bg-slate-900/95"
      >
        {/* Nagłówek */}
        <div
          style={{ padding: "var(--pad-card)" }}
          className="flex shrink-0 items-center justify-between gap-2 border-b border-slate-900/[0.08] dark:border-white/[0.08]"
        >
          <div className="flex min-w-0 items-center gap-2">
            <Pencil className="h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-sky-500 dark:text-cyan-400" />
            <div className="min-w-0">
              <h2
                id="day-edit-modal-title"
                className="truncate text-[length:var(--text-sm)] font-bold text-slate-900 dark:text-white"
              >
                Edycja • {dayEntry.weekday}, {dayEntry.day} {shortMonth}{" "}
                {meta.year}
              </h2>
              <p className="truncate text-[length:var(--text-2xs)] tabular-nums text-slate-500 dark:text-slate-400">
                {selectedTrainer} • baza:{" "}
                <strong className="font-semibold text-slate-700 dark:text-slate-200">
                  {formatUniformShiftRange(
                    originalShift.startHour,
                    originalShift.endHour,
                    "WOLNE"
                  )}
                  {originalShift.hours > 0
                    ? ` (${formatHours(originalShift.hours)}h)`
                    : ""}
                </strong>
              </p>
            </div>
          </div>

          <button
            id="btn-close-day-edit-modal"
            type="button"
            onClick={onClose}
            title="Zamknij"
            className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] shrink-0 items-center justify-center rounded-lg text-slate-400 transition-colors hover:bg-slate-900/[0.06] hover:text-slate-700 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
          >
            <X className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          </button>
        </div>

        {/* 3 zakładki: Notatka (domyślna) | Godziny | Zamiana */}
        <div
          role="tablist"
          aria-label="Sekcje edycji dnia"
          className="grid shrink-0 grid-cols-3 gap-1 border-b border-slate-900/[0.08] bg-slate-900/[0.025] p-1.5 dark:border-white/[0.08] dark:bg-white/[0.025]"
        >
          <button
            id="tab-day-note"
            type="button"
            role="tab"
            aria-selected={activeTab === "note"}
            onClick={() => setActiveTab("note")}
            className={`inline-flex items-center justify-center gap-1.5 rounded-lg px-2 py-1.5 text-[length:var(--text-xs)] font-semibold transition-all ${
              activeTab === "note"
                ? "bg-white text-violet-700 shadow-xs ring-1 ring-violet-600/35 dark:bg-slate-800 dark:text-violet-300 dark:ring-violet-400/40"
                : "text-slate-600 hover:bg-slate-900/[0.05] hover:text-slate-900 dark:text-slate-300 dark:hover:bg-white/[0.06] dark:hover:text-white"
            }`}
          >
            <StickyNote className="h-3.5 w-3.5 shrink-0" />
            <span>Notatka</span>
            {existingNote && (
              <span
                id="tab-note-dot"
                className="h-1.5 w-1.5 rounded-full bg-violet-600 dark:bg-violet-400"
              />
            )}
          </button>

          <button
            id="tab-day-hours"
            type="button"
            role="tab"
            aria-selected={activeTab === "hours"}
            onClick={() => setActiveTab("hours")}
            className={`inline-flex items-center justify-center gap-1.5 rounded-lg px-2 py-1.5 text-[length:var(--text-xs)] font-semibold transition-all ${
              activeTab === "hours"
                ? "bg-white text-sky-700 shadow-xs ring-1 ring-sky-500/30 dark:bg-slate-800 dark:text-cyan-300 dark:ring-cyan-400/30"
                : "text-slate-600 hover:bg-slate-900/[0.05] hover:text-slate-900 dark:text-slate-300 dark:hover:bg-white/[0.06] dark:hover:text-white"
            }`}
          >
            <Clock className="h-3.5 w-3.5 shrink-0" />
            <span>Godziny</span>
            {existingOverride && (
              <span className="h-1.5 w-1.5 rounded-full bg-amber-500 dark:bg-amber-400" />
            )}
          </button>

          <button
            id="tab-day-swap"
            type="button"
            role="tab"
            aria-selected={activeTab === "swap"}
            onClick={() => setActiveTab("swap")}
            className={`inline-flex items-center justify-center gap-1.5 rounded-lg px-2 py-1.5 text-[length:var(--text-xs)] font-semibold transition-all ${
              activeTab === "swap"
                ? "bg-white text-sky-700 shadow-xs ring-1 ring-sky-500/30 dark:bg-slate-800 dark:text-cyan-300 dark:ring-cyan-400/30"
                : "text-slate-600 hover:bg-slate-900/[0.05] hover:text-slate-900 dark:text-slate-300 dark:hover:bg-white/[0.06] dark:hover:text-white"
            }`}
          >
            <ArrowLeftRight className="h-3.5 w-3.5 shrink-0" />
            <span>Zamiana</span>
          </button>
        </div>

        {/* ZAKŁADKA 1: GODZINY */}
        {activeTab === "hours" && (
          <form
            id="day-edit-hours-form"
            onSubmit={handleSubmitShift}
            className="flex min-h-0 flex-1 flex-col overflow-hidden"
          >
            <div
              style={{ padding: "var(--pad-card)", gap: "var(--gap-main)" }}
              className="flex min-h-0 flex-1 flex-col overflow-y-auto"
            >
              {/* Szybkie presety */}
              <div>
                <div className="mb-1 text-[length:var(--text-2xs)] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Szybkie presety
                </div>
                <div className="grid grid-cols-2 gap-1.5 min-[380px]:grid-cols-4">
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
                        className={`rounded-lg border px-1.5 py-1.5 text-[length:var(--text-2xs)] font-semibold tabular-nums transition-all ${
                          active
                            ? "border-sky-500 bg-sky-500/15 text-sky-700 dark:border-cyan-400 dark:bg-cyan-400/20 dark:text-cyan-200"
                            : "border-slate-900/10 bg-slate-900/[0.03] text-slate-700 hover:border-sky-500/40 dark:border-white/10 dark:bg-white/[0.04] dark:text-slate-200 dark:hover:border-cyan-400/40"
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
                    className="w-full rounded-lg border border-slate-900/12 bg-white px-2.5 py-1.5 text-[length:var(--text-sm)] font-semibold tabular-nums text-slate-900 outline-none focus:border-sky-500 disabled:opacity-40 dark:border-white/12 dark:bg-slate-800 dark:text-white dark:focus:border-cyan-400"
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
                    className="w-full rounded-lg border border-slate-900/12 bg-white px-2.5 py-1.5 text-[length:var(--text-sm)] font-semibold tabular-nums text-slate-900 outline-none focus:border-sky-500 disabled:opacity-40 dark:border-white/12 dark:bg-slate-800 dark:text-white dark:focus:border-cyan-400"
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
                <span className="font-medium tabular-nums text-slate-600 dark:text-slate-300">
                  {isOff
                    ? "WOLNE"
                    : formatUniformShiftRange(startHour, endHour, "WOLNE")}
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

              {/* Opcjonalny dopisek do korekty */}
              <label className="block">
                <span className="mb-1 block text-[length:var(--text-2xs)] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Powód korekty (opcjonalnie)
                </span>
                <input
                  id="input-shift-note"
                  type="text"
                  maxLength={80}
                  value={shiftNote}
                  onChange={(e) => setShiftNote(e.target.value)}
                  placeholder="np. nadgodziny, zamiana..."
                  className="w-full rounded-lg border border-slate-900/12 bg-white px-2.5 py-1.5 text-[length:var(--text-sm)] text-slate-900 placeholder:text-slate-400 outline-none focus:border-sky-500 dark:border-white/12 dark:bg-slate-800 dark:text-white dark:placeholder:text-slate-500 dark:focus:border-cyan-400"
                />
              </label>
            </div>

            <div
              style={{ padding: "var(--pad-card)" }}
              className="flex shrink-0 items-center justify-between gap-2 border-t border-slate-900/[0.08] bg-slate-900/[0.02] dark:border-white/[0.08] dark:bg-white/[0.02]"
            >
              {existingOverride ? (
                <button
                  id="btn-restore-shift"
                  type="button"
                  onClick={onRestoreShift}
                  className="inline-flex items-center gap-1 whitespace-nowrap rounded-lg border border-amber-500/30 bg-amber-500/12 px-2.5 py-1.5 text-[length:var(--text-xs)] font-semibold text-amber-700 transition-colors hover:bg-amber-500/20 dark:border-amber-400/30 dark:bg-amber-400/15 dark:text-amber-300 dark:hover:bg-amber-400/25"
                >
                  <RotateCcw className="h-3 w-3" />
                  Przywróć z grafiku
                </button>
              ) : (
                <span className="text-[length:var(--text-2xs)] text-slate-400 dark:text-slate-500">
                  {isOff ? "Dzień wolny" : buildShiftString(startHour, endHour)}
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
                  className="rounded-lg bg-sky-500 px-3.5 py-1.5 text-[length:var(--text-xs)] font-semibold text-white shadow-sm transition-colors hover:bg-sky-600 dark:bg-cyan-400 dark:text-slate-950 dark:hover:bg-cyan-300"
                >
                  Zapisz
                </button>
              </div>
            </div>
          </form>
        )}

        {/* ZAKŁADKA 2: NOTATKA */}
        {activeTab === "note" && (
          <form
            id="day-edit-note-form"
            onSubmit={handleSubmitNote}
            className="flex min-h-0 flex-1 flex-col overflow-hidden"
          >
            <div
              style={{ padding: "var(--pad-card)", gap: "var(--gap-sm)" }}
              className="flex min-h-0 flex-1 flex-col overflow-y-auto"
            >
              <div>
                <div className="mb-1 flex items-center justify-between text-[length:var(--text-2xs)] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  <span>Notatka do dnia</span>
                  <span className="font-medium normal-case tabular-nums">
                    {noteDraft.length}/{MAX_NOTE_LENGTH}
                  </span>
                </div>
                <textarea
                  ref={noteTextareaRef}
                  id="input-day-note"
                  rows={3}
                  maxLength={MAX_NOTE_LENGTH}
                  value={noteDraft}
                  onChange={(e) => setNoteDraft(e.target.value)}
                  placeholder="Np. zamiana z Marcinem, szkolenie BHP, wyjście o 15:00..."
                  className="w-full resize-none rounded-xl border border-slate-900/12 bg-white px-3 py-2 text-[length:var(--text-sm)] text-slate-900 placeholder:text-slate-400 outline-none focus:border-sky-500 dark:border-white/12 dark:bg-slate-800/90 dark:text-white dark:placeholder:text-slate-500 dark:focus:border-cyan-400"
                />
              </div>

              <div>
                <div className="mb-1 text-[length:var(--text-2xs)] font-medium text-slate-500 dark:text-slate-400">
                  Szybkie tagi:
                </div>
                <div className="flex flex-wrap gap-1.5">
                  {NOTE_QUICK_TAGS.map((tag) => (
                    <button
                      key={tag}
                      type="button"
                      data-note-tag={tag}
                      onClick={() => handleInsertTag(tag)}
                      className="rounded-full border border-slate-900/10 bg-slate-900/[0.04] px-2.5 py-1 text-[length:var(--text-2xs)] font-semibold text-slate-700 transition-colors hover:border-sky-500/40 hover:bg-sky-500/10 hover:text-sky-700 dark:border-white/10 dark:bg-white/[0.05] dark:text-slate-200 dark:hover:border-cyan-400/40 dark:hover:bg-cyan-400/15 dark:hover:text-cyan-200"
                    >
                      + {tag}
                    </button>
                  ))}
                </div>
              </div>
            </div>

            <div
              style={{ padding: "var(--pad-card)" }}
              className="flex shrink-0 items-center justify-between gap-2 border-t border-slate-900/[0.08] bg-slate-900/[0.02] dark:border-white/[0.08] dark:bg-white/[0.02]"
            >
              <div>
                {existingNote && (
                  <button
                    id="btn-delete-day-note"
                    type="button"
                    onClick={onDeleteNote}
                    className="inline-flex items-center gap-1 rounded-lg border border-rose-500/30 bg-rose-500/10 px-2.5 py-1.5 text-[length:var(--text-xs)] font-semibold text-rose-700 transition-colors hover:bg-rose-500/20 dark:border-rose-400/30 dark:bg-rose-400/15 dark:text-rose-300 dark:hover:bg-rose-400/25"
                  >
                    <Trash2 className="h-3.5 w-3.5" />
                    Usuń notatkę
                  </button>
                )}
              </div>

              <div className="flex items-center gap-1.5">
                <button
                  id="btn-cancel-day-note"
                  type="button"
                  onClick={onClose}
                  className="rounded-lg px-2.5 py-1.5 text-[length:var(--text-xs)] font-medium text-slate-600 transition-colors hover:bg-slate-900/[0.06] dark:text-slate-300 dark:hover:bg-white/[0.08]"
                >
                  Anuluj
                </button>
                <button
                  id="btn-save-day-note"
                  type="submit"
                  className="rounded-lg bg-sky-500 px-3.5 py-1.5 text-[length:var(--text-xs)] font-semibold text-white transition-colors hover:bg-sky-600 dark:bg-cyan-400 dark:text-slate-950 dark:hover:bg-cyan-300"
                >
                  Zapisz
                </button>
              </div>
            </div>
          </form>
        )}

        {/* ZAKŁADKA 3: ZAMIANA („Z kim mogę się zamienić?”) */}
        {activeTab === "swap" && (
          <div
            id="day-edit-swap-panel"
            className="flex min-h-0 flex-1 flex-col overflow-hidden"
          >
            <div
              style={{ padding: "var(--pad-card)", gap: "var(--gap-main)" }}
              className="flex min-h-0 flex-1 flex-col overflow-y-auto"
            >
              {/* Grupa 1: Mają WOLNE tego dnia */}
              <div className="space-y-1.5">
                <div className="flex items-center justify-between">
                  <h3 className="text-[length:var(--text-2xs)] font-bold uppercase tracking-wider text-emerald-700 dark:text-emerald-400">
                    1. Mają WOLNE tego dnia ({swapAnalysis.free.length})
                  </h3>
                  <span className="text-[length:var(--text-2xs)] text-slate-400 dark:text-slate-500">
                    Priorytet
                  </span>
                </div>
                {swapAnalysis.free.length > 0 ? (
                  <div className="space-y-1.5">
                    {swapAnalysis.free.map((c) => renderCandidateCard(c))}
                  </div>
                ) : (
                  <p className="rounded-lg border border-dashed border-slate-900/10 px-2.5 py-1.5 text-[length:var(--text-xs)] text-slate-500 dark:border-white/10 dark:text-slate-400">
                    Nikt ze współpracowników nie ma tego dnia wolnego.
                  </p>
                )}
              </div>

              {/* Grupa 2: Inna zmiana */}
              <div className="space-y-1.5">
                <h3 className="text-[length:var(--text-2xs)] font-bold uppercase tracking-wider text-sky-700 dark:text-cyan-400">
                  2. Inna zmiana ({swapAnalysis.otherShift.length})
                </h3>
                {swapAnalysis.otherShift.length > 0 ? (
                  <div className="space-y-1.5">
                    {swapAnalysis.otherShift.map((c) => renderCandidateCard(c))}
                  </div>
                ) : (
                  <p className="rounded-lg border border-dashed border-slate-900/10 px-2.5 py-1.5 text-[length:var(--text-xs)] text-slate-500 dark:border-white/10 dark:text-slate-400">
                    Brak osób pracujących na innej zmianie tego dnia.
                  </p>
                )}
              </div>

              {/* Grupa 3: Ta sama zmiana (zwinięta domyślnie) */}
              {swapAnalysis.sameShift.length > 0 && (
                <div className="space-y-1.5">
                  <button
                    id="btn-toggle-same-shift"
                    type="button"
                    onClick={() => setSameExpanded((prev) => !prev)}
                    className="flex w-full items-center justify-between rounded-lg px-1 py-0.5 text-[length:var(--text-2xs)] font-bold uppercase tracking-wider text-slate-500 transition-colors hover:text-slate-800 dark:text-slate-400 dark:hover:text-slate-200"
                  >
                    <span>
                      3. Ta sama zmiana ({swapAnalysis.sameShift.length})
                    </span>
                    <ChevronDown
                      className={`h-3.5 w-3.5 transition-transform duration-150 ${
                        sameExpanded ? "rotate-180" : ""
                      }`}
                    />
                  </button>
                  {sameExpanded && (
                    <div className="space-y-1.5">
                      {swapAnalysis.sameShift.map((c) =>
                        renderCandidateCard(c, true)
                      )}
                    </div>
                  )}
                </div>
              )}
            </div>

            <div
              style={{ padding: "var(--pad-tile-y) var(--pad-card-x)" }}
              className="flex shrink-0 items-center gap-1.5 border-t border-slate-900/[0.08] bg-slate-900/[0.02] text-[length:var(--text-2xs)] text-slate-500 dark:border-white/[0.08] dark:bg-white/[0.02] dark:text-slate-400"
            >
              <Info className="h-3.5 w-3.5 shrink-0 text-sky-500 dark:text-cyan-400" />
              <span>
                Podpowiedź bazuje lokalnie na wczytanym grafiku i nie wysyła
                żadnego zgłoszenia.
              </span>
            </div>
          </div>
        )}
      </div>
    </div>
  );
}
