import {
  useCallback,
  useEffect,
  useMemo,
  useRef,
  useState,
  type DragEvent,
} from "react";
import {
  AlertCircle,
  CheckCircle2,
  FileSpreadsheet,
  RotateCcw,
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
  safeStorageGet,
  safeStorageRemove,
  safeStorageSet,
} from "./utils/storage";
import {
  closeWidgetWindow,
  isTauriRuntime,
  minimizeWidgetWindow,
  setWidgetExpandedSize,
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

const defaultSchedule = rawSchedule as ScheduleData;

const STORAGE_SELECTED_PERSON_KEY = "grafik_wwa_selected_person_v1";
const LEGACY_STORAGE_TRAINER_KEY = "grafik_trenerow_selected_trainer";
const STORAGE_THEME_KEY = "grafik_trenerow_theme";

interface ToastMessage {
  kind: "success" | "error";
  text: string;
}

interface ImportedFileMeta {
  fileName: string;
  importedAt: string;
}

function formatImportedAt(iso: string): string | null {
  if (!iso) return null;
  const parsed = new Date(iso);
  if (Number.isNaN(parsed.getTime())) return null;
  try {
    return parsed.toLocaleString("pl-PL", {
      day: "2-digit",
      month: "2-digit",
      year: "numeric",
      hour: "2-digit",
      minute: "2-digit",
    });
  } catch {
    return null;
  }
}

function loadInitialSchedule(): {
  data: ScheduleData;
  importedMeta: ImportedFileMeta | null;
} {
  const custom = loadCustomSchedule();
  if (custom) {
    return {
      data: custom.schedule,
      importedMeta: {
        fileName: custom.fileName,
        importedAt: custom.importedAt,
      },
    };
  }
  return { data: defaultSchedule, importedMeta: null };
}

function loadInitialTrainer(scheduleData: ScheduleData): string {
  const saved = safeStorageGet(STORAGE_SELECTED_PERSON_KEY);
  if (saved && scheduleData.trainers.some((t) => t.name === saved)) {
    return saved;
  }

  // Jednorazowa migracja ze starszego klucza (jeśli istnieje)
  const legacySaved = safeStorageGet(LEGACY_STORAGE_TRAINER_KEY);
  if (legacySaved && scheduleData.trainers.some((t) => t.name === legacySaved)) {
    safeStorageSet(STORAGE_SELECTED_PERSON_KEY, legacySaved);
    safeStorageRemove(LEGACY_STORAGE_TRAINER_KEY);
    return legacySaved;
  }

  return scheduleData.trainers[0]?.name ?? "";
}

function loadInitialTheme(): "dark" | "light" {
  const saved = safeStorageGet(STORAGE_THEME_KEY);
  if (saved === "light" || saved === "dark") return saved;
  return "dark";
}

export function App() {
  const initial = useMemo(() => loadInitialSchedule(), []);
  const [schedule, setSchedule] = useState<ScheduleData>(initial.data);
  const [importedMeta, setImportedMeta] = useState<ImportedFileMeta | null>(
    initial.importedMeta
  );
  const isCustomData = importedMeta !== null;
  const importedAtLabel = useMemo(
    () => (importedMeta ? formatImportedAt(importedMeta.importedAt) : null),
    [importedMeta]
  );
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
  const [expanded, setExpanded] = useState<boolean>(false);
  const [dayIndex, setDayIndex] = useState<number>(() =>
    getDefaultDayIndex(initial.data)
  );
  const [editorOpen, setEditorOpen] = useState<boolean>(false);
  const [salaryModalOpen, setSalaryModalOpen] = useState<boolean>(false);
  const [isDraggingFile, setIsDraggingFile] = useState<boolean>(false);
  const [toast, setToast] = useState<ToastMessage | null>(null);
  const [now, setNow] = useState<Date>(() => new Date());

  const dragDepthRef = useRef(0);
  const toastTimerRef = useRef<number | null>(null);

  const inTauri = useMemo(() => isTauriRuntime(), []);

  useEffect(() => {
    const timer = window.setInterval(() => {
      setNow(new Date());
    }, 60_000);
    return () => window.clearInterval(timer);
  }, []);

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
    document.title = `Grafik Trenerów — ${schedule.meta.month} ${schedule.meta.year}`;
  }, [schedule.meta.month, schedule.meta.year]);

  useEffect(() => {
    if (!selectedTrainer) return;
    safeStorageSet(STORAGE_SELECTED_PERSON_KEY, selectedTrainer);
    safeStorageRemove(LEGACY_STORAGE_TRAINER_KEY);
  }, [selectedTrainer]);

  useEffect(() => {
    const root = document.documentElement;
    if (theme === "dark") {
      root.classList.add("dark");
    } else {
      root.classList.remove("dark");
    }
    const metaTheme = document.querySelector<HTMLMetaElement>(
      'meta[name="theme-color"]'
    );
    if (metaTheme) {
      metaTheme.content = theme === "dark" ? "#0b111b" : "#f1f5f9";
    }
    safeStorageSet(STORAGE_THEME_KEY, theme);
  }, [theme]);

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
        const { ok, record } = saveCustomSchedule(parsed, file.name);
        setSchedule(parsed);
        setImportedMeta({
          fileName: record.fileName,
          importedAt: record.importedAt,
        });
        // Zachowaj wybraną osobę, jeśli nadal występuje w nowym grafiku; w przeciwnym razie pierwsza z listy
        setSelectedTrainer((prev) =>
          parsed.trainers.some((t) => t.name === prev)
            ? prev
            : parsed.trainers[0]?.name ?? ""
        );
        setDayIndex(getDefaultDayIndex(parsed));
        setEditorOpen(false);
        setSalaryModalOpen(false);
        showToast({
          kind: "success",
          text: ok
            ? `Wczytano grafik: ${parsed.meta.month} ${parsed.meta.year} (${parsed.days.length} dni)`
            : `Wczytano ${parsed.meta.month} ${parsed.meta.year} (tylko na tę sesję — przeglądarka ogranicza zapis)`,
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
    setImportedMeta(null);
    setSelectedTrainer((prev) =>
      defaultSchedule.trainers.some((t) => t.name === prev)
        ? prev
        : defaultSchedule.trainers[0]?.name ?? ""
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
  }, [schedule.days.length]);

  const handleJumpToDayNumber = useCallback(
    (dayNum: number) => {
      const idx = schedule.days.findIndex((d) => d.day === dayNum);
      if (idx !== -1) setDayIndex(idx);
    },
    [schedule.days]
  );

  useEffect(() => {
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
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [editorOpen, salaryModalOpen, handlePrevDay, handleNextDay]);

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

  const editorModal = editorOpen && (
    <ShiftEditorModal
      meta={schedule.meta}
      dayEntry={currentDay}
      currentShift={currentShift}
      originalShift={originalShift}
      existingOverride={currentOverride}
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
      onSave={handleSaveSalaryConfig}
      onClose={() => setSalaryModalOpen(false)}
    />
  );

  const dragOverlay = isDraggingFile && (
    <div
      id="dropzone-overlay"
      className="pointer-events-none fixed inset-0 z-50 flex items-center justify-center bg-slate-950/72 p-4 backdrop-blur-md transition-opacity duration-150"
    >
      <div className="flex h-full max-h-[calc(100%-8px)] w-full flex-col items-center justify-center rounded-2xl border-2 border-dashed border-cyan-400/85 bg-slate-900/55 px-6 py-6 text-center shadow-[inset_0_0_40px_rgba(34,211,238,0.12),0_0_32px_rgba(34,211,238,0.28)]">
        <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-cyan-500/20 text-cyan-300 shadow-[0_0_20px_rgba(34,211,238,0.35)] ring-1 ring-cyan-400/45">
          <FileSpreadsheet className="h-6 w-6" />
        </div>
        <p className="mt-3 text-[length:var(--text-base)] font-bold text-white">
          Upuść plik Excela (.xlsx), aby wczytać grafik
        </p>
        <p className="mt-1 text-[length:var(--text-xs)] text-cyan-200/80">
          Arkusz „Trenerzy” • Zapis lokalny w przeglądarce
        </p>
      </div>
    </div>
  );

  // Subtelne światło w tle (ambient glow) reagujące na typ zmiany wybranego dnia
  const ambientGlowBackground = (() => {
    const dark = theme === "dark";
    switch (currentShift.type) {
      case "morning":
      case "full":
        return dark
          ? "radial-gradient(ellipse 80% 44% at 50% 6%, rgba(56, 189, 248, 0.2), transparent 72%)"
          : "radial-gradient(ellipse 80% 44% at 50% 6%, rgba(14, 165, 233, 0.14), transparent 72%)";
      case "afternoon":
        return dark
          ? "radial-gradient(ellipse 80% 44% at 50% 6%, rgba(251, 191, 36, 0.18), transparent 72%)"
          : "radial-gradient(ellipse 80% 44% at 50% 6%, rgba(245, 158, 11, 0.14), transparent 72%)";
      case "saturday":
        return dark
          ? "radial-gradient(ellipse 80% 44% at 50% 6%, rgba(52, 211, 153, 0.18), transparent 72%)"
          : "radial-gradient(ellipse 80% 44% at 50% 6%, rgba(16, 185, 129, 0.13), transparent 72%)";
      case "off":
      default:
        return dark
          ? "radial-gradient(ellipse 80% 44% at 50% 6%, rgba(100, 116, 139, 0.16), transparent 72%)"
          : "radial-gradient(ellipse 80% 44% at 50% 6%, rgba(100, 116, 139, 0.1), transparent 72%)";
    }
  })();

  const ambientGlowLayer = (
    <div
      id="ambient-glow-bg"
      data-shift-type={currentShift.type}
      aria-hidden="true"
      style={{ background: ambientGlowBackground }}
      className="pointer-events-none absolute inset-0 z-0 transition-all duration-300"
    />
  );

  const toastBanner = toast && (
    <div
      role="status"
      aria-live="polite"
      className={`fixed bottom-2.5 left-1/2 z-40 flex max-w-[calc(100%-20px)] -translate-x-1/2 items-center gap-2 rounded-xl border px-3 py-1.5 text-[length:var(--text-xs)] font-medium shadow-xl backdrop-blur-xl ${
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

  const mainPanels = (
    <main
      className={`widget-scroll-safe relative z-10 flex min-h-0 min-w-0 flex-1 w-full ${
        expanded ? "flex-col min-[680px]:flex-row max-[679px]:overflow-y-auto" : "flex-col"
      }`}
    >
      {/* Lewy / główny panel dzienny — równomiernie wypełnia całą wysokość okna */}
      <div
        style={{
          padding: "var(--pad-shell)",
          gap: "var(--gap-main)",
        }}
        className={`flex min-h-0 min-w-0 flex-col justify-between ${
          expanded
            ? "w-full shrink-0 min-[680px]:h-full min-[680px]:w-[clamp(340px,43vw,470px)]"
            : "h-full w-full flex-1"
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
          now={now}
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
          activeShift={currentShift}
          now={now}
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
          workedHours={workedHours}
          baseHours={baseTrainerSummary.totalHours}
          totalHours={effectiveStats.totalHours}
          monthDeltaHours={effectiveStats.deltaHours}
          daysOff={effectiveStats.daysOff}
          nextSaturday={nextSaturday}
          onJumpToDay={handleJumpToDayNumber}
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

        {/* Dyskretna stopka drag & drop (z nazwą wgranego pliku i opcją resetu przy własnym .xlsx) */}
        <footer
          id="drag-drop-footer"
          title={
            importedMeta
              ? `Wgrano: ${importedMeta.fileName}${
                  importedAtLabel ? ` (${importedAtLabel})` : ""
                } • Przeciągnij nowy plik .xlsx, aby zaktualizować`
              : "Przeciągnij plik Excela (.xlsx) na okno, aby zaktualizować grafik"
          }
          className={`flex shrink-0 items-center gap-1.5 rounded-lg border border-dashed border-slate-900/[0.12] bg-white/45 px-2.5 py-[clamp(3px,0.5vh,6px)] text-[length:var(--text-2xs)] font-medium text-slate-600 backdrop-blur-md dark:border-white/[0.12] dark:bg-white/[0.03] dark:text-slate-300 ${
            importedMeta ? "justify-between" : "justify-center"
          }`}
        >
          <div className="flex min-w-0 items-center gap-1.5">
            <FileSpreadsheet className="h-[clamp(12px,1.8vmin,15px)] w-[clamp(12px,1.8vmin,15px)] shrink-0 text-sky-600 dark:text-cyan-400" />
            <span className="truncate whitespace-nowrap">
              {importedMeta
                ? `Plik: ${importedMeta.fileName}`
                : "Przeciągnij plik Excela (.xlsx), aby zaktualizować grafik"}
            </span>
          </div>
          {importedMeta && (
            <button
              id="btn-reset-schedule"
              type="button"
              onClick={handleResetSchedule}
              title="Przywróć domyślny grafik wbudowany w plik"
              className="inline-flex shrink-0 items-center gap-1 whitespace-nowrap rounded-md border border-amber-500/30 bg-amber-500/12 px-1.5 py-0.5 text-[length:var(--text-2xs)] font-semibold text-amber-700 transition-colors duration-150 hover:bg-amber-500/22 dark:border-amber-400/30 dark:bg-amber-400/15 dark:text-amber-300 dark:hover:bg-amber-400/25"
            >
              <RotateCcw className="h-3 w-3 shrink-0" />
              Reset
            </button>
          )}
        </footer>
      </div>

      {/* Prawy panel: płynny widok miesiąca wypełniający resztę okna */}
      {expanded && (
        <MonthView
          inTauri={inTauri}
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
  );

  if (inTauri) {
    return (
      <div
        onDragEnter={handleDragEnter}
        onDragOver={handleDragOver}
        onDragLeave={handleDragLeave}
        onDrop={handleDrop}
        className={`relative flex h-screen w-full flex-col overflow-hidden rounded-[16px] text-slate-900 transition-all duration-200 dark:text-slate-100 ${
          theme === "dark" ? "win11-glass-dark" : "win11-glass-light"
        }`}
      >
        {ambientGlowLayer}

        <TitleBar
          inTauri
          meta={schedule.meta}
          isCustomData={isCustomData}
          importedFileName={importedMeta?.fileName}
          importedAtLabel={importedAtLabel}
          trainers={schedule.trainers}
          selectedTrainer={activeTrainer}
          onSelectTrainer={setSelectedTrainer}
          onUploadFile={(f) => void handleImportFile(f)}
          theme={theme}
          onToggleTheme={() => setTheme((t) => (t === "dark" ? "light" : "dark"))}
          expanded={expanded}
          onToggleExpanded={handleToggleExpanded}
          onMinimize={() => void minimizeWidgetWindow()}
          onClose={() => void closeWidgetWindow()}
        />

        {mainPanels}

        {editorModal}
        {salaryModal}
        {dragOverlay}
        {toastBanner}
      </div>
    );
  }

  // Tryb przeglądarkowy offline (GrafikWWA.html / Edge --app)
  // Płynny layout zawsze wypełniający 100% szerokości i wysokości okna.
  return (
    <div
      onDragEnter={handleDragEnter}
      onDragOver={handleDragOver}
      onDragLeave={handleDragLeave}
      onDrop={handleDrop}
      className={`relative flex h-screen w-full flex-col overflow-hidden text-slate-900 transition-colors duration-200 dark:text-slate-100 ${
        theme === "dark"
          ? "bg-[linear-gradient(160deg,_#0e1523_0%,_#0b111b_55%,_#080d16_100%)]"
          : "bg-[linear-gradient(160deg,_#f8fafc_0%,_#eef3f9_100%)]"
      }`}
    >
      {ambientGlowLayer}

      <TitleBar
        inTauri={false}
        meta={schedule.meta}
        isCustomData={isCustomData}
        importedFileName={importedMeta?.fileName}
        importedAtLabel={importedAtLabel}
        trainers={schedule.trainers}
        selectedTrainer={activeTrainer}
        onSelectTrainer={setSelectedTrainer}
        onUploadFile={(f) => void handleImportFile(f)}
        theme={theme}
        onToggleTheme={() => setTheme((t) => (t === "dark" ? "light" : "dark"))}
        expanded={expanded}
        onToggleExpanded={handleToggleExpanded}
        onMinimize={() => void minimizeWidgetWindow()}
        onClose={() => void closeWidgetWindow()}
      />

      {mainPanels}

      {editorModal}
      {salaryModal}
      {dragOverlay}
      {toastBanner}
    </div>
  );
}

export default App;
