import { roundHalfHour } from "./schedule";
import { safeStorageGet, safeStorageSet } from "./storage";

export const STORAGE_SALARY_KEY = "grafik_wwa_salary_v1";
export const STORAGE_SALARY_HIDDEN_KEY = "grafik_wwa_salary_hidden";

export interface PersonSalaryConfig {
  /** Stała stawka godzinowa (zł/h) zapisywana na stałe dla osoby */
  hourlyRate: number;
  /** Premie miesięczne w formacie { "2027-01": 500, "2027-02": 300 } */
  bonuses: Record<string, number>;
}

export type SalaryConfigMap = Record<string, PersonSalaryConfig>;

export const DEFAULT_PERSON_SALARY: PersonSalaryConfig = {
  hourlyRate: 0,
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

function parsePersonSalaryConfig(raw: unknown): PersonSalaryConfig {
  if (!raw || typeof raw !== "object" || Array.isArray(raw)) {
    return { hourlyRate: 0, bonuses: {} };
  }
  const obj = raw as Record<string, unknown>;
  const bonuses: Record<string, number> = {};
  if (
    obj.bonuses &&
    typeof obj.bonuses === "object" &&
    !Array.isArray(obj.bonuses)
  ) {
    for (const [k, v] of Object.entries(obj.bonuses as Record<string, unknown>)) {
      if (typeof v === "number" && Number.isFinite(v) && v >= 0) {
        bonuses[k] = Math.round(v * 100) / 100;
      }
    }
  }
  const hourlyRate =
    typeof obj.hourlyRate === "number" &&
    Number.isFinite(obj.hourlyRate) &&
    obj.hourlyRate >= 0
      ? Math.round(obj.hourlyRate * 100) / 100
      : 0;

  return {
    hourlyRate,
    bonuses,
  };
}

export function loadSalaryMap(): SalaryConfigMap {
  try {
    const raw = safeStorageGet(STORAGE_SALARY_KEY);
    if (!raw) return {};
    const parsed: unknown = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      return {};
    }
    const clean: SalaryConfigMap = {};
    for (const [person, cfg] of Object.entries(
      parsed as Record<string, unknown>
    )) {
      clean[person] = parsePersonSalaryConfig(cfg);
    }
    return clean;
  } catch {
    return {};
  }
}

export function saveSalaryMap(map: SalaryConfigMap): boolean {
  try {
    const ok = safeStorageSet(STORAGE_SALARY_KEY, JSON.stringify(map));
    if (!ok) {
      console.warn(
        "Nie udało się zapisać ustawień wypłaty w localStorage."
      );
    }
    return ok;
  } catch (err) {
    console.warn("Nie udało się zapisać ustawień wypłaty w localStorage:", err);
    return false;
  }
}

export function getPersonSalary(
  map: SalaryConfigMap,
  personName: string
): PersonSalaryConfig {
  return map[personName] ?? { hourlyRate: 0, bonuses: {} };
}

export function loadSalaryHidden(): boolean {
  return safeStorageGet(STORAGE_SALARY_HIDDEN_KEY) === "1";
}

export function saveSalaryHidden(hidden: boolean): void {
  safeStorageSet(STORAGE_SALARY_HIDDEN_KEY, hidden ? "1" : "0");
}

export interface SalaryCalculationResult {
  isConfigured: boolean;
  totalPay: number;
  overtimeHours: number;
  overtimePay: number;
  bonusPay: number;
  hourlyRate: number;
}

export function calculateEstimatedSalary(params: {
  config: PersonSalaryConfig;
  monthKey: string;
  baseHours: number;
  totalHours: number;
}): SalaryCalculationResult {
  const { config, monthKey, baseHours, totalHours } = params;
  const hourlyRate = Math.max(0, config.hourlyRate);
  const bonusPay = Math.max(0, config.bonuses[monthKey] ?? 0);
  const overtimeHours = roundHalfHour(totalHours - baseHours);
  const isConfigured = hourlyRate > 0 || bonusPay > 0;

  if (!isConfigured) {
    return {
      isConfigured: false,
      totalPay: 0,
      overtimeHours,
      overtimePay: 0,
      bonusPay: 0,
      hourlyRate: 0,
    };
  }

  const totalPay = Math.max(0, totalHours) * hourlyRate + bonusPay;
  const overtimePay =
    overtimeHours > 0 && hourlyRate > 0 ? overtimeHours * hourlyRate : 0;

  return {
    isConfigured: true,
    totalPay,
    overtimeHours,
    overtimePay,
    bonusPay,
    hourlyRate,
  };
}
