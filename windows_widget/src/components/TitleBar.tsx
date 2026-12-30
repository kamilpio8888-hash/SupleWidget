import { useEffect, useRef, useState } from "react";
import {
  CalendarDays,
  Check,
  ChevronDown,
  Minus,
  Moon,
  PanelRightClose,
  Pin,
  Sun,
  X,
} from "lucide-react";
import type { TrainerSummary } from "../types/schedule";
import { getInitials } from "../utils/schedule";
import { startWindowDrag } from "../utils/window";

interface TitleBarProps {
  inTauri: boolean;
  trainers: TrainerSummary[];
  selectedTrainer: string;
  onSelectTrainer: (name: string) => void;
  alwaysOnTop: boolean;
  onToggleAlwaysOnTop: () => void;
  theme: "dark" | "light";
  onToggleTheme: () => void;
  expanded: boolean;
  onToggleExpanded: () => void;
  onMinimize: () => void;
  onClose: () => void;
}

export function TitleBar({
  inTauri,
  trainers,
  selectedTrainer,
  onSelectTrainer,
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

  useEffect(() => {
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
      document.addEventListener("mousedown", handleOutsideClick);
      document.addEventListener("keydown", handleKeyDown);
    }
    return () => {
      document.removeEventListener("mousedown", handleOutsideClick);
      document.removeEventListener("keydown", handleKeyDown);
    };
  }, [menuOpen]);

  const handleDragMouseDown = (e: React.MouseEvent<HTMLDivElement>) => {
    if (!inTauri || e.button !== 0) return;
    const target = e.target as HTMLElement;
    if (target.closest("button, [data-no-drag='true']")) return;
    void startWindowDrag();
  };

  return (
    <header
      data-tauri-drag-region={inTauri ? "" : undefined}
      onMouseDown={inTauri ? handleDragMouseDown : undefined}
      className="relative z-30 flex h-10 shrink-0 items-center justify-between border-b border-slate-900/[0.07] px-2.5 dark:border-white/[0.07]"
    >
      {/* Lewa strona: wybór osoby */}
      <div
        ref={dropdownRef}
        data-no-drag="true"
        className="relative flex items-center"
      >
        <button
          id="trainer-selector-btn"
          type="button"
          onClick={() => setMenuOpen((prev) => !prev)}
          className="group flex items-center gap-1.5 rounded-lg px-1.5 py-1 text-left transition-colors hover:bg-slate-900/[0.06] dark:hover:bg-white/[0.08]"
          title="Wybierz trenera"
        >
          <span className="flex h-5 w-5 shrink-0 items-center justify-center rounded-md bg-sky-500/15 text-[10px] font-semibold text-sky-700 ring-1 ring-sky-500/25 dark:bg-sky-400/15 dark:text-sky-300 dark:ring-sky-400/25">
            {getInitials(selectedTrainer)}
          </span>
          <span className="max-w-[140px] truncate text-[12px] font-semibold tracking-tight text-slate-800 dark:text-slate-100">
            {selectedTrainer}
          </span>
          <ChevronDown
            className={`h-3.5 w-3.5 text-slate-500 transition-transform duration-150 dark:text-slate-400 ${
              menuOpen ? "rotate-180" : ""
            }`}
          />
        </button>

        {menuOpen && (
          <div
            role="listbox"
            aria-label="Wybór trenera"
            className="absolute left-0 top-full mt-1.5 w-56 overflow-hidden rounded-xl border border-slate-900/10 bg-white/95 p-1 shadow-xl backdrop-blur-2xl dark:border-white/10 dark:bg-slate-900/95"
          >
            <div className="px-2 py-1 text-[10px] font-semibold uppercase tracking-wider text-slate-400 dark:text-slate-500">
              Trenerzy • Styczeń 2027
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
                  className={`flex w-full items-center justify-between rounded-lg px-2 py-1.5 text-left text-xs transition-colors ${
                    active
                      ? "bg-sky-500/12 font-semibold text-sky-700 dark:bg-sky-400/15 dark:text-sky-300"
                      : "text-slate-700 hover:bg-slate-900/[0.05] dark:text-slate-200 dark:hover:bg-white/[0.06]"
                  }`}
                >
                  <span className="flex items-center gap-2 truncate">
                    <span
                      className={`flex h-5 w-5 shrink-0 items-center justify-center rounded-md text-[10px] font-semibold ${
                        active
                          ? "bg-sky-500 text-white dark:bg-sky-400 dark:text-slate-950"
                          : "bg-slate-200/80 text-slate-600 dark:bg-white/10 dark:text-slate-300"
                      }`}
                    >
                      {getInitials(t.name)}
                    </span>
                    <span className="truncate">{t.name}</span>
                  </span>
                  <span className="ml-2 flex items-center gap-1.5 text-[11px] tabular-nums text-slate-500 dark:text-slate-400">
                    {t.totalHours}h
                    {active && <Check className="h-3.5 w-3.5 text-sky-500 dark:text-sky-400" />}
                  </span>
                </button>
              );
            })}
          </div>
        )}
      </div>

      {/* Środek: uchwyt przeciągania (tylko w natywnym oknie Tauri) */}
      {inTauri ? (
        <div
          data-tauri-drag-region
          className="flex flex-1 cursor-grab items-center justify-center self-stretch active:cursor-grabbing"
          title="Przeciągnij okno"
        >
          <span className="h-1 w-7 rounded-full bg-slate-900/10 dark:bg-white/10" />
        </div>
      ) : (
        <div className="flex flex-1 items-center justify-center">
          <span className="text-[10.5px] font-medium tracking-tight text-slate-400 dark:text-slate-500">
            Styczeń 2027
          </span>
        </div>
      )}

      {/* Prawa strona: narzędzia i (w Tauri) sterowanie oknem */}
      <div data-no-drag="true" className="flex items-center gap-0.5">
        {inTauri && (
          <button
            id="btn-pin-top"
            type="button"
            onClick={onToggleAlwaysOnTop}
            title={alwaysOnTop ? "Odepnij z wierzchu" : "Przypnij na wierzchu"}
            aria-pressed={alwaysOnTop}
            className={`flex h-7 w-7 items-center justify-center rounded-lg transition-colors ${
              alwaysOnTop
                ? "bg-sky-500/15 text-sky-600 ring-1 ring-sky-500/30 dark:bg-sky-400/20 dark:text-sky-300 dark:ring-sky-400/30"
                : "text-slate-500 hover:bg-slate-900/[0.06] hover:text-slate-800 dark:text-slate-400 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
            }`}
          >
            <Pin className={`h-3.5 w-3.5 transition-transform ${alwaysOnTop ? "-rotate-45" : ""}`} />
          </button>
        )}

        <button
          id="btn-toggle-theme"
          type="button"
          onClick={onToggleTheme}
          title={theme === "dark" ? "Przełącz na motyw jasny" : "Przełącz na motyw ciemny"}
          className="flex h-7 w-7 items-center justify-center rounded-lg text-slate-500 transition-colors hover:bg-slate-900/[0.06] hover:text-slate-800 dark:text-slate-400 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
        >
          {theme === "dark" ? (
            <Sun className="h-3.5 w-3.5" />
          ) : (
            <Moon className="h-3.5 w-3.5" />
          )}
        </button>

        <button
          id="btn-toggle-month"
          type="button"
          onClick={onToggleExpanded}
          title={expanded ? "Zwiń widok miesiąca" : "Rozwiń pełny widok miesiąca"}
          aria-pressed={expanded}
          className={`flex h-7 w-7 items-center justify-center rounded-lg transition-colors ${
            expanded
              ? "bg-sky-500/15 text-sky-600 ring-1 ring-sky-500/30 dark:bg-sky-400/20 dark:text-sky-300 dark:ring-sky-400/30"
              : "text-slate-500 hover:bg-slate-900/[0.06] hover:text-slate-800 dark:text-slate-400 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
          }`}
        >
          {expanded ? (
            <PanelRightClose className="h-3.5 w-3.5" />
          ) : (
            <CalendarDays className="h-3.5 w-3.5" />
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
              className="flex h-7 w-7 items-center justify-center rounded-lg text-slate-500 transition-colors hover:bg-slate-900/[0.06] hover:text-slate-800 dark:text-slate-400 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
            >
              <Minus className="h-3.5 w-3.5" />
            </button>

            <button
              id="btn-close"
              type="button"
              onClick={onClose}
              title="Zamknij"
              className="flex h-7 w-7 items-center justify-center rounded-lg text-slate-500 transition-colors hover:bg-rose-500 hover:text-white dark:text-slate-400 dark:hover:bg-rose-500 dark:hover:text-white"
            >
              <X className="h-3.5 w-3.5" />
            </button>
          </>
        )}
      </div>
    </header>
  );
}
