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

/** Zwraca samą część liczbową z formatPLN (bez końcówki " zł"), aby jednostkę można było wyrenderować osobno. */
function formatPLNNumberOnly(amount: number): string {
  return formatPLN(amount).replace(/\u00A0zł$/, "");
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

  const showBreakdown = calc.isConfigured && !hidden && Boolean(breakdownLine);

  return (
    <section
      aria-label="Szacowana wypłata"
      style={{ padding: "var(--pad-card)" }}
      className="glass-card flex shrink-0 min-w-0 flex-col rounded-xl"
    >
      {/* Nagłówek karty + ikony Oko i Ustawienia */}
      <div className="flex shrink-0 items-center justify-between gap-2">
        <div className="flex min-w-0 items-center gap-1.5">
          <Wallet className="h-[var(--icon-sz)] w-[var(--icon-sz)] shrink-0 text-emerald-500 dark:text-emerald-400" />
          <h2 className="truncate whitespace-nowrap text-[length:var(--text-xs)] font-semibold uppercase tracking-wider text-slate-700 dark:text-slate-200">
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
            className={`flex h-[var(--btn-sz)] w-[var(--btn-sz)] items-center justify-center rounded-lg transition-colors duration-150 ${
              hidden
                ? "bg-sky-500/15 text-sky-600 dark:bg-cyan-400/20 dark:text-cyan-300"
                : "text-slate-500 hover:bg-slate-900/[0.06] hover:text-slate-800 dark:text-slate-300 dark:hover:bg-white/[0.08] dark:hover:text-white"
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
            className="flex h-[var(--btn-sz)] w-[var(--btn-sz)] items-center justify-center rounded-lg text-slate-500 transition-colors duration-150 hover:bg-slate-900/[0.06] hover:text-slate-800 dark:text-slate-300 dark:hover:bg-white/[0.08] dark:hover:text-white"
          >
            <Settings className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
          </button>
        </div>
      </div>

      {/* Główna kwota z bankowym rozmyciem w trybie prywatności lub przycisk konfiguracji */}
      {!calc.isConfigured ? (
        <div className="mt-[clamp(4px,0.7vh,8px)] flex items-center justify-between gap-2">
          <button
            id="btn-setup-salary"
            type="button"
            onClick={onOpenSettings}
            className="inline-flex shrink-0 items-center gap-1.5 whitespace-nowrap rounded-lg border border-sky-500/35 bg-sky-500/12 px-3 py-1.5 text-[length:var(--text-sm)] font-semibold text-sky-700 transition-colors duration-150 hover:bg-sky-500/20 dark:border-cyan-400/35 dark:bg-cyan-400/15 dark:text-cyan-300 dark:hover:bg-cyan-400/25"
          >
            <Settings className="h-[var(--icon-sz)] w-[var(--icon-sz)]" />
            Ustaw stawkę i premię
          </button>
          <span className="truncate whitespace-nowrap text-[length:var(--text-xs)] text-slate-600 dark:text-slate-300">
            {meta.month} {meta.year}
          </span>
        </div>
      ) : (
        <div className="mt-[clamp(4px,0.7vh,8px)] min-w-0">
          <div
            id="salary-total-amount"
            className="inline-flex max-w-full items-baseline gap-1.5 truncate whitespace-nowrap text-[length:var(--text-kpi)] font-extrabold leading-none tabular-nums tracking-normal text-slate-950 dark:text-white"
          >
            <span
              id="salary-amount-digits"
              aria-hidden={hidden || undefined}
              style={{
                filter: hidden ? "blur(8px)" : "blur(0px)",
                transition: "filter 180ms ease",
              }}
              className={hidden ? "select-none" : undefined}
            >
              {hidden ? "6 420" : formatPLNNumberOnly(calc.totalPay)}
            </span>
            <span id="salary-amount-currency" className="shrink-0">
              zł
            </span>
          </div>

          {showBreakdown && (
            <p
              id="salary-breakdown"
              title={breakdownLine}
              className="mt-1.5 truncate whitespace-nowrap text-[length:var(--text-xs)] leading-tight tabular-nums tracking-normal text-slate-600 dark:text-slate-300"
            >
              {breakdownLine}
            </p>
          )}
        </div>
      )}
    </section>
  );
}
