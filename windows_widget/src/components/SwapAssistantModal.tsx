import { useEffect, useMemo, useRef, useState } from "react";
import {
  AlertTriangle,
  ArrowLeftRight,
  Check,
  ChevronDown,
  Copy,
  Info,
  X,
} from "lucide-react";
import type { DayEntry, OverridesMap, ScheduleMeta } from "../types/schedule";
import {
  formatHours,
  getShiftStyle,
  getShortMonthName,
} from "../utils/schedule";
import {
  analyzeSwapCandidates,
  type SwapCandidate,
} from "../utils/staffing";

interface SwapAssistantModalProps {
  meta: ScheduleMeta;
  dayEntry: DayEntry;
  prevDay: DayEntry | null;
  nextDay: DayEntry | null;
  selectedTrainer: string;
  trainerNames: string[];
  overrides: OverridesMap;
  onClose: () => void;
}

async function copyTextToClipboard(text: string): Promise<boolean> {
  try {
    if (navigator.clipboard && typeof navigator.clipboard.writeText === "function") {
      await navigator.clipboard.writeText(text);
      return true;
    }
  } catch {
    // fallback poniżej (częsty w trybie file://)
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

export function SwapAssistantModal({
  meta,
  dayEntry,
  prevDay,
  nextDay,
  selectedTrainer,
  trainerNames,
  overrides,
  onClose,
}: SwapAssistantModalProps) {
  const [sameExpanded, setSameExpanded] = useState(false);
  const [copiedName, setCopiedName] = useState<string | null>(null);
  const backdropRef = useRef<HTMLDivElement>(null);
  const copyTimerRef = useRef<number | null>(null);
  const shortMonth = getShortMonthName(meta.monthNumber);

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
    return () => {
      if (copyTimerRef.current !== null) {
        window.clearTimeout(copyTimerRef.current);
      }
    };
  }, []);

  const analysis = useMemo(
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

  const handleCopy = async (candidate: SwapCandidate) => {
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
    const myH = analysis.myShift.hours;
    const theirH = candidate.theirShift.hours;
    const deltaStr =
      candidate.hoursDelta === 0
        ? "±0h"
        : `${candidate.hoursDelta > 0 ? "+" : ""}${formatHours(candidate.hoursDelta)}h`;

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

            {/* Porównanie godzin dla grupy "Inna zmiana" */}
            {candidate.group === "otherShift" && (
              <div className="mt-1 flex flex-wrap items-center gap-1.5 text-[length:var(--text-2xs)] tabular-nums text-slate-600 dark:text-slate-300">
                <span>
                  Twój czas: <strong className="text-slate-900 dark:text-white">{analysis.myRangeLabel}</strong>
                </span>
                <span className="text-slate-400">↔</span>
                <span>
                  Ich czas: <strong className="text-slate-900 dark:text-white">{candidate.theirRangeLabel}</strong>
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

            {/* Kontekst sąsiednich dni */}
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

            {/* Ostrzeżenie o przerwie < 11h */}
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
            onClick={() => void handleCopy(candidate)}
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
      id="swap-modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Z kim mogę się zamienić?"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-3 backdrop-blur-sm"
    >
      <div
        id="swap-modal-card"
        className="flex w-full max-w-[min(460px,94vw)] max-h-[90vh] flex-col overflow-hidden rounded-2xl border border-slate-900/12 bg-white/95 shadow-2xl backdrop-blur-2xl dark:border-white/12 dark:bg-slate-900/95"
      >
        {/* Nagłówek */}
        <div
          style={{ padding: "var(--pad-card)" }}
          className="flex shrink-0 items-center justify-between gap-2 border-b border-slate-900/[0.08] dark:border-white/[0.08]"
        >
          <div className="flex min-w-0 items-center gap-2">
            <ArrowLeftRight className="h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-sky-500 dark:text-cyan-400" />
            <div className="min-w-0">
              <h2 className="truncate text-[length:var(--text-sm)] font-bold text-slate-900 dark:text-white">
                Z kim mogę się zamienić?
              </h2>
              <p className="truncate text-[length:var(--text-2xs)] tabular-nums text-slate-500 dark:text-slate-400">
                {dayEntry.weekday}, {dayEntry.day} {shortMonth} {meta.year} • Twój grafik:{" "}
                <strong className="text-slate-800 dark:text-slate-100">
                  {analysis.myRangeLabel}
                  {analysis.myShift.hours > 0
                    ? ` (${formatHours(analysis.myShift.hours)}h)`
                    : ""}
                </strong>
              </p>
            </div>
          </div>
          <button
            id="btn-close-swap-modal"
            type="button"
            onClick={onClose}
            title="Zamknij (Esc)"
            className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] shrink-0 items-center justify-center rounded-lg text-slate-400 transition-colors hover:bg-slate-900/[0.06] hover:text-slate-700 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
          >
            <X className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          </button>
        </div>

        {/* Lista grup kandydatów */}
        <div
          style={{ padding: "var(--pad-card)", gap: "var(--gap-main)" }}
          className="flex min-h-0 flex-1 flex-col overflow-y-auto"
        >
          {/* Grupa 1: Mają WOLNE tego dnia */}
          <div className="space-y-1.5">
            <div className="flex items-center justify-between">
              <h3 className="text-[length:var(--text-2xs)] font-bold uppercase tracking-wider text-emerald-700 dark:text-emerald-400">
                1. Mają WOLNE tego dnia ({analysis.free.length})
              </h3>
              <span className="text-[length:var(--text-2xs)] text-slate-400 dark:text-slate-500">
                Priorytet
              </span>
            </div>
            {analysis.free.length > 0 ? (
              <div className="space-y-1.5">
                {analysis.free.map((c) => renderCandidateCard(c))}
              </div>
            ) : (
              <p className="rounded-lg border border-dashed border-slate-900/10 px-2.5 py-1.5 text-[length:var(--text-xs)] text-slate-500 dark:border-white/10 dark:text-slate-400">
                Nikt ze współpracowników nie ma dziś wolnego.
              </p>
            )}
          </div>

          {/* Grupa 2: Inna zmiana */}
          <div className="space-y-1.5">
            <h3 className="text-[length:var(--text-2xs)] font-bold uppercase tracking-wider text-sky-700 dark:text-cyan-400">
              2. Inna zmiana ({analysis.otherShift.length})
            </h3>
            {analysis.otherShift.length > 0 ? (
              <div className="space-y-1.5">
                {analysis.otherShift.map((c) => renderCandidateCard(c))}
              </div>
            ) : (
              <p className="rounded-lg border border-dashed border-slate-900/10 px-2.5 py-1.5 text-[length:var(--text-xs)] text-slate-500 dark:border-white/10 dark:text-slate-400">
                Brak osób pracujących na innej zmianie tego dnia.
              </p>
            )}
          </div>

          {/* Grupa 3: Ta sama zmiana (domyślnie zwinięta) */}
          {analysis.sameShift.length > 0 && (
            <div className="space-y-1.5">
              <button
                id="btn-toggle-same-shift"
                type="button"
                onClick={() => setSameExpanded((prev) => !prev)}
                className="flex w-full items-center justify-between rounded-lg px-1 py-0.5 text-[length:var(--text-2xs)] font-bold uppercase tracking-wider text-slate-500 transition-colors hover:text-slate-800 dark:text-slate-400 dark:hover:text-slate-200"
              >
                <span>
                  3. Ta sama zmiana ({analysis.sameShift.length})
                </span>
                <ChevronDown
                  className={`h-3.5 w-3.5 transition-transform duration-150 ${
                    sameExpanded ? "rotate-180" : ""
                  }`}
                />
              </button>
              {sameExpanded && (
                <div className="space-y-1.5">
                  {analysis.sameShift.map((c) => renderCandidateCard(c, true))}
                </div>
              )}
            </div>
          )}
        </div>

        {/* Stopka z informacją o lokalnym działaniu */}
        <div
          style={{ padding: "var(--pad-tile-y) var(--pad-card-x)" }}
          className="flex shrink-0 items-center gap-1.5 border-t border-slate-900/[0.08] bg-slate-900/[0.02] text-[length:var(--text-2xs)] text-slate-500 dark:border-white/[0.08] dark:bg-white/[0.02] dark:text-slate-400"
        >
          <Info className="h-3.5 w-3.5 shrink-0 text-sky-500 dark:text-cyan-400" />
          <span>
            Podpowiedź bazuje lokalnie na wczytanym grafiku i nie wysyła żadnego zgłoszenia.
          </span>
        </div>
      </div>
    </div>
  );
}
