import { useCallback, useEffect, useMemo, useState } from "react";
import rawSchedule from "./data/grafik.json";
import type { ScheduleData } from "./types/schedule";
import {
  getDefaultDayIndex,
  getHoursWorkedUpTo,
  getNextWorkingSaturday,
} from "./utils/schedule";
import {
  closeWidgetWindow,
  isTauriRuntime,
  minimizeWidgetWindow,
  setWidgetExpandedSize,
  setWindowAlwaysOnTop,
} from "./utils/window";
import { TitleBar } from "./components/TitleBar";
import { TodayCard } from "./components/TodayCard";
import { CoworkersTimeline } from "./components/CoworkersTimeline";
import { UpcomingStrip } from "./components/UpcomingStrip";
import { FooterStats } from "./components/FooterStats";
import { MonthView } from "./components/MonthView";

const schedule = rawSchedule as ScheduleData;

const STORAGE_TRAINER_KEY = "grafik_trenerow_selected_trainer";
const STORAGE_THEME_KEY = "grafik_trenerow_theme";

function loadInitialTrainer(): string {
  try {
    const saved = localStorage.getItem(STORAGE_TRAINER_KEY);
    if (saved && schedule.trainers.some((t) => t.name === saved)) {
      return saved;
    }
  } catch {
    // ignore storage errors
  }
  return schedule.trainers[0]?.name ?? "Piotrak Kamil";
}

function loadInitialTheme(): "dark" | "light" {
  try {
    const saved = localStorage.getItem(STORAGE_THEME_KEY);
    if (saved === "light" || saved === "dark") return saved;
  } catch {
    // ignore storage errors
  }
  return "dark";
}

