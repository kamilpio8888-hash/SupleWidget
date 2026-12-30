import { roundHalfHour } from "./schedule";

export const STORAGE_SALARY_KEY = "grafik_wwa_salary_v1";
export const STORAGE_SALARY_HIDDEN_KEY = "grafik_wwa_salary_hidden";

export type SalaryMode = "hourly" | "fixed";
export type OvertimeMultiplier = 1 | 1.5 | 2;

export interface PersonSalaryConfig {
  mode: SalaryMode;
  hourlyRate: number;
  overtimeMultiplier: OvertimeMultiplier;
  baseSalary: number;
  overtimeRate: number;
  /** Premie miesięczne w formacie { "2027-01": 500, "2027-02": 300 } */
  bonuses: Record<string, number>;
}

export type SalaryConfigMap = Record<string, PersonSalaryConfig>;

export const DEFAULT_PERSON_SALARY: PersonSalaryConfig = {
  mode: "hourly",
  hourlyRate: 0,
  overtimeMultiplier: 1.5,
  baseSalary: 0,
  overtimeRate: 0,
  bonuses: {},
};

export function makeMonthKey(year: number, monthNumber: number): string {
  return `${year}-${String(monthNumber).padStart(2, "0")}`;
}

export function parseDecimalInput(raw: string): number {
  const normalized = raw.replace(/\s+/g, "").replace(",", ".");
  if (!normalized) return 0;
  const num = Number(normalized);
  if (!Number.isFinite(num) || num < 0) return 0;
  return Math.round(num * 100) / 100;
}

export function formatPLN(amount: number): string {
  const safe = Number.isFinite(amount) ? Math.round(amount * 100) / 100 : 0;
  const negative = safe < 0;
  const abs = Math.abs(safe);
  const [intPart, decPart] = abs.toFixed(2).split(".");
  const spacedInt = intPart.replace(/\B(?=(\d{3})+(?!\d))/g, "\u00A0");
  return `${negative ? "-" : ""}${spacedInt},${decPart}\u00A0zł`;
}

export function formatRateShort(rate: number): string {
  const rounded = Math.round(rate * 100) / 100;
  if (Number.isInteger(rounded)) {
    return String(rounded).replace(/\B(?=(\d{3})+(?!\d))/g, "\u00A0");
  }
  const [intPart, decPart] = rounded.toFixed(2).split(".");
  const trimmedDec = decPart.replace(/0+$/, "");
  const spacedInt = intPart.replace(/\B(?=(\d{3})+(?!\d))/g, "\u00A0");
  return `${spacedInt},${trimmedDec}`;
}

export function sanitizeMultiplier(val: unknown): OvertimeMultiplier {
  if (val === 1 || val === 1.5 || val === 2) return val;
  return 1.5;
}

function parsePersonSalaryConfig(raw: unknown): PersonSalaryConfig {
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) {
    return { ...DEFAULT_PERSON_SALARY, bonuses: {} };
  }
  const obj = raw as Partial<PersonSalaryConfig>;
  const bonuses: Record<string, number> = {};
  if (obj.bonuses && typeof obj.bonuses === "object" && !Array.isArray(obj.bonuses)) {
    for (const [k, v] of Object.entries(obj.bonuses)) {
      if (typeof v === "number" && Number.isFinite(v) && v >= 0) {
        bonuses[k] = Math.round(v * 100) / 100;
      }
    }
  }
  return {
    mode: obj.mode === "fixed" ? "fixed" : "hourly",
    hourlyRate:
      typeof obj.hourlyRate === "number" && Number.isFinite(obj.hourlyRate) && obj.hourlyRate >= 0
        ? Math.round(obj.hourlyRate * 100) / 100
        : 0,
    overtimeMultiplier: sanitizeMultiplier(obj.overtimeMultiplier),
    baseSalary:
      typeof obj.baseSalary === "number" && Number.isFinite(obj.baseSalary) && obj.baseSalary >= 0
        ? Math.round(obj.baseSalary * 100) / 100
        : 0,
    overtimeRate:
      typeof obj.overtimeRate === "number" &&
      Number.isFinite(obj.overtimeRate) &&
      obj.overtimeRate >= 0
        ? Math.round(obj.overtimeRate * 100) / 100
        : 0,
    bonuses,
  };
}

