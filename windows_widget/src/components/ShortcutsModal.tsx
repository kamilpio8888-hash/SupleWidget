import { useEffect, useRef } from "react";
import { Keyboard, X } from "lucide-react";

interface ShortcutsModalProps {
  onClose: () => void;
}

const SHORTCUTS: Array<{ keys: string[]; description: string }> = [
  { keys: ["←", "→"], description: "Poprzedni / następny dzień (przez całe archiwum)" },
  { keys: ["T"], description: "Szybki powrót do dzisiejszej daty („Dziś”)" },
  { keys: ["M"], description: "Przełącz Widok miesiąca" },
  { keys: ["N"], description: "Otwórz notatkę dla wybranego dnia" },
  { keys: ["S"], description: "Otwórz „Z kim mogę się zamienić?”" },
  { keys: ["W"], description: "Przełącz Mini-tryb (zwijana listwa)" },
  { keys: ["?"], description: "Pokaż / ukryj ściągawkę skrótów" },
  { keys: ["Esc"], description: "Zamknij okno nakładkowe lub wyjdź z Mini-trybu" },
];

export function ShortcutsModal({ onClose }: ShortcutsModalProps) {
  const backdropRef = useRef<HTMLDivElement>(null);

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

  return (
    <div
      ref={backdropRef}
      id="shortcuts-modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Skróty klawiaturowe"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-3 backdrop-blur-sm"
    >
      <div
        id="shortcuts-modal-card"
        className="w-full max-w-[min(380px,92vw)] max-h-[90vh] overflow-y-auto rounded-2xl border border-slate-900/12 bg-white/95 shadow-2xl backdrop-blur-2xl dark:border-white/12 dark:bg-slate-900/95"
      >
        <div
          style={{ padding: "var(--pad-card)" }}
          className="flex items-center justify-between gap-2 border-b border-slate-900/[0.08] dark:border-white/[0.08]"
        >
          <div className="flex items-center gap-2">
            <Keyboard className="h-[var(--icon-sz)] w-[var(--icon-sz)] text-sky-500 dark:text-cyan-400" />
            <h2 className="text-[length:var(--text-sm)] font-bold text-slate-900 dark:text-white">
              Skróty klawiaturowe
            </h2>
          </div>
          <button
            id="btn-close-shortcuts-modal"
            type="button"
            onClick={onClose}
            title="Zamknij (Esc)"
            className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] items-center justify-center rounded-lg text-slate-400 transition-colors hover:bg-slate-900/[0.06] hover:text-slate-700 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
          >
            <X className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          </button>
        </div>

        <div style={{ padding: "var(--pad-card)" }} className="space-y-1.5">
          {SHORTCUTS.map((item) => (
            <div
              key={item.keys.join("+")}
              className="flex items-center justify-between gap-3 rounded-lg border border-slate-900/[0.06] bg-slate-900/[0.025] px-2.5 py-1.5 dark:border-white/[0.06] dark:bg-white/[0.03]"
            >
              <span className="text-[length:var(--text-xs)] text-slate-700 dark:text-slate-200">
                {item.description}
              </span>
              <span className="flex shrink-0 items-center gap-1">
                {item.keys.map((k) => (
                  <kbd
                    key={k}
                    className="inline-flex min-w-[22px] items-center justify-center rounded-md border border-slate-900/15 bg-white px-1.5 py-0.5 text-[length:var(--text-2xs)] font-bold tabular-nums text-slate-800 shadow-xs dark:border-white/15 dark:bg-slate-800 dark:text-slate-100"
                  >
                    {k}
                  </kbd>
                ))}
              </span>
            </div>
          ))}
        </div>
      </div>
    </div>
  );
}
