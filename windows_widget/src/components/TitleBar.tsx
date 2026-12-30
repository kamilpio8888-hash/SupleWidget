import { useEffect, useRef, useState } from "react";
import {
  CalendarDays,
  Check,
  ChevronDown,
  ChevronLeft,
  ChevronRight,
  Maximize2,
  Minimize2,
  Minus,
  Moon,
  PanelRightClose,
  Sun,
  Trash2,
  Upload,
  X,
} from "lucide-react";
import type { ScheduleMeta, TrainerSummary } from "../types/schedule";
import type { ArchiveSource } from "../utils/archive";
import { formatPLN } from "../utils/salary";
import { formatHours } from "../utils/schedule";
import { startWindowDrag } from "../utils/window";

export interface ArchiveMonthSummary {
  monthKey: string;
  label: string;
  fileName: string;
  source: ArchiveSource;
  effectiveHours: number;
  estimatedPay: number;
  hasSalaryConfigured: boolean;
}

interface TitleBarProps {
  inTauri: boolean;
  meta: ScheduleMeta;
  activeMonthKey: string;
  archiveSummaries: ArchiveMonthSummary[];
  archiveTotalHours: number;
  archiveTotalPay: number;
  archiveHasAnySalary: boolean;
  salaryHidden: boolean;
  isCustomData: boolean;
  importedFileName?: string | null;
  importedAtLabel?: string | null;
  trainers: TrainerSummary[];
  selectedTrainer: string;
  onSelectTrainer: (name: string) => void;
  onSelectMonthKey: (monthKey: string) => void;
  onDeleteMonthKey: (monthKey: string) => void;
  onUploadFile: (file: File) => void;
  theme: "dark" | "light";
  onToggleTheme: () => void;
  expanded: boolean;
  onToggleExpanded: () => void;
  miniMode: boolean;
  onToggleMiniMode: () => void;
  onMinimize: () => void;
  onClose: () => void;
}

function getInitials(name: string): string {
  return name
    .split(" ")
    .filter(Boolean)
    .slice(0, 2)
    .map((p) => p[0]?.toUpperCase() ?? "")
    .join("");
}

function formatPLNNumberOnly(amount: number): string {
  return formatPLN(amount).replace(/\u00A0zł$/, "");
}

