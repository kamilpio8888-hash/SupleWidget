import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type DragEvent,
} from "react";
import { createPortal } from "react-dom";
import {
  AlertCircle,
  CheckCircle2,
  FileSpreadsheet,
  PinOff,
  X,
} from "lucide-react";
import rawSchedule from "./data/grafik.json";
import type {
  OverridesMap,
  ScheduleData,
  TrainerSummary,
} from "./types/schedule";
import {
  clearCustomSchedule,
  loadCustomSchedule,
  parseScheduleFile,
  saveCustomSchedule,
} from "./utils/excelParser";
import {
  buildShiftString,
  computeEffectiveTrainerStats,
  getEffectiveHoursWorkedUpTo,
  getEffectiveShift,
  getOverrideForDay,
  isSameAsOriginal,
  loadOverrides,
  removeOverrideForDay,
  saveOverrides,
  setOverrideForDay,
} from "./utils/overrides";
import {
  formatHours,
  getDefaultDayIndex,
  getNextWorkingSaturday,
  roundHalfHour,
} from "./utils/schedule";
import {
  closeWidgetWindow,
  copyStylesToWindow,
  isDocumentPiPSupported,
  isTauriRuntime,
  minimizeWidgetWindow,
  setWidgetExpandedSize,
  setWindowAlwaysOnTop,
} from "./utils/window";
import {
  getPersonSalary,
  loadSalaryHidden,
  loadSalaryMap,
  saveSalaryHidden,
  saveSalaryMap,
  type PersonSalaryConfig,
  type SalaryConfigMap,
} from "./utils/salary";
import { TitleBar } from "./components/TitleBar";
import { TodayCard } from "./components/TodayCard";
import { CoworkersTimeline } from "./components/CoworkersTimeline";
import { UpcomingStrip } from "./components/UpcomingStrip";
import { FooterStats } from "./components/FooterStats";
import { SalaryCard } from "./components/SalaryCard";
import { SalaryModal } from "./components/SalaryModal";
import { MonthView } from "./components/MonthView";
import { ShiftEditorModal } from "./components/ShiftEditorModal";
import { useViewportScale } from "./hooks/useViewportScale";

const defaultSchedule = rawSchedule as ScheduleData;

const STORAGE_TRAINER_KEY = "grafik_trenerow_selected_trainer";
const STORAGE_THEME_KEY = "grafik_trenerow_theme";

interface ToastMessage {
  kind: "success" | "error";
  text: string;
}

function loadInitialSchedule(): { data: ScheduleData; isCustom: boolean } {
  const custom = loadCustomSchedule();
  if (custom) {
    return { data: custom, isCustom: true };
  }
  return { data: defaultSchedule, isCustom: false };
}

