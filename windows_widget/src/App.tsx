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

  if (inTauri) {
    return (
      <div
        className={`flex h-screen w-screen flex-col overflow-hidden rounded-[16px] text-slate-900 transition-all duration-200 dark:text-slate-100 ${
          theme === "dark" ? "win11-glass-dark" : "win11-glass-light"
        }`}
      >
        <TitleBar
          inTauri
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

          {expanded && (
            <MonthView
              inTauri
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
  }

  // Tryb przeglądarkowy offline (GrafikWWA.html / Edge --app): pełnoekranowy, elastyczny układ z płynnym przewijaniem
  return (
    <div
      className={`flex h-screen w-full flex-col text-slate-900 transition-colors duration-200 dark:text-slate-100 ${
        theme === "dark"
          ? "bg-[linear-gradient(160deg,_#151923_0%,_#0d111a_100%)]"
          : "bg-[linear-gradient(160deg,_#f8fafc_0%,_#edf2f7_100%)]"
      }`}
    >
      <TitleBar
        inTauri={false}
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

      <main className="min-h-0 flex-1 overflow-y-auto">
        <div
          className={`mx-auto flex min-h-full w-full ${
            expanded
              ? "max-w-5xl flex-col min-[720px]:flex-row"
              : "max-w-xl flex-col"
          }`}
        >
          {/* Lewy / główny panel dzienny */}
          <div
            className={`flex flex-col gap-2.5 p-2.5 sm:p-3.5 ${
              expanded
                ? "w-full shrink-0 min-[720px]:w-[348px] lg:w-[376px]"
                : "w-full flex-1"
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

          {/* Prawy / dolny panel: responsywny widok miesiąca */}
          {expanded && (
            <MonthView
              inTauri={false}
              meta={schedule.meta}
              days={schedule.days}
              selectedIndex={dayIndex}
              selectedTrainer={selectedTrainer}
              trainerSummary={trainerSummary}
              onSelectDayIndex={setDayIndex}
            />
          )}
        </div>
      </main>
    </div>
  );
}

export default App;
