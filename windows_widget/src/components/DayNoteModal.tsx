import { useEffect, useRef, useState } from "react";
import { StickyNote, Trash2, X } from "lucide-react";
import type { DayEntry, ScheduleMeta } from "../types/schedule";
import {
  MAX_NOTE_LENGTH,
  NOTE_QUICK_TAGS,
  type DayNoteEntry,
} from "../utils/notes";
import { getShortMonthName } from "../utils/schedule";

interface DayNoteModalProps {
  meta: ScheduleMeta;
  selectedTrainer: string;
  dayEntry: DayEntry;
  existingNote: DayNoteEntry | null;
  onSave: (text: string) => void;
  onDelete: () => void;
  onClose: () => void;
}

export function DayNoteModal({
  meta,
  selectedTrainer,
  dayEntry,
  existingNote,
  onSave,
  onDelete,
  onClose,
}: DayNoteModalProps) {
  const [draft, setDraft] = useState<string>(() => existingNote?.text ?? "");
  const textareaRef = useRef<HTMLTextAreaElement>(null);
  const backdropRef = useRef<HTMLDivElement>(null);
  const shortMonth = getShortMonthName(meta.monthNumber);

  useEffect(() => {
    textareaRef.current?.focus();
    const len = textareaRef.current?.value.length ?? 0;
    textareaRef.current?.setSelectionRange(len, len);
  }, []);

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

  const handleInsertTag = (tag: string) => {
    setDraft((prev) => {
      const trimmed = prev.trim();
      if (!trimmed) return tag.slice(0, MAX_NOTE_LENGTH);
      if (trimmed.toLowerCase().includes(tag.toLowerCase())) return prev;
      const next = `${trimmed} • ${tag}`;
      return next.slice(0, MAX_NOTE_LENGTH);
    });
    textareaRef.current?.focus();
  };

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    onSave(draft);
  };

  return (
    <div
      ref={backdropRef}
      id="note-modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Notatka do dnia"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-3 backdrop-blur-sm"
    >
      <form
        id="note-modal-form"
        onSubmit={handleSubmit}
        className="w-full max-w-[min(370px,92vw)] max-h-[92vh] overflow-y-auto rounded-2xl border border-slate-900/12 bg-white/95 shadow-2xl backdrop-blur-2xl dark:border-white/12 dark:bg-slate-900/95"
      >
        {/* Nagłówek */}
        <div
          style={{ padding: "var(--pad-card)" }}
          className="flex items-center justify-between gap-2 border-b border-slate-900/[0.08] dark:border-white/[0.08]"
        >
          <div className="flex min-w-0 items-center gap-2">
            <StickyNote className="h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-amber-500 dark:text-amber-400" />
            <div className="min-w-0">
              <h2 className="truncate text-[length:var(--text-sm)] font-bold text-slate-900 dark:text-white">
                Notatka do dnia
              </h2>
              <p className="truncate text-[length:var(--text-2xs)] text-slate-500 dark:text-slate-400">
                {selectedTrainer} • {dayEntry.weekday}, {dayEntry.day} {shortMonth}{" "}
                {meta.year}
              </p>
            </div>
          </div>
          <button
            id="btn-close-note-modal"
            type="button"
            onClick={onClose}
            title="Zamknij (Esc)"
            className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] shrink-0 items-center justify-center rounded-lg text-slate-400 transition-colors hover:bg-slate-900/[0.06] hover:text-slate-700 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
          >
            <X className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          </button>
        </div>

        {/* Treść i szybkie tagi */}
        <div
          style={{ padding: "var(--pad-card)", gap: "var(--gap-sm)" }}
          className="flex flex-col"
        >
          <div>
            <div className="mb-1 flex items-center justify-between text-[length:var(--text-2xs)] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
              <span>Treść notatki</span>
              <span className="tabular-nums font-medium normal-case">
                {draft.length}/{MAX_NOTE_LENGTH}
              </span>
            </div>
            <textarea
              ref={textareaRef}
              id="input-day-note"
              rows={3}
              maxLength={MAX_NOTE_LENGTH}
              value={draft}
              onChange={(e) => setDraft(e.target.value)}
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

        {/* Przyciski akcji */}
        <div
          style={{ padding: "var(--pad-card)" }}
          className="flex items-center justify-between gap-2 border-t border-slate-900/[0.08] dark:border-white/[0.08]"
        >
          <div>
            {existingNote && (
              <button
                id="btn-delete-day-note"
                type="button"
                onClick={onDelete}
                className="inline-flex items-center gap-1 rounded-lg border border-rose-500/30 bg-rose-500/10 px-2.5 py-1.5 text-[length:var(--text-xs)] font-semibold text-rose-700 transition-colors hover:bg-rose-500/20 dark:border-rose-400/30 dark:bg-rose-400/15 dark:text-rose-300 dark:hover:bg-rose-400/25"
              >
                <Trash2 className="h-3.5 w-3.5" />
                Usuń notatkę
              </button>
            )}
          </div>

          <div className="flex items-center gap-2">
            <button
              id="btn-cancel-day-note"
              type="button"
              onClick={onClose}
              className="rounded-lg border border-slate-900/10 bg-slate-900/[0.03] px-3 py-1.5 text-[length:var(--text-xs)] font-semibold text-slate-600 transition-colors hover:bg-slate-900/[0.07] dark:border-white/10 dark:bg-white/[0.05] dark:text-slate-300 dark:hover:bg-white/[0.1]"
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
    </div>
  );
}