export function loadSalaryMap(): SalaryConfigMap {
  try {
    const raw = localStorage.getItem(STORAGE_SALARY_KEY);
    if (!raw) return {};
    const parsed: unknown = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      return {};
    }
    const clean: SalaryConfigMap = {};
    for (const [person, cfg] of Object.entries(parsed as Record<string, unknown>)) {
      clean[person] = parsePersonSalaryConfig(cfg);
    }
    return clean;
  } catch {
    return {};
  }
}

export function saveSalaryMap(map: SalaryConfigMap): void {
  try {
    localStorage.setItem(STORAGE_SALARY_KEY, JSON.stringify(map));
  } catch (err) {
    console.warn("Nie udało się zapisać ustawień wypłaty w localStorage:", err);
  }
}

export function getPersonSalary(
  map: SalaryConfigMap,
  personName: string
): PersonSalaryConfig {
  return map[personName] ?? { ...DEFAULT_PERSON_SALARY, bonuses: {} };
}

export function loadSalaryHidden(): boolean {
  try {
    return localStorage.getItem(STORAGE_SALARY_HIDDEN_KEY) === "1";
  } catch {
    return false;
  }
}

export function saveSalaryHidden(hidden: boolean): void {
  try {
    localStorage.setItem(STORAGE_SALARY_HIDDEN_KEY, hidden ? "1" : "0");
  } catch {
    // ignore
  }
}

export interface SalaryCalculationResult {
  isConfigured: boolean;
  totalPay: number;
  basePay: number;
  overtimePay: number;
  bonusPay: number;
}

export function calculateEstimatedSalary(params: {
  config: PersonSalaryConfig;
  monthKey: string;
  baseHours: number;
  totalHours: number;
}): SalaryCalculationResult {
  const { config, monthKey, baseHours, totalHours } = params;
  const overtimeHours = roundHalfHour(totalHours - baseHours);
  const bonusPay = Math.max(0, config.bonuses[monthKey] ?? 0);

  if (config.mode === "hourly") {
    const rate = Math.max(0, config.hourlyRate);
    const isConfigured = rate > 0 || bonusPay > 0;
    if (!isConfigured) {
      return {
        isConfigured: false,
        totalPay: 0,
        basePay: 0,
        overtimePay: 0,
        bonusPay: 0,
      };
    }

    if (overtimeHours > 0) {
      const basePay = baseHours * rate;
      const overtimePay = overtimeHours * rate * config.overtimeMultiplier;
      return {
        isConfigured: true,
        basePay,
        overtimePay,
        bonusPay,
        totalPay: basePay + overtimePay + bonusPay,
      };
    }

    // Mniej lub tyle samo godzin co w grafiku: łącznie_godziny * stawka + premia
    const basePay = Math.max(0, totalHours) * rate;
    return {
      isConfigured: true,
      basePay,
      overtimePay: 0,
      bonusPay,
      totalPay: basePay + bonusPay,
    };
  }

  // Tryb: Stała podstawa + nadgodziny
  const baseSalary = Math.max(0, config.baseSalary);
  const otRate = Math.max(0, config.overtimeRate);
  const isConfigured = baseSalary > 0 || otRate > 0 || bonusPay > 0;
  if (!isConfigured) {
    return {
      isConfigured: false,
      totalPay: 0,
      basePay: 0,
      overtimePay: 0,
      bonusPay: 0,
    };
  }

  const overtimePay = Math.max(0, overtimeHours) * otRate;
  return {
    isConfigured: true,
    basePay: baseSalary,
    overtimePay,
    bonusPay,
    totalPay: baseSalary + overtimePay + bonusPay,
  };
}