export function App() {
  const [selectedTrainer, setSelectedTrainer] = useState<string>(loadInitialTrainer);
  const [theme, setTheme] = useState<"dark" | "light">(loadInitialTheme);
  const [alwaysOnTop, setAlwaysOnTop] = useState<boolean>(false);
  const [expanded, setExpanded] = useState<boolean>(false);
  const [dayIndex, setDayIndex] = useState<number>(() =>
    getDefaultDayIndex(schedule)
  );

  const inTauri = useMemo(() => isTauriRuntime(), []);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_TRAINER_KEY, selectedTrainer);
    } catch {
      // ignore
    }
  }, [selectedTrainer]);

  useEffect(() => {
    const root = document.documentElement;
    if (theme === "dark") {
      root.classList.add("dark");
    } else {
      root.classList.remove("dark");
    }
    try {
      localStorage.setItem(STORAGE_THEME_KEY, theme);
    } catch {
      // ignore
    }
  }, [theme]);

  const handleToggleAlwaysOnTop = useCallback(() => {
    setAlwaysOnTop((prev) => {
      const next = !prev;
      void setWindowAlwaysOnTop(next);
      return next;
    });
  }, []);

  const handleToggleExpanded = useCallback(() => {
    setExpanded((prev) => {
      const next = !prev;
      void setWidgetExpandedSize(next);
      return next;
    });
  }, []);

  const handlePrevDay = useCallback(() => {
    setDayIndex((prev) => Math.max(0, prev - 1));
  }, []);

  const handleNextDay = useCallback(() => {
    setDayIndex((prev) => Math.min(schedule.days.length - 1, prev + 1));
  }, []);

  const handleJumpToDayNumber = useCallback((dayNum: number) => {
    const idx = schedule.days.findIndex((d) => d.day === dayNum);
    if (idx !== -1) setDayIndex(idx);
  }, []);

  useEffect(() => {
    function onKeyDown(e: KeyboardEvent) {
      if (e.key === "ArrowLeft") {
        handlePrevDay();
      } else if (e.key === "ArrowRight") {
        handleNextDay();
      }
    }
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [handlePrevDay, handleNextDay]);

  const trainerNames = useMemo(
    () => schedule.trainers.map((t) => t.name),
    []
  );

  const trainerSummary = useMemo(
    () =>
      schedule.trainers.find((t) => t.name === selectedTrainer) ??
      schedule.trainers[0],
    [selectedTrainer]
  );

  const currentDay = schedule.days[dayIndex];
  const currentShift = currentDay.shifts[selectedTrainer];

  const workedHours = useMemo(
    () => getHoursWorkedUpTo(schedule.days, selectedTrainer, dayIndex),
    [selectedTrainer, dayIndex]
  );

  const nextSaturday = useMemo(
    () => getNextWorkingSaturday(schedule.days, selectedTrainer, dayIndex),
    [selectedTrainer, dayIndex]
  );

  const widgetShell = (
    <div
      className={`flex flex-col overflow-hidden rounded-[16px] text-slate-900 transition-all duration-200 dark:text-slate-100 ${
        theme === "dark" ? "win11-glass-dark" : "win11-glass-light"
      } ${
        inTauri
          ? "h-screen w-screen"
          : expanded
          ? "h-[560px] w-[760px]"
          : "h-[500px] w-[360px]"
      }`}
    >
      <TitleBar
        inTauri={inTauri}
        trainers={schedule.trainers}
        selectedTrainer={selectedTrainer}
        onSelectTrainer={setSelectedTrainer}
        alwaysOnTop={alwaysOnTop}
        onToggleAlwaysOnTop={handleToggleAlwaysOnTop}
        theme={theme}
        onToggleTheme={() => setTheme((t) => (t === "dark" ? "light" : "dark"))}
        expanded={expanded}
        onToggleExpanded={handleToggleExpanded}
        onMinimize={() => void minimizeWidgetWindow()}
        onClose={() => void closeWidgetWindow()}
      />

      <main className="flex min-h-0 flex-1">
        {/* Lewy / główny panel dzienny */}
        <div
          className={`flex min-h-0 flex-col gap-2 p-2.5 ${
            expanded ? "w-[348px] shrink-0" : "w-full"
          }`}
        >
          <TodayCard
            dayEntry={currentDay}
            dayIndex={dayIndex}
            totalDays={schedule.days.length}
            shift={currentShift}
            onPrevDay={handlePrevDay}
            onNextDay={handleNextDay}
          />

          <CoworkersTimeline
            dayEntry={currentDay}
            selectedTrainer={selectedTrainer}
            trainerNames={trainerNames}
            primaryShift={currentShift}
          />

          <UpcomingStrip
            days={schedule.days}
            currentIndex={dayIndex}
            selectedTrainer={selectedTrainer}
            onSelectDayIndex={setDayIndex}
          />

          <FooterStats
            workedHours={workedHours}
            totalHours={trainerSummary.totalHours}
            daysOff={trainerSummary.daysOff}
            nextSaturday={nextSaturday}
            onJumpToDay={handleJumpToDayNumber}
          />
        </div>

        {/* Prawy panel: pełny widok miesiąca (po rozwinięciu) */}
        {expanded && (
          <MonthView
            meta={schedule.meta}
            days={schedule.days}
            selectedIndex={dayIndex}
            selectedTrainer={selectedTrainer}
            trainerSummary={trainerSummary}
            onSelectDayIndex={setDayIndex}
          />
        )}
      </main>
    </div>
  );

  if (inTauri) {
    return widgetShell;
  }

  // Tryb przeglądarkowy offline (np. GrafikWWA.html otwierany dwuklikiem z file://)
  return (
    <div
      className={`flex h-screen w-screen flex-col items-center justify-center overflow-auto p-4 transition-colors duration-300 ${
        theme === "dark"
          ? "bg-[radial-gradient(ellipse_at_top_left,_#1e293b_0%,_#0f172a_45%,_#050814_100%)]"
          : "bg-[radial-gradient(ellipse_at_top_left,_#dbeafe_0%,_#e2e8f0_50%,_#cbd5e1_100%)]"
      }`}
    >
      <div className="shrink-0">{widgetShell}</div>
    </div>
  );
}

export default App;
