import { useMemo } from "react";
import { Eye, EyeOff, Settings, Wallet } from "lucide-react";
import type { ScheduleMeta } from "../types/schedule";
import {
  calculateEstimatedSalary,
  formatPLN,
  formatRateShort,
  makeMonthKey,
  type PersonSalaryConfig,
} from "../utils/salary";

interface SalaryCardProps {
  meta: ScheduleMeta;
  baseHours: number;
  totalHours: number;
  config: PersonSalaryConfig;
  hidden: boolean;
  onToggleHidden: () => void;
  onOpenSettings: () => void;
}

export function SalaryCard({
  meta,
  baseHours,
  totalHours,
  config,
  hidden,
  onToggleHidden,
  onOpenSettings,
}: SalaryCardProps) {
  const monthKey = makeMonthKey(meta.year, meta.monthNumber);

  const calc = useMemo(
    () =>
      calculateEstimatedSalary({
        config,
        monthKey,
        baseHours,
        totalHours,
      }),
    [config, monthKey, baseHours, totalHours]
  );

  // Składowe dopisku (tylko te > 0)
  const breakdownItems: string[] = [];
  if (calc.overtimePay > 0) {
    breakdownItems.push(`+${formatPLN(calc.overtimePay)} nadgodziny`);
  }
  if (calc.bonusPay > 0) {
    breakdownItems.push(`+${formatPLN(calc.bonusPay)} premia`);
  }
  if (calc.hourlyRate > 0) {
    breakdownItems.push(`Stawka: ${formatRateShort(calc.hourlyRate)} zł/h`);
  }

  const breakdownLine =
    breakdownItems.length > 0
      ? calc.overtimePay > 0 || calc.bonusPay > 0
        ? `w tym ${breakdownItems.join(" • ")}`
        : breakdownItems.join(" • ")
      : "";

  return (
    <section
      aria-label="Szacowana wypłata"
      style={{ padding: "var(--pad-card)" }}
      className="glass-card shrink-0 min-w-0 rounded-xl"
    >
      {/* Nagłówek karty + ikony Oko i Ustawienia */}
      <div className="flex items-center justify-between gap-2">
        <div className="flex min-w-0 items-center gap-1.5">
          <Wallet className="h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-emerald-500 dark:text-emerald-400" />
          <h2 className="truncate whitespace-nowrap text-[length:var(--text-xs)] font-semibold uppercase tracking-wider text-slate-600 dark:text-slate-300">
            Szacowana wypłata
          </h2>
        </div>

        <div className="flex shrink-0 items-center gap-0.5">
          <button
            id="btn-toggle-salary-visibility"
            type="button"
            onClick={onToggleHidden}
            title={hidden ? "Pokaż kwotę wypłaty" : "Ukryj kwotę wypłaty"}
            aria-pressed={hidden}
            className={`flex h-[var(--btn-sz)] w-[var(--btn-sz)] items-center justify-center rounded-lg transition-colors ${
              hidden
                ? "bg-sky-500/15 text-sky-600 dark:bg-sky-400/20 dark:text-sky-300"
                : "text-slate-400 hover:bg-slate-900/[0.06] hover:text-slate-700 dark:text-slate-500 dark:hover:bg-white/[0.08] dark:hover:text-slate-200"
            }`}
          >
            {hidden ? (
              <EyeOff className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
            ) : (
              <Eye className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
            )}
          </button>

          <button
            id="btn-toggle-salary-settings"
            type="button"
            onClick={onOpenSettings}
            title="Ustaw stawkę godzinową i premię"
            className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] items-center justify-center rounded-lg text-slate-400 transition-colors hover:bg-slate-900/[0.06] hover:text-slate-700 dark:text-slate-500 dark:hover:bg-white/[0.08] dark:hover:text-slate-200"
          >
            <Settings className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          </button>
        </div>
      </div>

      {/* Główna kwota lub przycisk konfiguracji */}
      <div className="mt-[var(--gap-sm)]">
        {!calc.isConfigured ? (
          <div className="flex items-center justify-between gap-2">
            <button
              id="btn-setup-salary"
              type="button"
              onClick={onOpenSettings}
              className="inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-lg border border-sky-500/30 bg-sky-500/10 px-2.5 py-1 text-[length:var(--text-xs)] font-semibold text-sky-700 transition-colors hover:bg-sky-500/18 dark:border-sky-400/30 dark:bg-sky-400/12 dark:text-sky-300 dark:hover:bg-sky-400/20"
            >
              <Settings className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
              Ustaw stawkę i premię
            </button>
            <span className="truncate whitespace-nowrap text-[length:var(--text-2xs)] text-slate-400 dark:text-slate-500">
              {meta.month} {meta.year}
            </span>
          </div>
        ) : (
          <div className="min-w-0">
            <div
              id="salary-total-amount"
              className="truncate whitespace-nowrap text-[length:var(--text-kpi)] font-extrabold leading-tight tracking-tight tabular-nums text-slate-950 dark:text-white"
            >
              {hidden ? "•••• zł" : formatPLN(calc.totalPay)}
            </div>

            {!hidden && breakdownLine && (
              <p
                id="salary-breakdown"
                title={breakdownLine}
                className="mt-0.5 truncate whitespace-nowrap text-[length:var(--text-2xs)] leading-snug tabular-nums text-slate-500 dark:text-slate-400"
              >
                {breakdownLine}
              </p>
            )}
          </div>
        )}
      </div>
    </section>
  );
}
