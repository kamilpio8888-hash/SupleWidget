import { formatPaddedHour, roundHalfHour } from "../utils/schedule";

export const SLIDER_MIN_HOUR = 7;
export const SLIDER_MAX_HOUR = 22;
export const SLIDER_STEP = 0.5;

const SLIDER_TICKS = [7, 10, 13, 16, 19, 22];

interface DualRangeSliderProps {
  startHour: number;
  endHour: number;
  isModified: boolean;
  onChange: (nextStart: number, nextEnd: number) => void;
}

export function DualRangeSlider({
  startHour,
  endHour,
  isModified,
  onChange,
}: DualRangeSliderProps) {
  const span = SLIDER_MAX_HOUR - SLIDER_MIN_HOUR;

  // Zakres suwaka to 07:00 - 22:00 (jeśli ktoś w modalu ustawił np. 06:00 lub 23:00, zaciskamy wizualnie uchwyt)
  const clampedStart = Math.max(
    SLIDER_MIN_HOUR,
    Math.min(SLIDER_MAX_HOUR - SLIDER_STEP, roundHalfHour(startHour))
  );
  const clampedEnd = Math.max(
    clampedStart + SLIDER_STEP,
    Math.min(SLIDER_MAX_HOUR, roundHalfHour(endHour))
  );

  const startPct = ((clampedStart - SLIDER_MIN_HOUR) / span) * 100;
  const endPct = ((clampedEnd - SLIDER_MIN_HOUR) / span) * 100;

  const handleStartInput = (raw: number) => {
    const nextStart = Math.min(
      roundHalfHour(raw),
      roundHalfHour(clampedEnd - SLIDER_STEP)
    );
    onChange(nextStart, clampedEnd);
  };

  const handleEndInput = (raw: number) => {
    const nextEnd = Math.max(
      roundHalfHour(raw),
      roundHalfHour(clampedStart + SLIDER_STEP)
    );
    onChange(clampedStart, nextEnd);
  };

  // Gdy lewy uchwyt zbliża się do końca zakresu, podnosimy jego z-index, żeby nadal dało się go chwycić
  const startOnTop = clampedStart >= SLIDER_MAX_HOUR - 1.5;

  return (
    <div className="select-none pt-0.5">
      {/* Tor suwaka + 2 niezależne uchwyty */}
      <div className="relative flex h-[clamp(15px,2.3vh,20px)] items-center">
        {/* Tło toru */}
        <div className="h-[clamp(4px,0.75vh,6px)] w-full rounded-full bg-slate-900/[0.1] dark:bg-white/[0.12]" />

        {/* Aktywny pasek wybranego przedziału */}
        <div
          style={{
            left: `${startPct}%`,
            width: `${Math.max(0, endPct - startPct)}%`,
          }}
          className={`pointer-events-none absolute h-[clamp(4px,0.75vh,6px)] rounded-full transition-colors ${
            isModified
              ? "bg-gradient-to-r from-amber-500 to-amber-400 dark:from-amber-400 dark:to-amber-300"
              : "bg-gradient-to-r from-sky-500 to-cyan-400 dark:from-sky-400 dark:to-cyan-300"
          }`}
        />

        {/* Uchwyt Start (lewy) */}
        <input
          id="slider-shift-start"
          type="range"
          min={SLIDER_MIN_HOUR}
          max={SLIDER_MAX_HOUR}
          step={SLIDER_STEP}
          value={clampedStart}
          aria-label={`Godzina rozpoczęcia: ${formatPaddedHour(clampedStart)}`}
          onChange={(e) => handleStartInput(Number(e.target.value))}
          className={`dual-range-input absolute inset-x-0 top-0 h-[clamp(15px,2.3vh,20px)] w-full ${
            isModified ? "dual-range-modified" : ""
          } ${startOnTop ? "z-30" : "z-20"}`}
        />

        {/* Uchwyt Koniec (prawy) */}
        <input
          id="slider-shift-end"
          type="range"
          min={SLIDER_MIN_HOUR}
          max={SLIDER_MAX_HOUR}
          step={SLIDER_STEP}
          value={clampedEnd}
          aria-label={`Godzina zakończenia: ${formatPaddedHour(clampedEnd)}`}
          onChange={(e) => handleEndInput(Number(e.target.value))}
          className={`dual-range-input absolute inset-x-0 top-0 h-[clamp(15px,2.3vh,20px)] w-full ${
            isModified ? "dual-range-modified" : ""
          } ${startOnTop ? "z-20" : "z-30"}`}
        />
      </div>

      {/* Podziałka 07:00 - 22:00 */}
      <div className="relative mt-0.5 h-[clamp(11px,1.7vh,14px)] w-full">
        {SLIDER_TICKS.map((hour, idx) => {
          const pct = ((hour - SLIDER_MIN_HOUR) / span) * 100;
          const alignClass =
            idx === 0
              ? "translate-x-0"
              : idx === SLIDER_TICKS.length - 1
              ? "-translate-x-full"
              : "-translate-x-1/2";
          return (
            <span
              key={hour}
              style={{ left: `${pct}%` }}
              className={`absolute top-0 whitespace-nowrap text-[length:clamp(10.5px,1.6vmin,12px)] font-medium leading-none tabular-nums tracking-normal text-slate-600 dark:text-slate-300 ${alignClass}`}
            >
              {String(hour).padStart(2, "0")}:00
            </span>
          );
        })}
      </div>
    </div>
  );
}