export function TitleBar({
  inTauri,
  meta,
  activeMonthKey,
  archiveSummaries,
  archiveTotalHours,
  archiveTotalPay,
  archiveHasAnySalary,
  salaryHidden,
  isCustomData,
  importedFileName,
  importedAtLabel,
  trainers,
  selectedTrainer,
  onSelectTrainer,
  onSelectMonthKey,
  onDeleteMonthKey,
  onUploadFile,
  theme,
  onToggleTheme,
  expanded,
  onToggleExpanded,
  miniMode,
  onToggleMiniMode,
  onMinimize,
  onClose,
}: TitleBarProps) {
  const [menuOpen, setMenuOpen] = useState(false);
  const [archiveOpen, setArchiveOpen] = useState(false);
  const [confirmDeleteKey, setConfirmDeleteKey] = useState<string | null>(null);
  const dropdownRef = useRef<HTMLDivElement>(null);
  const archiveRef = useRef<HTMLDivElement>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    const ownerDoc = dropdownRef.current?.ownerDocument ?? document;
    function handleOutsideClick(e: MouseEvent) {
      if (
        menuOpen &&
        dropdownRef.current &&
        !dropdownRef.current.contains(e.target as Node)
      ) {
        setMenuOpen(false);
      }
      if (
        archiveOpen &&
        archiveRef.current &&
        !archiveRef.current.contains(e.target as Node)
      ) {
        setArchiveOpen(false);
        setConfirmDeleteKey(null);
      }
    }
    function handleKeyDown(e: KeyboardEvent) {
      if (e.key === "Escape") {
        setMenuOpen(false);
        setArchiveOpen(false);
        setConfirmDeleteKey(null);
      }
    }
    if (menuOpen || archiveOpen) {
      ownerDoc.addEventListener("mousedown", handleOutsideClick);
      ownerDoc.addEventListener("keydown", handleKeyDown);
    }
    return () => {
      ownerDoc.removeEventListener("mousedown", handleOutsideClick);
      ownerDoc.removeEventListener("keydown", handleKeyDown);
    };
  }, [menuOpen, archiveOpen]);

  const handleDragMouseDown = (e: React.MouseEvent<HTMLDivElement>) => {
    if (!inTauri || e.button !== 0) return;
    const target = e.target as HTMLElement;
    if (target.closest("button, input, [data-no-drag='true']")) return;
    void startWindowDrag();
  };

  const handleFileChange = (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (file) {
      onUploadFile(file);
    }
    e.target.value = "";
  };

  const hasMultipleMonths = archiveSummaries.length > 1;
  const activeMonthIdx = archiveSummaries.findIndex(
    (m) => m.monthKey === activeMonthKey
  );
  const prevMonthKey =
    activeMonthIdx > 0 ? archiveSummaries[activeMonthIdx - 1].monthKey : null;
  const nextMonthKey =
    activeMonthIdx >= 0 && activeMonthIdx < archiveSummaries.length - 1
      ? archiveSummaries[activeMonthIdx + 1].monthKey
      : null;

  return (
    <header
      data-tauri-drag-region={inTauri ? "" : undefined}
      onMouseDown={inTauri ? handleDragMouseDown : undefined}
      className="relative z-30 flex h-[var(--header-h)] w-full shrink-0 items-center justify-between gap-[var(--gap-sm)] border-b border-slate-900/[0.07] px-[var(--pad-card-x)] dark:border-white/[0.07]"
    >
      {/* Ukryty input dla wyboru pliku .xlsx */}
      <input
        ref={fileInputRef}
        id="xlsx-file-input"
        type="file"
        accept=".xlsx,.xls"
        onChange={handleFileChange}
        className="hidden"
      />

      {/* Lewa strona: wybór osoby */}
      <div
        ref={dropdownRef}
        data-no-drag="true"
        className="relative flex min-w-0 items-center"
      >
        <button
          id="trainer-selector-btn"
          type="button"
          onClick={() => {
            setArchiveOpen(false);
            setConfirmDeleteKey(null);
            setMenuOpen((prev) => !prev);
          }}
          className="group flex min-w-0 items-center gap-1.5 rounded-lg px-1 py-0.5 text-left transition-colors hover:bg-slate-900/[0.06] dark:hover:bg-white/[0.08]"
          title="Wybierz trenera"
        >
          <span className="flex h-[clamp(18px,2.8vmin,22px)] w-[clamp(18px,2.8vmin,22px)] shrink-0 items-center justify-center rounded-md bg-sky-500/15 text-[length:var(--text-2xs)] font-semibold text-sky-700 ring-1 ring-sky-500/25 dark:bg-sky-400/15 dark:text-sky-300 dark:ring-sky-400/25">
            {getInitials(selectedTrainer)}
          </span>
          <span className="truncate whitespace-nowrap text-[length:var(--text-sm)] font-semibold tracking-tight text-slate-800 dark:text-slate-100">
            {selectedTrainer}
          </span>
          <ChevronDown
            className={`h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-slate-500 transition-transform duration-150 dark:text-slate-400 ${
              menuOpen ? "rotate-180" : ""
            }`}
          />
        </button>

        {menuOpen && (
          <div
            role="listbox"
            aria-label="Wybór trenera"
            className="absolute left-0 top-full z-40 mt-1.5 w-56 max-w-[85vw] overflow-hidden rounded-xl border border-slate-900/10 bg-white/95 p-1 shadow-xl backdrop-blur-2xl dark:border-white/10 dark:bg-slate-900/95"
          >
            <div className="px-2 py-1 text-[length:var(--text-2xs)] font-semibold uppercase tracking-wider text-slate-400 dark:text-slate-500">
              Trenerzy • {meta.month} {meta.year}
            </div>
            {trainers.map((t) => {
              const active = t.name === selectedTrainer;
              return (
                <button
                  key={t.id}
                  type="button"
                  role="option"
                  aria-selected={active}
                  onClick={() => {
                    onSelectTrainer(t.name);
                    setMenuOpen(false);
                  }}
                  className={`flex w-full items-center justify-between rounded-lg px-2 py-1.5 text-left text-[length:var(--text-sm)] transition-colors ${
                    active
                      ? "bg-sky-500/12 font-semibold text-sky-700 dark:bg-sky-400/15 dark:text-sky-300"
                      : "text-slate-700 hover:bg-slate-900/[0.05] dark:text-slate-200 dark:hover:bg-white/[0.06]"
                  }`}
                >
                  <span className="flex min-w-0 items-center gap-2">
                    <span
                      className={`flex h-5 w-5 shrink-0 items-center justify-center rounded-md text-[10px] font-semibold ${
                        active
                          ? "bg-sky-500 text-white dark:bg-sky-400 dark:text-slate-950"
                          : "bg-slate-900/[0.06] text-slate-600 dark:bg-white/[0.08] dark:text-slate-300"
                      }`}
                    >
                      {getInitials(t.name)}
                    </span>
                    <span className="truncate">{t.name}</span>
                  </span>
                  <span className="ml-2 flex shrink-0 items-center gap-1.5 text-[length:var(--text-2xs)] text-slate-400 dark:text-slate-500">
                    <span>{formatHours(t.totalHours)}h</span>
                    {active && <Check className="h-3.5 w-3.5 text-sky-500" />}
                  </span>
                </button>
              );
            })}
          </div>
        )}
      </div>

      {/* Środek: klikalny selektor archiwum miesięcy + dyskretne strzałki przy > 1 miesiącu */}
      <div
        ref={archiveRef}
        data-no-drag="true"
        className="relative flex min-w-0 items-center justify-center gap-0.5"
      >
        {hasMultipleMonths && (
          <button
            id="btn-prev-archive-month"
            type="button"
            disabled={!prevMonthKey}
            onClick={() => prevMonthKey && onSelectMonthKey(prevMonthKey)}
            title="Poprzedni miesiąc z archiwum"
            className="hidden h-5 w-5 shrink-0 items-center justify-center rounded-md text-slate-500 transition-colors hover:bg-slate-900/[0.06] hover:text-slate-800 disabled:cursor-not-allowed disabled:opacity-30 min-[340px]:flex dark:text-slate-400 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
          >
            <ChevronLeft className="h-3.5 w-3.5" />
          </button>
        )}

        <button
          id="header-month-indicator"
          type="button"
          onClick={() => {
            setMenuOpen(false);
            setConfirmDeleteKey(null);
            setArchiveOpen((prev) => !prev);
          }}
          aria-expanded={archiveOpen}
          title={
            isCustomData
              ? `Archiwum miesięcy • Wczytano: ${importedFileName || meta.sourceFile}${
                  importedAtLabel ? ` (${importedAtLabel})` : ""
                }`
              : `Archiwum miesięcy • ${meta.month} ${meta.year}`
          }
          className={`inline-flex max-w-full items-center gap-1 rounded-lg px-1.5 py-0.5 text-[length:var(--text-xs)] font-medium transition-colors ${
            archiveOpen
              ? "bg-sky-500/14 text-sky-700 dark:bg-cyan-400/18 dark:text-cyan-200"
              : "text-slate-600 hover:bg-slate-900/[0.06] hover:text-slate-900 dark:text-slate-300 dark:hover:bg-white/[0.08] dark:hover:text-white"
          }`}
        >
          {isCustomData && (
            <span
              className="h-1.5 w-1.5 shrink-0 rounded-full bg-emerald-500 dark:bg-emerald-400"
              title="Wczytano plik Excel"
            />
          )}
          <span className="truncate whitespace-nowrap">
            {meta.month} {meta.year}
          </span>
          <ChevronDown
            className={`h-3 w-3 shrink-0 opacity-70 transition-transform duration-150 ${
              archiveOpen ? "rotate-180" : ""
            }`}
          />
        </button>

        {hasMultipleMonths && (
          <button
            id="btn-next-archive-month"
            type="button"
            disabled={!nextMonthKey}
            onClick={() => nextMonthKey && onSelectMonthKey(nextMonthKey)}
            title="Następny miesiąc z archiwum"
            className="hidden h-5 w-5 shrink-0 items-center justify-center rounded-md text-slate-500 transition-colors hover:bg-slate-900/[0.06] hover:text-slate-800 disabled:cursor-not-allowed disabled:opacity-30 min-[340px]:flex dark:text-slate-400 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
          >
            <ChevronRight className="h-3.5 w-3.5" />
          </button>
        )}

        {/* Oszklony popover archiwum miesięcy */}
        {archiveOpen && (
          <div
            id="month-archive-popover"
            role="dialog"
            aria-label="Archiwum miesięcy"
            className="absolute left-1/2 top-full z-40 mt-1.5 w-[min(290px,90vw)] -translate-x-1/2 overflow-hidden rounded-xl border border-slate-900/12 bg-white/95 shadow-2xl backdrop-blur-2xl dark:border-white/12 dark:bg-slate-900/95"
          >
            <div className="flex items-center justify-between border-b border-slate-900/[0.07] px-3 py-1.5 text-[length:var(--text-2xs)] font-semibold uppercase tracking-wider text-slate-500 dark:border-white/[0.08] dark:text-slate-400">
              <span>Archiwum miesięcy ({archiveSummaries.length})</span>
              <span className="font-medium normal-case text-slate-400 dark:text-slate-500">
                {selectedTrainer.split(" ")[0]}
              </span>
            </div>

            <div className="max-h-56 space-y-0.5 overflow-y-auto p-1.5">
              {archiveSummaries.map((item) => {
                const isActive = item.monthKey === activeMonthKey;
                const isConfirming = confirmDeleteKey === item.monthKey;
                return (
                  <div
                    key={item.monthKey}
                    data-archive-month={item.monthKey}
                    className={`flex items-center justify-between gap-1.5 rounded-lg px-2 py-1.5 transition-colors ${
                      isActive
                        ? "bg-sky-500/14 text-sky-800 dark:bg-cyan-400/16 dark:text-cyan-200"
                        : "text-slate-700 hover:bg-slate-900/[0.05] dark:text-slate-200 dark:hover:bg-white/[0.06]"
                    }`}
                  >
                    <button
                      type="button"
                      onClick={() => {
                        onSelectMonthKey(item.monthKey);
                        setArchiveOpen(false);
                        setConfirmDeleteKey(null);
                      }}
                      className="flex min-w-0 flex-1 items-center justify-between gap-2 text-left"
                    >
                      <span className="flex min-w-0 items-center gap-1.5">
                        <span
                          className={`h-1.5 w-1.5 shrink-0 rounded-full ${
                            item.source === "excel"
                              ? "bg-emerald-500 dark:bg-emerald-400"
                              : "bg-sky-500/70 dark:bg-cyan-400/70"
                          }`}
                        />
                        <span className="truncate text-[length:var(--text-xs)] font-semibold">
                          {item.label}
                        </span>
                        {isActive && (
                          <Check className="h-3.5 w-3.5 shrink-0 text-sky-600 dark:text-cyan-300" />
                        )}
                      </span>

                      <span className="shrink-0 whitespace-nowrap text-[length:var(--text-2xs)] font-semibold tabular-nums text-slate-500 dark:text-slate-400">
                        {formatHours(item.effectiveHours)}h
                      </span>
                    </button>

                    {isConfirming ? (
                      <div className="flex shrink-0 items-center gap-1">
                        <button
                          type="button"
                          data-confirm-delete-month={item.monthKey}
                          onClick={() => {
                            onDeleteMonthKey(item.monthKey);
                            setConfirmDeleteKey(null);
                          }}
                          className="rounded bg-rose-500 px-1.5 py-0.5 text-[10px] font-bold text-white transition-colors hover:bg-rose-600"
                        >
                          Usuń
                        </button>
                        <button
                          type="button"
                          onClick={() => setConfirmDeleteKey(null)}
                          className="rounded bg-slate-900/10 px-1.5 py-0.5 text-[10px] font-semibold text-slate-600 hover:bg-slate-900/15 dark:bg-white/10 dark:text-slate-300"
                        >
                          Nie
                        </button>
                      </div>
                    ) : (
                      <button
                        type="button"
                        data-delete-month={item.monthKey}
                        disabled={!hasMultipleMonths}
                        onClick={() => setConfirmDeleteKey(item.monthKey)}
                        title={
                          hasMultipleMonths
                            ? `Usuń ${item.label} z archiwum`
                            : "Nie można usunąć ostatniego miesiąca w archiwum"
                        }
                        className="flex h-5 w-5 shrink-0 items-center justify-center rounded-md text-slate-400 transition-colors hover:bg-rose-500/15 hover:text-rose-600 disabled:cursor-not-allowed disabled:opacity-25 dark:text-slate-500 dark:hover:bg-rose-400/15 dark:hover:text-rose-300"
                      >
                        <Trash2 className="h-3 w-3" />
                      </button>
                    )}
                  </div>
                );
              })}
            </div>

            {/* Zbiorcze podsumowanie wszystkich zarchiwizowanych miesięcy */}
            <div
              id="archive-aggregate-summary"
              className="flex items-center justify-between gap-2 border-t border-slate-900/[0.08] bg-slate-900/[0.03] px-3 py-2 text-[length:var(--text-2xs)] dark:border-white/[0.08] dark:bg-white/[0.03]"
            >
              <div className="min-w-0">
                <div className="text-slate-500 dark:text-slate-400">
                  Łącznie ({archiveSummaries.length}{" "}
                  {archiveSummaries.length === 1 ? "mies." : "mies."})
                </div>
                <div className="font-bold tabular-nums text-slate-900 dark:text-white">
                  {formatHours(archiveTotalHours)} h
                </div>
              </div>

              <div className="text-right">
                <div className="text-slate-500 dark:text-slate-400">
                  Szac. suma
                </div>
                {archiveHasAnySalary ? (
                  <div
                    id="archive-total-pay"
                    className="inline-flex items-baseline gap-1 font-bold tabular-nums text-slate-900 dark:text-white"
                  >
                    <span
                      style={{
                        filter: salaryHidden ? "blur(7px)" : "blur(0px)",
                        transition: "filter 180ms ease",
                      }}
                      className={salaryHidden ? "select-none" : undefined}
                    >
                      {salaryHidden
                        ? "12 840"
                        : formatPLNNumberOnly(archiveTotalPay)}
                    </span>
                    <span>zł</span>
                  </div>
                ) : (
                  <div className="font-medium text-slate-400 dark:text-slate-500">
                    —
                  </div>
                )}
              </div>
            </div>
          </div>
        )}
      </div>

      {/* Prawa strona: 3 dotychczasowe ikony + przełącznik Mini-trybu (bez pinezki) */}
      <div data-no-drag="true" className="flex shrink-0 items-center gap-0.5">
        <button
          id="btn-upload-xlsx"
          type="button"
          onClick={() => fileInputRef.current?.click()}
          title="Wczytaj grafik z pliku Excel (.xlsx) lub upuść plik na okno"
          className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] items-center justify-center rounded-lg text-slate-500 transition-colors hover:bg-slate-900/[0.06] hover:text-sky-600 dark:text-slate-400 dark:hover:bg-white/[0.08] dark:hover:text-sky-300"
        >
          <Upload className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
        </button>

        <button
          id="btn-toggle-theme"
          type="button"
          onClick={onToggleTheme}
          title={
            theme === "dark"
              ? "Przełącz na motyw jasny"
              : "Przełącz na motyw ciemny"
          }
          className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] items-center justify-center rounded-lg text-slate-500 transition-colors hover:bg-slate-900/[0.06] hover:text-slate-800 dark:text-slate-400 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
        >
          {theme === "dark" ? (
            <Sun className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          ) : (
            <Moon className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          )}
        </button>

        <button
          id="btn-toggle-month"
          type="button"
          onClick={onToggleExpanded}
          title={
            expanded
              ? "Zwiń widok miesiąca (M)"
              : "Rozwiń pełny widok miesiąca (M)"
          }
          aria-pressed={expanded}
          className={`flex h-[var(--btn-sz)] w-[var(--btn-sz)] items-center justify-center rounded-lg transition-colors ${
            expanded && !miniMode
              ? "bg-sky-500/15 text-sky-600 ring-1 ring-sky-500/30 dark:bg-sky-400/20 dark:text-sky-300 dark:ring-sky-400/30"
              : "text-slate-500 hover:bg-slate-900/[0.06] hover:text-slate-800 dark:text-slate-400 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
          }`}
        >
          {expanded && !miniMode ? (
            <PanelRightClose className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          ) : (
            <CalendarDays className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          )}
        </button>

        <button
          id="btn-toggle-mini-mode"
          type="button"
          onClick={onToggleMiniMode}
          title={
            miniMode
              ? "Rozwiń z Mini-trybu (W / Esc)"
              : "Zwiń do Mini-trybu (W)"
          }
          aria-pressed={miniMode}
          className={`flex h-[var(--btn-sz)] w-[var(--btn-sz)] items-center justify-center rounded-lg transition-colors ${
            miniMode
              ? "bg-sky-500/15 text-sky-600 ring-1 ring-sky-500/30 dark:bg-cyan-400/20 dark:text-cyan-300 dark:ring-cyan-400/30"
              : "text-slate-500 hover:bg-slate-900/[0.06] hover:text-slate-800 dark:text-slate-400 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
          }`}
        >
          {miniMode ? (
            <Maximize2 className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          ) : (
            <Minimize2 className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          )}
        </button>

        {inTauri && (
          <>
            <span className="mx-0.5 h-3.5 w-px bg-slate-900/10 dark:bg-white/10" />

            <button
              id="btn-minimize"
              type="button"
              onClick={onMinimize}
              title="Minimalizuj"
              className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] items-center justify-center rounded-lg text-slate-500 transition-colors hover:bg-slate-900/[0.06] hover:text-slate-800 dark:text-slate-400 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
            >
              <Minus className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
            </button>

            <button
              id="btn-close"
              type="button"
              onClick={onClose}
              title="Zamknij"
              className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] items-center justify-center rounded-lg text-slate-500 transition-colors hover:bg-rose-500 hover:text-white dark:text-slate-400 dark:hover:bg-rose-500 dark:hover:text-white"
            >
              <X className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
            </button>
          </>
        )}
      </div>
    </header>
  );
}
