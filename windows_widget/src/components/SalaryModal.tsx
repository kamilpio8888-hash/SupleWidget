import { useEffect, useRef, useState } from "react";
import { Wallet, X } from "lucide-react";
import type { ScheduleMeta } from "../types/schedule";
import {
  formatPLN,
  makeMonthKey,
  parseDecimalInput,
  type PersonSalaryConfig,
} from "../utils/salary";
import { formatHours } from "../utils/schedule";

interface SalaryModalProps {
  meta: ScheduleMeta;
  selectedTrainer: string;
  totalHours: number;
  config: PersonSalaryConfig;
  onSave: (next: PersonSalaryConfig) => void;
  onClose: () => void;
}

function numToDraft(n: number): string {
  if (!n) return "";
  return String(n).replace(".", ",");
}

export function SalaryModal({
  meta,
  selectedTrainer,
  totalHours,
  config,
  onSave,
  onClose,
}: SalaryModalProps) {
  const monthKey = makeMonthKey(meta.year, meta.monthNumber);
  const [hourlyDraft, setHourlyDraft] = useState<string>(() =>
    numToDraft(config.hourlyRate)
  );
  const [bonusDraft, setBonusDraft] = useState<string>(() =>
    numToDraft(config.bonuses[monthKey] ?? 0)
  );
  const backdropRef = useRef<HTMLDivElement>(null);
  const hourlyInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    hourlyInputRef.current?.focus();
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

  const previewRate = parseDecimalInput(hourlyDraft);
  const previewBonus = parseDecimalInput(bonusDraft);
  const previewTotal = Math.max(0, totalHours) * previewRate + previewBonus;

  const handleSubmit = (e: React.FormEvent) => {
    e.preventDefault();
    const nextBonuses = { ...config.bonuses };
    if (previewBonus > 0) {
      nextBonuses[monthKey] = previewBonus;
    } else {
      delete nextBonuses[monthKey];
    }
    onSave({
      hourlyRate: previewRate,
      bonuses: nextBonuses,
    });
  };

  return (
    <div
      ref={backdropRef}
      id="salary-modal-backdrop"
      role="dialog"
      aria-modal="true"
      aria-label="Ustawienia stawki i premii"
      onClick={(e) => {
        if (e.target === e.currentTarget) onClose();
      }}
      className="fixed inset-0 z-50 flex items-center justify-center bg-slate-950/60 p-3 backdrop-blur-sm"
    >
      <form
        id="salary-modal-form"
        onSubmit={handleSubmit}
        className="w-full max-w-[min(340px,92vw)] max-h-[92vh] overflow-y-auto rounded-2xl border border-slate-900/12 bg-white/95 shadow-2xl backdrop-blur-2xl dark:border-white/12 dark:bg-slate-900/95"
      >
        {/* Nagłówek */}
        <div
          style={{ padding: "var(--pad-card)" }}
          className="flex items-center justify-between gap-2 border-b border-slate-900/[0.08] dark:border-white/[0.08]"
        >
          <div className="flex min-w-0 items-center gap-2">
            <Wallet className="h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-emerald-500 dark:text-emerald-400" />
            <div className="min-w-0">
              <h2 className="truncate text-[length:var(--text-sm)] font-bold text-slate-900 dark:text-white">
                Stawka i premia
              </h2>
              <p className="truncate text-[length:var(--text-2xs)] text-slate-500 dark:text-slate-400">
                {selectedTrainer} • {meta.month} {meta.year}
              </p>
            </div>
          </div>
          <button
            id="btn-close-salary-modal"
            type="button"
            onClick={onClose}
            title="Zamknij"
            className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] shrink-0 items-center justify-center rounded-lg text-slate-400 transition-colors hover:bg-slate-900/[0.06] hover:text-slate-700 dark:hover:bg-white/[0.08] dark:hover:text-slate-100"
          >
            <X className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          </button>
        </div>

        {/* Pola formularza */}
        <div
          style={{ padding: "var(--pad-card)", gap: "var(--gap-main)" }}
          className="flex flex-col"
        >
          <label className="block">
            <span className="mb-1 block text-[length:var(--text-2xs)] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
              Stawka za godzinę (zł)
            </span>
            <input
              ref={hourlyInputRef}
              id="input-hourly-rate"
              type="text"
              inputMode="decimal"
              value={hourlyDraft}
              onChange={(e) => setHourlyDraft(e.target.value)}
              placeholder="np. 40"
              className="w-full rounded-lg border border-slate-900/12 bg-white px-2.5 py-1.5 text-[length:var(--text-sm)] font-semibold tabular-nums text-slate-900 placeholder:text-slate-400 outline-none focus:border-sky-500 dark:border-white/12 dark:bg-slate-800 dark:text-white dark:placeholder:text-slate-500 dark:focus:border-sky-400"
            />
          </label>

          <label className="block">
            <span className="mb-1 block text-[length:var(--text-2xs)] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
              Premia w tym miesiącu (zł)
            </span>
            <input
              id="input-monthly-bonus"
              type="text"
              inputMode="decimal"
              value={bonusDraft}
              onChange={(e) => setBonusDraft(e.target.value)}
              placeholder="0"
              className="w-full rounded-lg border border-slate-900/12 bg-white px-2.5 py-1.5 text-[length:var(--text-sm)] font-semibold tabular-nums text-slate-900 placeholder:text-slate-400 outline-none focus:border-sky-500 dark:border-white/12 dark:bg-slate-800 dark:text-white dark:placeholder:text-slate-500 dark:focus:border-sky-400"
            />
          </label>

          {/* Podgląd wyliczenia */}
          <div className="flex items-center justify-between gap-2 rounded-xl border border-slate-900/[0.07] bg-slate-900/[0.03] px-3 py-1.5 text-[length:var(--text-xs)] dark:border-white/[0.07] dark:bg-white/[0.04]">
            <span className="truncate text-slate-500 dark:text-slate-400">
              Podgląd ({formatHours(totalHours)} h)
            </span>
            <strong
              id="salary-modal-preview"
              className="shrink-0 font-bold tabular-nums text-slate-900 dark:text-white"
            >
              {formatPLN(previewTotal)}
            </strong>
          </div>
        </div>

        {/* Przyciski akcji */}
        <div
          style={{ padding: "var(--pad-card)" }}
          className="flex items-center justify-end gap-2 border-t border-slate-900/[0.08] dark:border-white/[0.08]"
        >
          <button
            id="btn-cancel-salary-modal"
            type="button"
            onClick={onClose}
            className="rounded-lg border border-slate-900/10 bg-slate-900/[0.03] px-3 py-1.5 text-[length:var(--text-xs)] font-semibold text-slate-600 transition-colors hover:bg-slate-900/[0.07] dark:border-white/10 dark:bg-white/[0.05] dark:text-slate-300 dark:hover:bg-white/[0.1]"
          >
            Anuluj
          </button>
          <button
            id="btn-save-salary-modal"
            type="submit"
            className="rounded-lg bg-sky-500 px-3.5 py-1.5 text-[length:var(--text-xs)] font-semibold text-white transition-colors hover:bg-sky-600 dark:bg-sky-400 dark:text-slate-950 dark:hover:bg-sky-300"
          >
            Zapisz
          </button>
        </div>
      </form>
    </div>
  );
}