function loadInitialTrainer(scheduleData: ScheduleData): string {
  try {
    const saved = localStorage.getItem(STORAGE_TRAINER_KEY);
    if (saved && scheduleData.trainers.some((t) => t.name === saved)) {
      return saved;
    }
  } catch {
    // ignore storage errors
  }
  return scheduleData.trainers[0]?.name ?? "Piotrak Kamil";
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
  const initial = useMemo(() => loadInitialSchedule(), []);
  const [schedule, setSchedule] = useState<ScheduleData>(initial.data);
  const [isCustomData, setIsCustomData] = useState<boolean>(initial.isCustom);
  const [overrides, setOverrides] = useState<OverridesMap>(() =>
    loadOverrides()
  );
  const [salaryMap, setSalaryMap] = useState<SalaryConfigMap>(() =>
    loadSalaryMap()
  );
  const [salaryHidden, setSalaryHidden] = useState<boolean>(() =>
    loadSalaryHidden()
  );
  const [selectedTrainer, setSelectedTrainer] = useState<string>(() =>
    loadInitialTrainer(initial.data)
  );
  const [theme, setTheme] = useState<"dark" | "light">(loadInitialTheme);
  const [alwaysOnTop, setAlwaysOnTop] = useState<boolean>(false);
  const [pipWindow, setPipWindow] = useState<Window | null>(null);
  const [pipContainer, setPipContainer] = useState<HTMLElement | null>(null);
  const [expanded, setExpanded] = useState<boolean>(false);
  const [dayIndex, setDayIndex] = useState<number>(() =>
    getDefaultDayIndex(initial.data)
  );
  const [editorOpen, setEditorOpen] = useState<boolean>(false);
  const [salaryModalOpen, setSalaryModalOpen] = useState<boolean>(false);
  const [isDraggingFile, setIsDraggingFile] = useState<boolean>(false);
  const [toast, setToast] = useState<ToastMessage | null>(null);

  const dragDepthRef = useRef(0);
  const toastTimerRef = useRef<number | null>(null);
  const browserContentRef = useRef<HTMLDivElement>(null);

  const inTauri = useMemo(() => isTauriRuntime(), []);
  const isPinned = inTauri ? alwaysOnTop : pipWindow !== null;
  const activeBrowserWindow = pipWindow && !pipWindow.closed ? pipWindow : window;

  const viewportScale = useViewportScale({
    enabled: !inTauri,
    expanded,
    targetWindow: activeBrowserWindow,
    contentRef: browserContentRef,
  });

  const showToast = useCallback((nextToast: ToastMessage) => {
    setToast(nextToast);
    if (toastTimerRef.current !== null) {
      window.clearTimeout(toastTimerRef.current);
    }
    toastTimerRef.current = window.setTimeout(() => {
      setToast(null);
      toastTimerRef.current = null;
    }, 4500);
  }, []);

  useEffect(() => {
    return () => {
      if (toastTimerRef.current !== null) {
        window.clearTimeout(toastTimerRef.current);
      }
    };
  }, []);

  useEffect(() => {
    const title = `Grafik Trenerów — ${schedule.meta.month} ${schedule.meta.year}`;
    document.title = title;
    if (pipWindow && !pipWindow.closed) {
      pipWindow.document.title = title;
    }
  }, [schedule.meta.month, schedule.meta.year, pipWindow]);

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
    if (pipWindow && !pipWindow.closed) {
      pipWindow.document.documentElement.classList.toggle(
        "dark",
        theme === "dark"
      );
    }
    try {
      localStorage.setItem(STORAGE_THEME_KEY, theme);
    } catch {
      // ignore
    }
  }, [theme, pipWindow]);

  // Zamknij okno PiP przy zamykaniu głównej karty
  useEffect(() => {
    if (!pipWindow) return;
    const handleUnload = () => {
      try {
        if (!pipWindow.closed) pipWindow.close();
      } catch {
        // ignore
      }
    };
    window.addEventListener("pagehide", handleUnload);
    return () => window.removeEventListener("pagehide", handleUnload);
  }, [pipWindow]);

  const updateOverrides = useCallback(
    (updater: (prev: OverridesMap) => OverridesMap) => {
      setOverrides((prev) => {
        const next = updater(prev);
        saveOverrides(next);
        return next;
      });
    },
    []
  );

  const handleImportFile = useCallback(
    async (file: File) => {
      try {
        const parsed = await parseScheduleFile(file);
        saveCustomSchedule(parsed);
        setSchedule(parsed);
        setIsCustomData(true);
        setSelectedTrainer((prev) =>
          parsed.trainers.some((t) => t.name === prev)
            ? prev
            : parsed.trainers[0].name
        );
        setDayIndex(getDefaultDayIndex(parsed));
        setEditorOpen(false);
        setSalaryModalOpen(false);
        showToast({
          kind: "success",
          text: `Wczytano grafik: ${parsed.meta.month} ${parsed.meta.year} (${parsed.days.length} dni)`,
        });
      } catch (err) {
        const msg =
          err instanceof Error
            ? err.message
            : "Nie udało się odczytać pliku Excel.";
        showToast({ kind: "error", text: msg });
      }
    },
    [showToast]
  );

  const handleResetSchedule = useCallback(() => {
    clearCustomSchedule();
    setSchedule(defaultSchedule);
    setIsCustomData(false);
    setSelectedTrainer((prev) =>
      defaultSchedule.trainers.some((t) => t.name === prev)
        ? prev
        : defaultSchedule.trainers[0].name
    );
    setDayIndex(getDefaultDayIndex(defaultSchedule));
    setEditorOpen(false);
    setSalaryModalOpen(false);
    showToast({
      kind: "success",
      text: `Przywrócono domyślny grafik (${defaultSchedule.meta.month} ${defaultSchedule.meta.year})`,
    });
  }, [showToast]);

  const handleDragEnter = useCallback((e: DragEvent<HTMLDivElement>) => {
    e.preventDefault();
    e.stopPropagation();
    if (!e.dataTransfer.types.includes("Files")) return;
    dragDepthRef.current += 1;
    setIsDraggingFile(true);
  }, []);

  const handleDragOver = useCallback((e: DragEvent<HTMLDivElement>) => {
    e.preventDefault();
    e.stopPropagation();
    if (e.dataTransfer.types.includes("Files")) {
      e.dataTransfer.dropEffect = "copy";
    }
  }, []);

  const handleDragLeave = useCallback((e: DragEvent<HTMLDivElement>) => {
    e.preventDefault();
    e.stopPropagation();
    dragDepthRef.current = Math.max(0, dragDepthRef.current - 1);
    if (dragDepthRef.current === 0) {
      setIsDraggingFile(false);
    }
  }, []);

  const handleDrop = useCallback(
    (e: DragEvent<HTMLDivElement>) => {
      e.preventDefault();
      e.stopPropagation();
      dragDepthRef.current = 0;
      setIsDraggingFile(false);

      const file = e.dataTransfer.files?.[0];
      if (file) {
        void handleImportFile(file);
      }
    },
    [handleImportFile]
  );

  const handleToggleAlwaysOnTop = useCallback(async () => {
    if (inTauri) {
      setAlwaysOnTop((prev) => {
        const next = !prev;
        void setWindowAlwaysOnTop(next);
        return next;
      });
      return;
    }

    // Tryb przeglądarkowy: Document Picture-in-Picture (Zawsze na wierzchu)
    if (pipWindow && !pipWindow.closed) {
      pipWindow.close();
      setPipContainer(null);
      setPipWindow(null);
      return;
    }

    if (!isDocumentPiPSupported() || !window.documentPictureInPicture) {
      showToast({
        kind: "error",
        text: "Twoja przeglądarka nie obsługuje Document Picture-in-Picture (użyj Chrome lub Edge).",
      });
      return;
    }

    try {
      const win = await window.documentPictureInPicture.requestWindow({
        width: 380,
        height: 520,
      });

      win.document.title = document.title;
      win.document.documentElement.lang = "pl";
      win.document.documentElement.classList.toggle("dark", theme === "dark");
      copyStylesToWindow(document, win.document);

      win.document.body.className =
        "m-0 p-0 bg-transparent select-none antialiased";
      const mountEl = win.document.createElement("div");
      mountEl.id = "pip-root";
      mountEl.style.width = "100%";
      mountEl.style.height = "100%";
      win.document.body.appendChild(mountEl);

      win.addEventListener("pagehide", () => {
        setPipContainer(null);
        setPipWindow(null);
      });

      setPipWindow(win);
      setPipContainer(mountEl);
    } catch (err) {
      const msg =
        err instanceof Error
          ? err.message
          : "Nie udało się otworzyć okna Picture-in-Picture.";
      showToast({ kind: "error", text: msg });
    }
  }, [inTauri, pipWindow, theme, showToast]);

  const handleToggleExpanded = useCallback(() => {
    setExpanded((prev) => {
      const next = !prev;
      void setWidgetExpandedSize(next, pipWindow);
      return next;
    });
  }, [pipWindow]);

  const handlePrevDay = useCallback(() => {
    setDayIndex((prev) => Math.max(0, prev - 1));
  }, []);

  const handleNextDay = useCallback(() => {
    setDayIndex((prev) => Math.min(schedule.days.length - 1, prev + 1));
  }, [schedule.days.length]);

  const handleJumpToDayNumber = useCallback(
    (dayNum: number) => {
      const idx = schedule.days.findIndex((d) => d.day === dayNum);
      if (idx !== -1) setDayIndex(idx);
    },
    [schedule.days]
  );

  useEffect(() => {
    const targetWin = pipWindow && !pipWindow.closed ? pipWindow : window;
    function onKeyDown(e: KeyboardEvent) {
      if (editorOpen || salaryModalOpen) return;
      const target = e.target as HTMLElement | null;
      if (
        target &&
        (target.tagName === "INPUT" ||
          target.tagName === "TEXTAREA" ||
          target.tagName === "SELECT")
      ) {
        return;
      }
      if (e.key === "ArrowLeft") {
        handlePrevDay();
      } else if (e.key === "ArrowRight") {
        handleNextDay();
      }
    }
    targetWin.addEventListener("keydown", onKeyDown);
    return () => targetWin.removeEventListener("keydown", onKeyDown);
  }, [editorOpen, salaryModalOpen, pipWindow, handlePrevDay, handleNextDay]);

  const trainerNames = useMemo(
    () => schedule.trainers.map((t) => t.name),
    [schedule.trainers]
  );

  const activeTrainer = trainerNames.includes(selectedTrainer)
    ? selectedTrainer
    : trainerNames[0];

  const baseTrainerSummary = useMemo(
    () =>
      schedule.trainers.find((t) => t.name === activeTrainer) ??
      schedule.trainers[0],
    [schedule.trainers, activeTrainer]
  );

  const effectiveStats = useMemo(
    () =>
      computeEffectiveTrainerStats(
        schedule.days,
        activeTrainer,
        overrides,
        baseTrainerSummary.totalHours
      ),
    [schedule.days, activeTrainer, overrides, baseTrainerSummary.totalHours]
  );

  const effectiveTrainerSummary: TrainerSummary = useMemo(
    () => ({
      ...baseTrainerSummary,
      totalHours: effectiveStats.totalHours,
      daysOff: effectiveStats.daysOff,
      workingDays: effectiveStats.workingDays,
    }),
    [baseTrainerSummary, effectiveStats]
  );

  const safeDayIndex = Math.min(dayIndex, schedule.days.length - 1);
  // Oryginalny, niemutowany obiekt dnia z grafiku
  const currentDay = schedule.days[safeDayIndex];
  const originalShift = currentDay.shifts[activeTrainer];
  const currentShift = getEffectiveShift(currentDay, activeTrainer, overrides);
  const currentOverride = getOverrideForDay(
    overrides,
    activeTrainer,
    currentDay.date
  );

  const workedHours = useMemo(
    () =>
      getEffectiveHoursWorkedUpTo(
        schedule.days,
        activeTrainer,
        overrides,
        safeDayIndex
      ),
    [schedule.days, activeTrainer, overrides, safeDayIndex]
  );

  const nextSaturday = useMemo(
    () =>
      getNextWorkingSaturday(
        schedule.days,
        activeTrainer,
        safeDayIndex,
        (d, person) => getEffectiveShift(d, person, overrides)
      ),
    [schedule.days, activeTrainer, overrides, safeDayIndex]
  );

  const saveDayOverride = useCallback(
    (startHour: number | null, endHour: number | null, note: string) => {
      const dateKey = currentDay.date;
      const cleanNote = note.trim();

      if (isSameAsOriginal(startHour, endHour, originalShift, cleanNote)) {
        updateOverrides((prev) =>
          removeOverrideForDay(prev, activeTrainer, dateKey)
        );
        return;
      }

      const isOff =
        startHour === null || endHour === null || endHour <= startHour;
      const shiftStr = isOff ? "WOLNE" : buildShiftString(startHour, endHour);
      const hours = isOff ? 0 : roundHalfHour(endHour - startHour);

      updateOverrides((prev) =>
        setOverrideForDay(prev, activeTrainer, dateKey, {
          shift: shiftStr,
          hours,
          originalShift: originalShift.raw,
          originalHours: originalShift.hours,
          note: cleanNote,
        })
      );
    },
    [currentDay.date, originalShift, activeTrainer, updateOverrides]
  );

  const handleSliderChange = useCallback(
    (nextStart: number, nextEnd: number) => {
      const existingNote = currentOverride?.note ?? "";
      saveDayOverride(nextStart, nextEnd, existingNote);
    },
    [currentOverride, saveDayOverride]
  );

  const handleAddDefaultShift = useCallback(() => {
    const existingNote = currentOverride?.note ?? "";
    saveDayOverride(8, 16, existingNote);
  }, [currentOverride, saveDayOverride]);

  const handleSaveEditor = useCallback(
    (payload: {
      startHour: number | null;
      endHour: number | null;
      note: string;
    }) => {
      saveDayOverride(payload.startHour, payload.endHour, payload.note);
      setEditorOpen(false);
      const hours =
        payload.startHour === null || payload.endHour === null
          ? 0
          : roundHalfHour(payload.endHour - payload.startHour);
      showToast({
        kind: "success",
        text: `Zapisano zmianę: ${
          payload.startHour === null || payload.endHour === null
            ? "WOLNE"
            : `${buildShiftString(payload.startHour, payload.endHour)} (${formatHours(hours)}h)`
        }`,
      });
    },
    [saveDayOverride, showToast]
  );

  const handleRestoreDay = useCallback(() => {
    const dateKey = currentDay.date;
    updateOverrides((prev) =>
      removeOverrideForDay(prev, activeTrainer, dateKey)
    );
    setEditorOpen(false);
    showToast({
      kind: "success",
      text: `Przywrócono grafik bazowy (${originalShift.raw})`,
    });
  }, [activeTrainer, currentDay.date, originalShift.raw, updateOverrides, showToast]);

  const activeSalaryConfig = useMemo(
    () => getPersonSalary(salaryMap, activeTrainer),
    [salaryMap, activeTrainer]
  );

  const handleSaveSalaryConfig = useCallback(
    (nextConfig: PersonSalaryConfig) => {
      setSalaryMap((prev) => {
        const nextMap: SalaryConfigMap = {
          ...prev,
          [activeTrainer]: nextConfig,
        };
        saveSalaryMap(nextMap);
        return nextMap;
      });
      setSalaryModalOpen(false);
      showToast({
        kind: "success",
        text: "Zapisano stawkę i premię",
      });
    },
    [activeTrainer, showToast]
  );

  const handleToggleSalaryHidden = useCallback(() => {
    setSalaryHidden((prev) => {
      const next = !prev;
      saveSalaryHidden(next);
      return next;
    });
  }, []);

  const activeModalScale = inTauri ? 1 : viewportScale.scale;

  const editorModal = editorOpen && (
    <ShiftEditorModal
      meta={schedule.meta}
      dayEntry={currentDay}
      currentShift={currentShift}
      originalShift={originalShift}
      existingOverride={currentOverride}
      scale={activeModalScale}
      onSave={handleSaveEditor}
      onRestore={handleRestoreDay}
      onClose={() => setEditorOpen(false)}
    />
  );

  const salaryModal = salaryModalOpen && (
    <SalaryModal
      meta={schedule.meta}
      selectedTrainer={activeTrainer}
      totalHours={effectiveStats.totalHours}
      config={activeSalaryConfig}
      scale={activeModalScale}
      onSave={handleSaveSalaryConfig}
      onClose={() => setSalaryModalOpen(false)}
    />
  );

  const dragOverlay = isDraggingFile && (
    <div
      id="dropzone-overlay"
      className="pointer-events-none fixed inset-0 z-50 flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-md transition-opacity"
    >
      <div className="flex max-w-xs flex-col items-center rounded-2xl border-2 border-dashed border-sky-400/80 bg-slate-900/90 px-6 py-6 text-center shadow-2xl">
        <div className="flex h-11 w-11 items-center justify-center rounded-xl bg-sky-500/20 text-sky-300 ring-1 ring-sky-400/35">
          <FileSpreadsheet className="h-5 w-5" />
        </div>
        <p className="mt-3 text-sm font-semibold text-white">
          Upuść plik .xlsx z grafikiem, aby zaktualizować
        </p>
        <p className="mt-1 text-[11px] text-slate-400">
          Arkusz „Trenerzy” • Zapis lokalny w przeglądarce
        </p>
      </div>
    </div>
  );

  const toastBanner = toast && (
    <div
      role="status"
      aria-live="polite"
      className={`fixed bottom-3 left-1/2 z-40 flex max-w-[calc(100%-24px)] -translate-x-1/2 items-center gap-2 rounded-xl border px-3 py-2 text-xs font-medium shadow-xl backdrop-blur-xl ${
        toast.kind === "success"
          ? "border-emerald-500/35 bg-emerald-950/90 text-emerald-200"
          : "border-rose-500/35 bg-rose-950/90 text-rose-200"
      }`}
    >
      {toast.kind === "success" ? (
        <CheckCircle2 className="h-4 w-4 shrink-0 text-emerald-400" />
      ) : (
        <AlertCircle className="h-4 w-4 shrink-0 text-rose-400" />
      )}
      <span className="truncate">{toast.text}</span>
      <button
        type="button"
        onClick={() => setToast(null)}
        className="ml-1 rounded p-0.5 opacity-70 hover:opacity-100"
        title="Zamknij powiadomienie"
      >
        <X className="h-3.5 w-3.5" />
      </button>
    </div>
  );

  if (inTauri) {
    return (
      <div
        onDragEnter={handleDragEnter}
        onDragOver={handleDragOver}
        onDragLeave={handleDragLeave}
        onDrop={handleDrop}
        className={`relative flex h-screen w-screen flex-col overflow-hidden rounded-[16px] text-slate-900 transition-all duration-200 dark:text-slate-100 ${
          theme === "dark" ? "win11-glass-dark" : "win11-glass-light"
        }`}
      >
        <TitleBar
          inTauri
          meta={schedule.meta}
          isCustomData={isCustomData}
          trainers={schedule.trainers}
          selectedTrainer={activeTrainer}
          onSelectTrainer={setSelectedTrainer}
          onUploadFile={(f) => void handleImportFile(f)}
          onResetSchedule={handleResetSchedule}
          alwaysOnTop={isPinned}
          onToggleAlwaysOnTop={() => void handleToggleAlwaysOnTop()}
          theme={theme}
          onToggleTheme={() => setTheme((t) => (t === "dark" ? "light" : "dark"))}
          expanded={expanded}
          onToggleExpanded={handleToggleExpanded}
          onMinimize={() => void minimizeWidgetWindow()}
          onClose={() => void closeWidgetWindow()}
        />

        <main className="flex min-h-0 flex-1">
          <div
            className={`flex min-h-0 flex-col gap-2 overflow-y-auto p-2.5 ${
              expanded ? "w-[348px] shrink-0" : "w-full"
            }`}
          >
            <TodayCard
              meta={schedule.meta}
              selectedTrainer={activeTrainer}
              dayEntry={currentDay}
              dayIndex={safeDayIndex}
              totalDays={schedule.days.length}
              shift={currentShift}
              originalShift={originalShift}
              override={currentOverride}
              onPrevDay={handlePrevDay}
              onNextDay={handleNextDay}
              onSliderChange={handleSliderChange}
              onAddDefaultShift={handleAddDefaultShift}
              onRestoreDay={handleRestoreDay}
              onOpenEditor={() => setEditorOpen(true)}
            />

            <CoworkersTimeline
              dayEntry={currentDay}
              selectedTrainer={activeTrainer}
              trainerNames={trainerNames}
              overrides={overrides}
            />

            <UpcomingStrip
              monthNumber={schedule.meta.monthNumber}
              days={schedule.days}
              currentIndex={safeDayIndex}
              selectedTrainer={activeTrainer}
              overrides={overrides}
              onSelectDayIndex={setDayIndex}
            />

            <FooterStats
              meta={schedule.meta}
              isCustomData={isCustomData}
              workedHours={workedHours}
              baseHours={baseTrainerSummary.totalHours}
              totalHours={effectiveStats.totalHours}
              monthDeltaHours={effectiveStats.deltaHours}
              daysOff={effectiveStats.daysOff}
              nextSaturday={nextSaturday}
              onJumpToDay={handleJumpToDayNumber}
              onResetSchedule={handleResetSchedule}
            />

            <SalaryCard
              meta={schedule.meta}
              baseHours={baseTrainerSummary.totalHours}
              totalHours={effectiveStats.totalHours}
              config={activeSalaryConfig}
              hidden={salaryHidden}
              onToggleHidden={handleToggleSalaryHidden}
              onOpenSettings={() => setSalaryModalOpen(true)}
            />
          </div>

          {expanded && (
            <MonthView
              inTauri
              meta={schedule.meta}
              days={schedule.days}
              selectedIndex={safeDayIndex}
              selectedTrainer={activeTrainer}
              trainerSummary={effectiveTrainerSummary}
              monthDeltaHours={effectiveStats.deltaHours}
              overrides={overrides}
              onSelectDayIndex={setDayIndex}
            />
          )}
        </main>

        {editorModal}
        {salaryModal}
        {dragOverlay}
        {toastBanner}
      </div>
    );
  }

  // Tryb przeglądarkowy offline (GrafikWWA.html / Edge --app / Document PiP)
  // Zawartość naturalnej wielkości mierzona przez ResizeObserver i proporcjonalnie skalowana w obu osiach.
  const browserContent = (
    <div
      ref={browserContentRef}
      style={{ width: `${viewportScale.baseWidth}px` }}
      className="flex flex-col"
    >
      <TitleBar
        inTauri={false}
        meta={schedule.meta}
        isCustomData={isCustomData}
        trainers={schedule.trainers}
        selectedTrainer={activeTrainer}
        onSelectTrainer={setSelectedTrainer}
        onUploadFile={(f) => void handleImportFile(f)}
        onResetSchedule={handleResetSchedule}
        alwaysOnTop={isPinned}
        onToggleAlwaysOnTop={() => void handleToggleAlwaysOnTop()}
        theme={theme}
        onToggleTheme={() => setTheme((t) => (t === "dark" ? "light" : "dark"))}
        expanded={expanded}
        onToggleExpanded={handleToggleExpanded}
        onMinimize={() => void minimizeWidgetWindow()}
        onClose={() => void closeWidgetWindow()}
      />

      <main className="w-full">
        <div
          className={
            expanded
              ? "flex w-full flex-row items-stretch"
              : "flex w-full flex-col"
          }
        >
          {/* Lewy / główny panel dzienny */}
          <div
            className={`flex flex-col gap-2.5 p-3 ${
              expanded ? "w-[356px] shrink-0" : "w-full"
            }`}
          >
            <TodayCard
              meta={schedule.meta}
              selectedTrainer={activeTrainer}
              dayEntry={currentDay}
              dayIndex={safeDayIndex}
              totalDays={schedule.days.length}
              shift={currentShift}
              originalShift={originalShift}
              override={currentOverride}
              onPrevDay={handlePrevDay}
              onNextDay={handleNextDay}
              onSliderChange={handleSliderChange}
              onAddDefaultShift={handleAddDefaultShift}
              onRestoreDay={handleRestoreDay}
              onOpenEditor={() => setEditorOpen(true)}
            />

            <CoworkersTimeline
              dayEntry={currentDay}
              selectedTrainer={activeTrainer}
              trainerNames={trainerNames}
              overrides={overrides}
            />

            <UpcomingStrip
              monthNumber={schedule.meta.monthNumber}
              days={schedule.days}
              currentIndex={safeDayIndex}
              selectedTrainer={activeTrainer}
              overrides={overrides}
              onSelectDayIndex={setDayIndex}
            />

            <FooterStats
              meta={schedule.meta}
              isCustomData={isCustomData}
              workedHours={workedHours}
              baseHours={baseTrainerSummary.totalHours}
              totalHours={effectiveStats.totalHours}
              monthDeltaHours={effectiveStats.deltaHours}
              daysOff={effectiveStats.daysOff}
              nextSaturday={nextSaturday}
              onJumpToDay={handleJumpToDayNumber}
              onResetSchedule={handleResetSchedule}
            />

            <SalaryCard
              meta={schedule.meta}
              baseHours={baseTrainerSummary.totalHours}
              totalHours={effectiveStats.totalHours}
              config={activeSalaryConfig}
              hidden={salaryHidden}
              onToggleHidden={handleToggleSalaryHidden}
              onOpenSettings={() => setSalaryModalOpen(true)}
            />
          </div>

          {/* Prawy panel: widok miesiąca skalowany razem z widgetem */}
          {expanded && (
            <MonthView
              inTauri={false}
              meta={schedule.meta}
              days={schedule.days}
              selectedIndex={safeDayIndex}
              selectedTrainer={activeTrainer}
              trainerSummary={effectiveTrainerSummary}
              monthDeltaHours={effectiveStats.deltaHours}
              overrides={overrides}
              onSelectDayIndex={setDayIndex}
            />
          )}
        </div>
      </main>
    </div>
  );

  const browserWidget = (
    <div
      onDragEnter={handleDragEnter}
      onDragOver={handleDragOver}
      onDragLeave={handleDragLeave}
      onDrop={handleDrop}
      className={`relative flex h-screen w-screen flex-col items-center justify-start text-slate-900 transition-colors duration-200 dark:text-slate-100 ${
        viewportScale.needsScroll ? "overflow-auto" : "overflow-hidden"
      } ${
        theme === "dark"
          ? "bg-[linear-gradient(160deg,_#151923_0%,_#0d111a_100%)]"
          : "bg-[linear-gradient(160deg,_#f8fafc_0%,_#edf2f7_100%)]"
      }`}
    >
      {viewportScale.supportsZoom ? (
        <div
          id="widget-scale-stage"
          data-viewport-scale={viewportScale.scale}
          style={
            viewportScale.scale < 0.999
              ? { zoom: viewportScale.scale }
              : undefined
          }
          className="shrink-0"
        >
          {browserContent}
        </div>
      ) : (
        <div
          id="widget-scale-stage"
          data-viewport-scale={viewportScale.scale}
          style={{
            width: `${viewportScale.baseWidth * viewportScale.scale}px`,
            height:
              viewportScale.naturalHeight > 0
                ? `${viewportScale.naturalHeight * viewportScale.scale}px`
                : undefined,
          }}
          className="relative shrink-0"
        >
          <div
            style={{
              width: `${viewportScale.baseWidth}px`,
              transform: `scale(${viewportScale.scale})`,
              transformOrigin: "top left",
            }}
          >
            {browserContent}
          </div>
        </div>
      )}

      {editorModal}
      {salaryModal}
      {dragOverlay}
      {toastBanner}
    </div>
  );

  if (pipContainer && pipWindow && !pipWindow.closed) {
    return (
      <>
        <div
          className={`flex h-screen w-full items-center justify-center p-4 text-slate-900 dark:text-slate-100 ${
            theme === "dark"
              ? "bg-[linear-gradient(160deg,_#151923_0%,_#0d111a_100%)]"
              : "bg-[linear-gradient(160deg,_#f8fafc_0%,_#edf2f7_100%)]"
          }`}
        >
          <div className="glass-card flex max-w-xs flex-col items-center rounded-2xl px-6 py-6 text-center">
            <div className="flex h-10 w-10 items-center justify-center rounded-xl bg-sky-500/15 text-sky-600 ring-1 ring-sky-500/25 dark:bg-sky-400/15 dark:text-sky-300">
              <PinOff className="h-5 w-5" />
            </div>
            <h2 className="mt-3 text-sm font-bold text-slate-900 dark:text-white">
              Widget przypięty na wierzchu
            </h2>
            <p className="mt-1 text-xs text-slate-500 dark:text-slate-400">
              Grafik działa teraz w pływającym oknie Picture-in-Picture nad innymi aplikacjami.
            </p>
            <button
              id="btn-return-from-pip"
              type="button"
              onClick={() => void handleToggleAlwaysOnTop()}
              className="mt-4 inline-flex items-center gap-1.5 rounded-lg bg-sky-500 px-3.5 py-2 text-xs font-semibold text-white transition-colors hover:bg-sky-600 dark:bg-sky-400 dark:text-slate-950 dark:hover:bg-sky-300"
            >
              <PinOff className="h-3.5 w-3.5" />
              Przywróć do tego okna
            </button>
          </div>
        </div>
        {createPortal(browserWidget, pipContainer)}
      </>
    );
  }

  return browserWidget;
}

export default App;
