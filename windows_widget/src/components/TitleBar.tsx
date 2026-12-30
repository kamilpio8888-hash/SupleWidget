import { useEffect, useRef, useState } from "react";
import {
  CalendarDays,
  Check,
  ChevronDown,
  Minus,
  Moon,
  PanelRightClose,
  Pin,
  PinOff,
  RotateCcw,
  Sun,
  Upload,
  X,
} from "lucide-react";
import type { ScheduleMeta, TrainerSummary } from "../types/schedule";
import { formatHours } from "../utils/schedule";
import { startWindowDrag } from "../utils/window";

interface TitleBarProps {
  inTauri: boolean;
  meta: ScheduleMeta;
  isCustomData: boolean;
  trainers: TrainerSummary[];
  selectedTrainer: string;
  onSelectTrainer: (name: string) => void;
  onUploadFile: (file: File) => void;
  onResetSchedule: () => void;
  alwaysOnTop: boolean;
  onToggleAlwaysOnTop: () => void;
  theme: "dark" | "light";
  onToggleTheme: () => void;
  expanded: boolean;
  onToggleExpanded: () => void;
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

export function TitleBar({
  inTauri,
  meta,
  isCustomData,
  trainers,
  selectedTrainer,
  onSelectTrainer,
  onUploadFile,
  onResetSchedule,
  alwaysOnTop,
  onToggleAlwaysOnTop,
  theme,
  onToggleTheme,
  expanded,
  onToggleExpanded,
  onMinimize,
  onClose,
}: TitleBarProps) {
  const [menuOpen, setMenuOpen] = useState(false);
  const dropdownRef = useRef<HTMLDivElement>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    const ownerDoc = dropdownRef.current?.ownerDocument ?? document;
    function handleOutsideClick(e: MouseEvent) {
      if (
        dropdownRef.current &&
        !dropdownRef.current.contains(e.target as Node)
      ) {
        setMenuOpen(false);
      }
    }
    function handleKeyDown(e: KeyboardEvent) {
      if (e.key === "Escape") setMenuOpen(false);
    }
    if (menuOpen) {
      ownerDoc.addEventListener("mousedown", handleOutsideClick);
      ownerDoc.addEventListener("keydown", handleKeyDown);
    }
    return () => {
      ownerDoc.removeEventListener("mousedown", handleOutsideClick);
      ownerDoc.removeEventListener("keydown", handleKeyDown);
    };
  }, [menuOpen]);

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

  const pinTitle = inTauri
    ? alwaysOnTop
      ? "Odepnij z wierzchu"
      : "Przypnij na wierzchu"
    : alwaysOnTop
    ? "Odepnij z wierzchu (zamknij okno Picture-in-Picture)"
    : "Przypnij na wierzchu (okno Picture-in-Picture)";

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
          onClick={() => setMenuOpen((prev) => !prev)}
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
            className="absolute left-0 top-full mt-1.5 w-56 max-w-[85vw] overflow-hidden rounded-xl border border-slate-900/10 bg-white/95 p-1 shadow-xl backdrop-blur-2xl dark:border-white/10 dark:bg-slate-900/95"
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

      {/* Środek: wskaźnik aktualnego miesiąca */}
      {!inTauri && (
        <div className="hidden min-w-0 items-center justify-center min-[360px]:flex">
          <span
            title={
              isCustomData
                ? `Wczytany własny plik: ${meta.sourceFile}`
                : `Domyślny grafik: ${meta.month} ${meta.year}`
            }
            className="inline-flex max-w-full items-center gap-1.5 truncate whitespace-nowrap text-[length:var(--text-xs)] font-medium text-slate-500 dark:text-slate-400"
          >
            {isCustomData && (
              <span
                className="h-1.5 w-1.5 shrink-0 rounded-full bg-emerald-500 dark:bg-emerald-400"
                title="Wczytano własny plik Excel"
              />
            )}
            <span className="truncate">
              {meta.month} {meta.year}
            </span>
          </span>
        </div>
      )}

      {/* Prawa strona: upload .xlsx, reset, pinezka (PiP / Always on Top), motyw, widok miesiąca */}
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

        {isCustomData && (
          <button
            id="btn-reset-schedule"
            type="button"
            onClick={onResetSchedule}
            title="Przywróć domyślny grafik wbudowany w plik"
            className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] items-center justify-center rounded-lg text-amber-600 transition-colors hover:bg-amber-500/12 dark:text-amber-400 dark:hover:bg-amber-400/15"
          >
            <RotateCcw className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          </button>
        )}

        <button
          id="btn-pin-top"
          type="button"
          onClick={onToggleAlwaysOnTop}
          title={pinTitle}
          aria-pressed={alwaysOnTop}
          className={`flex h-[var(--btn-sz)] w-[var(--btn-sz)] items-center justify-center rounded-lg transition-colors ${
            alwaysOnTop
              ? "bg-sky-500/15 text-sky-600 ring-1 ring-sky-500/30 dark:bg-sky-400/20 dark:text-sky-300 dark:ring-sky-400/30"
              : "text-slate-500 hover:bg-slate-900/[0.06] hover:text-slate-800 dark:text-slate-400 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
          }`}
        >
          {alwaysOnTop ? (
            <PinOff className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          ) : (
            <Pin className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          )}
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
          title={expanded ? "Zwiń widok miesiąca" : "Rozwiń pełny widok miesiąca"}
          aria-pressed={expanded}
          className={`flex h-[var(--btn-sz)] w-[var(--btn-sz)] items-center justify-center rounded-lg transition-colors ${
            expanded
              ? "bg-sky-500/15 text-sky-600 ring-1 ring-sky-500/30 dark:bg-sky-400/20 dark:text-sky-300 dark:ring-sky-400/30"
              : "text-slate-500 hover:bg-slate-900/[0.06] hover:text-slate-800 dark:text-slate-400 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
          }`}
        >
          {expanded ? (
            <PanelRightClose className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          ) : (
            <CalendarDays className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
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
