import { useEffect, useMemo, useState } from "react";
import { Eye, EyeOff, Settings, Wallet } from "lucide-react";
import type { ScheduleMeta } from "../types/schedule";
import {
  calculateEstimatedSalary,
  formatPLN,
  formatRateShort,
  makeMonthKey,
  parseDecimalInput,
  type OvertimeMultiplier,
  type PersonSalaryConfig,
  type SalaryMode,
} from "../utils/salary";

interface SalaryCardProps {
  meta: ScheduleMeta;
  selectedTrainer: string;
  baseHours: number;
  totalHours: number;
  config: PersonSalaryConfig;
  hidden: boolean;
  onToggleHidden: () => void;
  onUpdateConfig: (next: PersonSalaryConfig) => void;
}

const MULTIPLIERS: Array<{ value: OvertimeMultiplier; label: string }> = [
  { value: 1, label: "100%" },
  { value: 1.5, label: "150%" },
  { value: 2, label: "200%" },
];

function numToDraft(n: number): string {
  if (!n) return "";
  return String(n).replace(".", ",");
}

export function SalaryCard({
  meta,
  selectedTrainer,
  baseHours,
  totalHours,
  config,
  hidden,
  onToggleHidden,
  onUpdateConfig,
}: SalaryCardProps) {
  const monthKey = makeMonthKey(meta.year, meta.monthNumber);
  const currentBonus = config.bonuses[monthKey] ?? 0;

  const [settingsOpen, setSettingsOpen] = useState(false);
  const [hourlyDraft, setHourlyDraft] = useState(() =>
    numToDraft(config.hourlyRate)
  );
  const [baseSalaryDraft, setBaseSalaryDraft] = useState(() =>
    numToDraft(config.baseSalary)
  );
  const [otRateDraft, setOtRateDraft] = useState(() =>
    numToDraft(config.overtimeRate)
  );
  const [bonusDraft, setBonusDraft] = useState(() => numToDraft(currentBonus));

  // Synchronizacja pól formularza przy zmianie osoby lub miesiąca
  useEffect(() => {
    setHourlyDraft(numToDraft(config.hourlyRate));
    setBaseSalaryDraft(numToDraft(config.baseSalary));
    setOtRateDraft(numToDraft(config.overtimeRate));
    setBonusDraft(numToDraft(config.bonuses[monthKey] ?? 0));
  }, [selectedTrainer, monthKey]); // eslint-disable-line react-hooks/exhaustive-deps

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

  const handleModeChange = (mode: SalaryMode) => {
    onUpdateConfig({ ...config, mode });
  };

  const handleMultiplierChange = (overtimeMultiplier: OvertimeMultiplier) => {
    onUpdateConfig({ ...config, overtimeMultiplier });
  };

  const handleHourlyChange = (raw: string) => {
    setHourlyDraft(raw);
    onUpdateConfig({ ...config, hourlyRate: parseDecimalInput(raw) });
  };

  const handleBaseSalaryChange = (raw: string) => {
    setBaseSalaryDraft(raw);
    onUpdateConfig({ ...config, baseSalary: parseDecimalInput(raw) });
  };

  const handleOtRateChange = (raw: string) => {
    setOtRateDraft(raw);
    onUpdateConfig({ ...config, overtimeRate: parseDecimalInput(raw) });
  };

  const handleBonusChange = (raw: string) => {
    setBonusDraft(raw);
    const val = parseDecimalInput(raw);
    const nextBonuses = { ...config.bonuses };
    if (val > 0) {
      nextBonuses[monthKey] = val;
    } else {
      delete nextBonuses[monthKey];
    }
    onUpdateConfig({ ...config, bonuses: nextBonuses });
  };

  // Składowe dopisku (tylko te > 0)
  const breakdownItems: string[] = [];
  if (calc.overtimePay > 0) {
    breakdownItems.push(`+${formatPLN(calc.overtimePay)} nadgodziny`);
  }
  if (calc.bonusPay > 0) {
    breakdownItems.push(`+${formatPLN(calc.bonusPay)} premia`);
  }
  if (config.mode === "hourly" && config.hourlyRate > 0) {
    breakdownItems.push(`Stawka: ${formatRateShort(config.hourlyRate)} zł/h`);
  } else if (config.mode === "fixed" && config.baseSalary > 0) {
    breakdownItems.push(`Podstawa: ${formatRateShort(config.baseSalary)} zł`);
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
      className="glass-card rounded-xl px-3 py-2.5"
    >
      {/* Nagłówek karty + ikony Oko i Ustawienia */}
      <div className="flex items-center justify-between gap-2">
        <div className="flex items-center gap-1.5">
          <Wallet className="h-3.5 w-3.5 text-emerald-500 dark:text-emerald-400" />
          <h2 className="text-[10.5px] font-semibold uppercase tracking-wider text-slate-600 dark:text-slate-300">
            Szacowana wypłata
          </h2>
        </div>

        <div className="flex items-center gap-0.5">
          <button
            id="btn-toggle-salary-visibility"
            type="button"
            onClick={onToggleHidden}
            title={hidden ? "Pokaż kwotę wypłaty" : "Ukryj kwotę wypłaty"}
            aria-pressed={hidden}
            className={`flex h-6 w-6 items-center justify-center rounded-lg transition-colors ${
              hidden
                ? "bg-sky-500/15 text-sky-600 dark:bg-sky-400/20 dark:text-sky-300"
                : "text-slate-400 hover:bg-slate-900/[0.06] hover:text-slate-700 dark:text-slate-500 dark:hover:bg-white/[0.08] dark:hover:text-slate-200"
            }`}
          >
            {hidden ? (
              <EyeOff className="h-3.5 w-3.5" />
            ) : (
              <Eye className="h-3.5 w-3.5" />
            )}
          </button>

          <button
            id="btn-toggle-salary-settings"
            type="button"
            onClick={() => setSettingsOpen((prev) => !prev)}
            title={
              settingsOpen
                ? "Zwiń konfigurację wypłaty"
                : "Skonfiguruj stawkę i premię"
            }
            aria-pressed={settingsOpen}
            className={`flex h-6 w-6 items-center justify-center rounded-lg transition-colors ${
              settingsOpen
                ? "bg-sky-500/15 text-sky-600 dark:bg-sky-400/20 dark:text-sky-300"
                : "text-slate-400 hover:bg-slate-900/[0.06] hover:text-slate-700 dark:text-slate-500 dark:hover:bg-white/[0.08] dark:hover:text-slate-200"
            }`}
          >
            <Settings className="h-3.5 w-3.5" />
          </button>
        </div>
      </div>

      {/* Główna kwota lub przycisk konfiguracji */}
      <div className="mt-1.5">
        {!calc.isConfigured ? (
          <div className="flex items-center justify-between gap-2">
            <button
              id="btn-setup-salary"
              type="button"
              onClick={() => setSettingsOpen(true)}
              className="inline-flex items-center gap-1.5 rounded-lg border border-sky-500/30 bg-sky-500/10 px-2.5 py-1.5 text-[11px] font-semibold text-sky-700 transition-colors hover:bg-sky-500/18 dark:border-sky-400/30 dark:bg-sky-400/12 dark:text-sky-300 dark:hover:bg-sky-400/20"
            >
              <Settings className="h-3.5 w-3.5" />
              Ustaw stawkę i premię
            </button>
            <span className="text-[10px] text-slate-400 dark:text-slate-500">
              {meta.month} {meta.year}
            </span>
          </div>
        ) : (
          <div>
            <div
              id="salary-total-amount"
              className="text-[19px] font-extrabold leading-tight tracking-tight tabular-nums text-slate-950 dark:text-white"
            >
              {hidden ? "•••• zł" : formatPLN(calc.totalPay)}
            </div>

            {!hidden && breakdownLine && (
              <p
                id="salary-breakdown"
                className="mt-1 text-[10px] leading-snug tabular-nums text-slate-500 dark:text-slate-400"
              >
                {breakdownLine}
              </p>
            )}
          </div>
        )}
      </div>

      {/* Kompaktowy panel konfiguracji wypłaty */}
      {settingsOpen && (
        <div
          id="salary-config-panel"
          className="mt-2.5 space-y-2.5 border-t border-slate-900/[0.07] pt-2.5 dark:border-white/[0.08]"
        >
          {/* Przełącznik trybu */}
          <div className="grid grid-cols-2 gap-1 rounded-lg bg-slate-900/[0.05] p-0.5 dark:bg-white/[0.06]">
            <button
              id="btn-salary-mode-hourly"
              type="button"
              onClick={() => handleModeChange("hourly")}
              className={`rounded-md px-2 py-1 text-[10px] font-semibold transition-all ${
                config.mode === "hourly"
                  ? "bg-white text-slate-900 shadow-xs dark:bg-slate-800 dark:text-white"
                  : "text-slate-500 hover:text-slate-800 dark:text-slate-400 dark:hover:text-slate-200"
              }`}
            >
              Stawka godzinowa
            </button>
            <button
              id="btn-salary-mode-fixed"
              type="button"
              onClick={() => handleModeChange("fixed")}
              className={`rounded-md px-2 py-1 text-[10px] font-semibold transition-all ${
                config.mode === "fixed"
                  ? "bg-white text-slate-900 shadow-xs dark:bg-slate-800 dark:text-white"
                  : "text-slate-500 hover:text-slate-800 dark:text-slate-400 dark:hover:text-slate-200"
              }`}
            >
              Stała podstawa + nadg.
            </button>
          </div>

          {config.mode === "hourly" ? (
            <div className="grid grid-cols-2 gap-2">
              <label className="block">
                <span className="mb-1 block text-[9.5px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Stawka (zł/h)
                </span>
                <input
                  id="input-hourly-rate"
                  type="text"
                  inputMode="decimal"
                  value={hourlyDraft}
                  onChange={(e) => handleHourlyChange(e.target.value)}
                  placeholder="np. 40"
                  className="w-full rounded-lg border border-slate-900/12 bg-white px-2 py-1 text-xs font-semibold tabular-nums text-slate-900 placeholder:text-slate-400 outline-none focus:border-sky-500 dark:border-white/12 dark:bg-slate-800/90 dark:text-white dark:placeholder:text-slate-500 dark:focus:border-sky-400"
                />
              </label>

              <div>
                <span className="mb-1 block text-[9.5px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Mnożnik nadgodzin
                </span>
                <div className="grid grid-cols-3 gap-1">
                  {MULTIPLIERS.map((m) => {
                    const active = config.overtimeMultiplier === m.value;
                    return (
                      <button
                        key={m.value}
                        id={`btn-ot-mult-${Math.round(m.value * 100)}`}
                        type="button"
                        onClick={() => handleMultiplierChange(m.value)}
                        className={`rounded-lg border py-1 text-[10px] font-semibold tabular-nums transition-colors ${
                          active
                            ? "border-sky-500 bg-sky-500/15 text-sky-700 dark:border-sky-400 dark:bg-sky-400/20 dark:text-sky-200"
                            : "border-slate-900/10 bg-white/60 text-slate-600 hover:border-sky-500/40 dark:border-white/10 dark:bg-white/[0.04] dark:text-slate-300"
                        }`}
                      >
                        {m.label}
                      </button>
                    );
                  })}
                </div>
              </div>
            </div>
          ) : (
            <div className="grid grid-cols-2 gap-2">
              <label className="block">
                <span className="mb-1 block text-[9.5px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Podstawa mies. (zł)
                </span>
                <input
                  id="input-base-salary"
                  type="text"
                  inputMode="decimal"
                  value={baseSalaryDraft}
                  onChange={(e) => handleBaseSalaryChange(e.target.value)}
                  placeholder="np. 5500"
                  className="w-full rounded-lg border border-slate-900/12 bg-white px-2 py-1 text-xs font-semibold tabular-nums text-slate-900 placeholder:text-slate-400 outline-none focus:border-sky-500 dark:border-white/12 dark:bg-slate-800/90 dark:text-white dark:placeholder:text-slate-500 dark:focus:border-sky-400"
                />
              </label>

              <label className="block">
                <span className="mb-1 block text-[9.5px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
                  Stawka nadg. (zł/h)
                </span>
                <input
                  id="input-overtime-rate"
                  type="text"
                  inputMode="decimal"
                  value={otRateDraft}
                  onChange={(e) => handleOtRateChange(e.target.value)}
                  placeholder="np. 50"
                  className="w-full rounded-lg border border-slate-900/12 bg-white px-2 py-1 text-xs font-semibold tabular-nums text-slate-900 placeholder:text-slate-400 outline-none focus:border-sky-500 dark:border-white/12 dark:bg-slate-800/90 dark:text-white dark:placeholder:text-slate-500 dark:focus:border-sky-400"
                />
              </label>
            </div>
          )}

          {/* Premia w tym miesiącu */}
          <label className="block">
            <span className="mb-1 block text-[9.5px] font-semibold uppercase tracking-wider text-slate-500 dark:text-slate-400">
              Premia w tym miesiącu ({meta.month} {meta.year}, zł)
            </span>
            <input
              id="input-monthly-bonus"
              type="text"
              inputMode="decimal"
              value={bonusDraft}
              onChange={(e) => handleBonusChange(e.target.value)}
              placeholder="0"
              className="w-full rounded-lg border border-slate-900/12 bg-white px-2 py-1 text-xs font-semibold tabular-nums text-slate-900 placeholder:text-slate-400 outline-none focus:border-sky-500 dark:border-white/12 dark:bg-slate-800/90 dark:text-white dark:placeholder:text-slate-500 dark:focus:border-sky-400"
            />
          </label>
        </div>
      )}
    </section>
  );
}
