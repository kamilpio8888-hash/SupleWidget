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
  Keyboard,
  RotateCcw,
  X,
} from "lucide-react";
import rawSchedule from "./data/grafik.json";
import type {
  DayEntry,
  OverridesMap,
  ScheduleData,
  TrainerSummary,
} from "./types/schedule";
import {
  getMonthKeyFromSchedule,
  getSortedMonthKeys,
  loadInitialArchive,
  removeArchiveMonth,
  upsertArchiveMonth,
  type ArchiveMap,
} from "./utils/archive";
import { clearCustomSchedule, parseScheduleFile } from "./utils/excelParser";
import {
  getNoteForDay,
  loadNotes,
  removeNoteForDay,
  saveNotes,
  setNoteForDay,
  type NotesMap,
} from "./utils/notes";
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
  getEffectiveLowStaffingThreshold,
  loadPrefs,
  savePrefs,
  type WidgetPrefs,
} from "./utils/prefs";
import {
  calculateEstimatedSalary,
  getPersonSalary,
  loadSalaryHidden,
  loadSalaryMap,
  makeMonthKey,
  saveSalaryHidden,
  saveSalaryMap,
  type PersonSalaryConfig,
  type SalaryConfigMap,
} from "./utils/salary";
import {
  formatHours,
  getDefaultDayIndex,
  getNextWorkingSaturday,
  isSameLocalDate,
  roundHalfHour,
} from "./utils/schedule";
import { computeDayStaffing } from "./utils/staffing";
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
  setWidgetMiniSize,
} from "./utils/window";
import { TitleBar, type ArchiveMonthSummary } from "./components/TitleBar";
import { TodayCard } from "./components/TodayCard";
import { CoworkersTimeline } from "./components/CoworkersTimeline";
import { UpcomingStrip } from "./components/UpcomingStrip";
import { FooterStats } from "./components/FooterStats";
import { SalaryCard } from "./components/SalaryCard";
import { SalaryModal } from "./components/SalaryModal";
import { MonthView } from "./components/MonthView";
import { ShiftEditorModal } from "./components/ShiftEditorModal";
import { DayNoteModal } from "./components/DayNoteModal";
import { SwapAssistantModal } from "./components/SwapAssistantModal";
import { ShortcutsModal } from "./components/ShortcutsModal";
import { MiniBar } from "./components/MiniBar";

const defaultSchedule = rawSchedule as ScheduleData;
const defaultBuiltinMonthKey = getMonthKeyFromSchedule(defaultSchedule);

const STORAGE_SELECTED_PERSON_KEY = "grafik_wwa_selected_person_v1";
const LEGACY_STORAGE_TRAINER_KEY = "grafik_trenerow_selected_trainer";
const STORAGE_THEME_KEY = "grafik_trenerow_theme";

interface ToastMessage {
  kind: "success" | "error";
  text: string;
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

function isOneDayApart(earlierIso: string, laterIso: string): boolean {
  const a = new Date(`${earlierIso}T12:00:00`);
  const b = new Date(`${laterIso}T12:00:00`);
  const diffDays = Math.round((b.getTime() - a.getTime()) / 86_400_000);
  return diffDays === 1;
}

export function App() {
  const initialSetup = useMemo(() => {
    const prefs = loadPrefs();
    const { archive, initialActiveMonthKey } = loadInitialArchive(defaultSchedule);
    const activeMonthKey =
      prefs.activeMonthKey && archive[prefs.activeMonthKey]
        ? prefs.activeMonthKey
        : initialActiveMonthKey;
    return { prefs, archive, activeMonthKey };
  }, []);

  const [archive, setArchive] = useState<ArchiveMap>(initialSetup.archive);
  const [activeMonthKey, setActiveMonthKey] = useState<string>(
    initialSetup.activeMonthKey
  );
  const [prefs, setPrefs] = useState<WidgetPrefs>(initialSetup.prefs);

  const sortedMonthKeys = useMemo(() => getSortedMonthKeys(archive), [archive]);
  const safeActiveMonthKey = archive[activeMonthKey]
    ? activeMonthKey
    : sortedMonthKeys[0] ?? defaultBuiltinMonthKey;
  const activeArchiveEntry = archive[safeActiveMonthKey];
  const schedule: ScheduleData = activeArchiveEntry?.data ?? defaultSchedule;
  const isCustomData = activeArchiveEntry?.source === "excel";
  const importedAtLabel = useMemo(
    () =>
      isCustomData && activeArchiveEntry?.importedAt
        ? formatImportedAt(activeArchiveEntry.importedAt)
        : null,
    [isCustomData, activeArchiveEntry]
  );

  const [overrides, setOverrides] = useState<OverridesMap>(() =>
    loadOverrides()
  );
  const [notes, setNotes] = useState<NotesMap>(() => loadNotes());
  const [salaryMap, setSalaryMap] = useState<SalaryConfigMap>(() =>
    loadSalaryMap()
  );
  const [salaryHidden, setSalaryHidden] = useState<boolean>(() =>
    loadSalaryHidden()
  );
  const [selectedTrainer, setSelectedTrainer] = useState<string>(() =>
    loadInitialTrainer(
      initialSetup.archive[initialSetup.activeMonthKey]?.data ?? defaultSchedule
    )
  );
  const [theme, setTheme] = useState<"dark" | "light">(loadInitialTheme);
  const [expanded, setExpanded] = useState<boolean>(false);
  const [dayIndex, setDayIndex] = useState<number>(() =>
    getDefaultDayIndex(
      initialSetup.archive[initialSetup.activeMonthKey]?.data ?? defaultSchedule
    )
  );

  const [editorOpen, setEditorOpen] = useState<boolean>(false);
  const [salaryModalOpen, setSalaryModalOpen] = useState<boolean>(false);
  const [noteModalOpen, setNoteModalOpen] = useState<boolean>(false);
  const [swapModalOpen, setSwapModalOpen] = useState<boolean>(false);
  const [shortcutsModalOpen, setShortcutsModalOpen] = useState<boolean>(false);

  const [isDraggingFile, setIsDraggingFile] = useState<boolean>(false);
  const [toast, setToast] = useState<ToastMessage | null>(null);
  const [now, setNow] = useState<Date>(() => new Date());

  const dragDepthRef = useRef(0);
  const toastTimerRef = useRef<number | null>(null);

  const inTauri = useMemo(() => isTauriRuntime(), []);
  const miniMode = prefs.miniMode;

  const updatePrefs = useCallback(
    (updater: (prev: WidgetPrefs) => WidgetPrefs) => {
      setPrefs((prev) => {
        const next = updater(prev);
        savePrefs(next);
        return next;
      });
    },
    []
  );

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

  const trainerNames = useMemo(
    () => schedule.trainers.map((t) => t.name),
    [schedule.trainers]
  );

  const activeTrainer = trainerNames.includes(selectedTrainer)
    ? selectedTrainer
    : trainerNames[0] ?? "";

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

  const activeSalaryConfig = useMemo(
    () => getPersonSalary(salaryMap, activeTrainer),
    [salaryMap, activeTrainer]
  );

  // Zbiorcze podsumowanie archiwum dla wybranej osoby (do dropdownu miesięcy)
  const { archiveSummaries, archiveTotalHours, archiveTotalPay, archiveHasAnySalary } =
    useMemo(() => {
      const summaries: ArchiveMonthSummary[] = [];
      let totalH = 0;
      let totalP = 0;
      let anyConfigured = false;

      for (const mk of sortedMonthKeys) {
        const entry = archive[mk];
        if (!entry) continue;
        const personInMonth = entry.data.trainers.find(
          (t) => t.name === activeTrainer
        );
        const baseH = personInMonth?.totalHours ?? 0;
        const eff = personInMonth
          ? computeEffectiveTrainerStats(
              entry.data.days,
              activeTrainer,
              overrides,
              baseH
            )
          : { totalHours: 0, deltaHours: 0, daysOff: 0, workingDays: 0 };

        const payCalc = calculateEstimatedSalary({
          config: activeSalaryConfig,
          monthKey: mk,
          baseHours: baseH,
          totalHours: eff.totalHours,
        });

        totalH = roundHalfHour(totalH + eff.totalHours);
        if (payCalc.isConfigured) {
          anyConfigured = true;
          totalP += payCalc.totalPay;
        }

        summaries.push({
          monthKey: mk,
          label: entry.label,
          fileName: entry.fileName,
          source: entry.source,
          effectiveHours: eff.totalHours,
          estimatedPay: payCalc.totalPay,
          hasSalaryConfigured: payCalc.isConfigured,
        });
      }

      return {
        archiveSummaries: summaries,
        archiveTotalHours: totalH,
        archiveTotalPay: Math.round(totalP * 100) / 100,
        archiveHasAnySalary: anyConfigured,
      };
    }, [sortedMonthKeys, archive, activeTrainer, overrides, activeSalaryConfig]);

  const safeDayIndex = Math.min(dayIndex, Math.max(0, schedule.days.length - 1));
  const currentDay = schedule.days[safeDayIndex];
  const originalShift = currentDay.shifts[activeTrainer];
  const currentShift = getEffectiveShift(currentDay, activeTrainer, overrides);
  const currentOverride = getOverrideForDay(
    overrides,
    activeTrainer,
    currentDay.date
  );
  const currentDayNote = getNoteForDay(notes, activeTrainer, currentDay.date);

  const currentStaffing = useMemo(
    () => computeDayStaffing(currentDay, trainerNames, overrides),
    [currentDay, trainerNames, overrides]
  );

  const lowStaffingThreshold = useMemo(
    () => getEffectiveLowStaffingThreshold(prefs, trainerNames.length),
    [prefs, trainerNames.length]
  );

  // Sąsiednie dni (z uwzględnieniem sąsiednich miesięcy w archiwum, jeśli sąsiadują kalendarzowo)
  const activeMonthPos = sortedMonthKeys.indexOf(safeActiveMonthKey);

  const prevDayEntry: DayEntry | null = useMemo(() => {
    if (safeDayIndex > 0) return schedule.days[safeDayIndex - 1];
    if (activeMonthPos > 0) {
      const prevEntry = archive[sortedMonthKeys[activeMonthPos - 1]];
      const candidate = prevEntry?.data.days[prevEntry.data.days.length - 1];
      if (candidate && isOneDayApart(candidate.date, currentDay.date)) {
        return candidate;
      }
    }
    return null;
  }, [safeDayIndex, schedule.days, activeMonthPos, archive, sortedMonthKeys, currentDay.date]);

  const nextDayEntry: DayEntry | null = useMemo(() => {
    if (safeDayIndex < schedule.days.length - 1) {
      return schedule.days[safeDayIndex + 1];
    }
    if (activeMonthPos >= 0 && activeMonthPos < sortedMonthKeys.length - 1) {
      const nextEntry = archive[sortedMonthKeys[activeMonthPos + 1]];
      const candidate = nextEntry?.data.days[0];
      if (candidate && isOneDayApart(currentDay.date, candidate.date)) {
        return candidate;
      }
    }
    return null;
  }, [safeDayIndex, schedule.days, activeMonthPos, archive, sortedMonthKeys, currentDay.date]);

  const canPrevDay = safeDayIndex > 0 || activeMonthPos > 0;
  const canNextDay =
    safeDayIndex < schedule.days.length - 1 ||
    (activeMonthPos >= 0 && activeMonthPos < sortedMonthKeys.length - 1);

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

  const handleSelectMonthKey = useCallback(
    (nextKey: string, explicitDayIndex?: number) => {
      const target = archive[nextKey];
      if (!target) return;
      setActiveMonthKey(nextKey);
      updatePrefs((prev) => ({ ...prev, activeMonthKey: nextKey }));
      setSelectedTrainer((prev) =>
        target.data.trainers.some((t) => t.name === prev)
          ? prev
          : target.data.trainers[0]?.name ?? ""
      );
      setDayIndex(
        explicitDayIndex !== undefined
          ? Math.max(0, Math.min(target.data.days.length - 1, explicitDayIndex))
          : getDefaultDayIndex(target.data)
      );
      setEditorOpen(false);
      setNoteModalOpen(false);
      setSwapModalOpen(false);
    },
    [archive, updatePrefs]
  );

  const handleDeleteMonthKey = useCallback(
    (monthKeyToDelete: string) => {
      const targetLabel = archive[monthKeyToDelete]?.label ?? monthKeyToDelete;
      const { removed, archive: nextArchive } = removeArchiveMonth(
        archive,
        monthKeyToDelete
      );
      if (!removed) return;
      setArchive(nextArchive);

      if (monthKeyToDelete === safeActiveMonthKey) {
        const remainingKeys = getSortedMonthKeys(nextArchive);
        const fallbackKey =
          remainingKeys[remainingKeys.length - 1] ?? defaultBuiltinMonthKey;
        const fallbackEntry = nextArchive[fallbackKey];
        if (fallbackEntry) {
          setActiveMonthKey(fallbackKey);
          updatePrefs((prev) => ({ ...prev, activeMonthKey: fallbackKey }));
          setSelectedTrainer((prev) =>
            fallbackEntry.data.trainers.some((t) => t.name === prev)
              ? prev
              : fallbackEntry.data.trainers[0]?.name ?? ""
          );
          setDayIndex(getDefaultDayIndex(fallbackEntry.data));
        }
      }

      showToast({
        kind: "success",
        text: `Usunięto ${targetLabel} z archiwum`,
      });
    },
    [archive, safeActiveMonthKey, updatePrefs, showToast]
  );

  const handleImportFile = useCallback(
    async (file: File) => {
      try {
        const parsed = await parseScheduleFile(file);
        const alreadyExists = Boolean(archive[getMonthKeyFromSchedule(parsed)]);
        const { ok, archive: nextArchive, entry } = upsertArchiveMonth(
          archive,
          parsed,
          file.name,
          "excel"
        );
        setArchive(nextArchive);
        setActiveMonthKey(entry.monthKey);
        updatePrefs((prev) => ({ ...prev, activeMonthKey: entry.monthKey }));
        // Zachowaj wybraną osobę, jeśli występuje w nowym grafiku
        setSelectedTrainer((prev) =>
          parsed.trainers.some((t) => t.name === prev)
            ? prev
            : parsed.trainers[0]?.name ?? ""
        );
        setDayIndex(getDefaultDayIndex(parsed));
        setEditorOpen(false);
        setSalaryModalOpen(false);
        setNoteModalOpen(false);
        setSwapModalOpen(false);
        showToast({
          kind: "success",
          text: ok
            ? alreadyExists
              ? `Zaktualizowano grafik: ${entry.label} (${parsed.days.length} dni)`
              : `Dodano do archiwum: ${entry.label} (${parsed.days.length} dni)`
            : `Wczytano ${entry.label} (tylko na tę sesję — przeglądarka ogranicza zapis)`,
        });
      } catch (err) {
        const msg =
          err instanceof Error
            ? err.message
            : "Nie udało się odczytać pliku Excel.";
        showToast({ kind: "error", text: msg });
      }
    },
    [archive, updatePrefs, showToast]
  );

  const handleResetSchedule = useCallback(() => {
    clearCustomSchedule();
    const { archive: nextArchive, entry } = upsertArchiveMonth(
      archive,
      defaultSchedule,
      defaultSchedule.meta.sourceFile || "grafik.json",
      "builtin"
    );
    setArchive(nextArchive);
    setActiveMonthKey(entry.monthKey);
    updatePrefs((prev) => ({ ...prev, activeMonthKey: entry.monthKey }));
    setSelectedTrainer((prev) =>
      defaultSchedule.trainers.some((t) => t.name === prev)
        ? prev
        : defaultSchedule.trainers[0]?.name ?? ""
    );
    setDayIndex(getDefaultDayIndex(defaultSchedule));
    setEditorOpen(false);
    setSalaryModalOpen(false);
    setNoteModalOpen(false);
    setSwapModalOpen(false);
    showToast({
      kind: "success",
      text: `Przywrócono domyślny grafik (${defaultSchedule.meta.month} ${defaultSchedule.meta.year})`,
    });
  }, [archive, updatePrefs, showToast]);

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
    if (miniMode) {
      updatePrefs((prev) => ({ ...prev, miniMode: false }));
      setExpanded(true);
      void setWidgetExpandedSize(true);
      return;
    }
    setExpanded((prev) => {
      const next = !prev;
      void setWidgetExpandedSize(next);
      return next;
    });
  }, [miniMode, updatePrefs]);

  const handleToggleMiniMode = useCallback(() => {
    const nextMini = !miniMode;
    updatePrefs((prev) => ({ ...prev, miniMode: nextMini }));
    void setWidgetMiniSize(nextMini, expanded);
  }, [miniMode, expanded, updatePrefs]);

  const handleExitMiniMode = useCallback(() => {
    if (!miniMode) return;
    updatePrefs((prev) => ({ ...prev, miniMode: false }));
    void setWidgetMiniSize(false, expanded);
  }, [miniMode, expanded, updatePrefs]);

  const handlePrevDay = useCallback(() => {
    if (safeDayIndex > 0) {
      setDayIndex(safeDayIndex - 1);
      return;
    }
    if (activeMonthPos > 0) {
      const prevKey = sortedMonthKeys[activeMonthPos - 1];
      const prevEntry = archive[prevKey];
      if (prevEntry) {
        handleSelectMonthKey(prevKey, prevEntry.data.days.length - 1);
      }
    }
  }, [safeDayIndex, activeMonthPos, sortedMonthKeys, archive, handleSelectMonthKey]);

  const handleNextDay = useCallback(() => {
    if (safeDayIndex < schedule.days.length - 1) {
      setDayIndex(safeDayIndex + 1);
      return;
    }
    if (activeMonthPos >= 0 && activeMonthPos < sortedMonthKeys.length - 1) {
      const nextKey = sortedMonthKeys[activeMonthPos + 1];
      handleSelectMonthKey(nextKey, 0);
    }
  }, [
    safeDayIndex,
    schedule.days.length,
    activeMonthPos,
    sortedMonthKeys,
    handleSelectMonthKey,
  ]);

  const handleJumpToday = useCallback(() => {
    const today = new Date();
    const todayMonthKey = makeMonthKey(
      today.getFullYear(),
      today.getMonth() + 1
    );
    const targetMonth = archive[todayMonthKey];
    if (!targetMonth) {
      showToast({
        kind: "error",
        text: "Brak bieżącego miesiąca w archiwum",
      });
      return;
    }
    const idx = targetMonth.data.days.findIndex((d) =>
      isSameLocalDate(d.date, today)
    );
    if (idx === -1) {
      showToast({
        kind: "error",
        text: "Brak bieżącego miesiąca w archiwum",
      });
      return;
    }
    if (todayMonthKey !== safeActiveMonthKey) {
      handleSelectMonthKey(todayMonthKey, idx);
    } else {
      setDayIndex(idx);
    }
  }, [archive, safeActiveMonthKey, handleSelectMonthKey, showToast]);

  const handleJumpToDayNumber = useCallback(
    (dayNum: number) => {
      const idx = schedule.days.findIndex((d) => d.day === dayNum);
      if (idx !== -1) setDayIndex(idx);
    },
    [schedule.days]
  );

  // Globalne skróty klawiaturowe
  const anyModalOpen =
    editorOpen ||
    salaryModalOpen ||
    noteModalOpen ||
    swapModalOpen ||
    shortcutsModalOpen;

  useEffect(() => {
    function onKeyDown(e: KeyboardEvent) {
      const target = e.target as HTMLElement | null;
      const isEditingField = Boolean(
        target &&
          (target.tagName === "INPUT" ||
            target.tagName === "TEXTAREA" ||
            target.tagName === "SELECT" ||
            target.isContentEditable)
      );

      // Escape: najpierw zamyka aktywny modal, a jeśli żaden nie jest otwarty — wychodzi z Mini-trybu
      if (e.key === "Escape") {
        if (shortcutsModalOpen) {
          setShortcutsModalOpen(false);
          return;
        }
        if (noteModalOpen) {
          setNoteModalOpen(false);
          return;
        }
        if (swapModalOpen) {
          setSwapModalOpen(false);
          return;
        }
        if (editorOpen) {
          setEditorOpen(false);
          return;
        }
        if (salaryModalOpen) {
          setSalaryModalOpen(false);
          return;
        }
        if (miniMode) {
          handleExitMiniMode();
        }
        return;
      }

      if (isEditingField || anyModalOpen) return;
      if (e.ctrlKey || e.metaKey || e.altKey) return;

      if (e.key === "ArrowLeft") {
        e.preventDefault();
        handlePrevDay();
      } else if (e.key === "ArrowRight") {
        e.preventDefault();
        handleNextDay();
      } else if (e.key === "t" || e.key === "T") {
        e.preventDefault();
        handleJumpToday();
      } else if (e.key === "m" || e.key === "M") {
        e.preventDefault();
        handleToggleExpanded();
      } else if (e.key === "n" || e.key === "N") {
        e.preventDefault();
        setNoteModalOpen(true);
      } else if (e.key === "s" || e.key === "S") {
        e.preventDefault();
        setSwapModalOpen(true);
      } else if (e.key === "w" || e.key === "W") {
        e.preventDefault();
        handleToggleMiniMode();
      } else if (e.key === "?" || (e.shiftKey && e.key === "/")) {
        e.preventDefault();
        setShortcutsModalOpen(true);
      }
    }
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [
    anyModalOpen,
    editorOpen,
    salaryModalOpen,
    noteModalOpen,
    swapModalOpen,
    shortcutsModalOpen,
    miniMode,
    handlePrevDay,
    handleNextDay,
    handleJumpToday,
    handleToggleExpanded,
    handleToggleMiniMode,
    handleExitMiniMode,
  ]);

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

      const isOff = startHour === null || endHour === null;
      const nextShiftStr = isOff ? "WOLNE" : buildShiftString(startHour, endHour);
      const nextHours = isOff ? 0 : roundHalfHour(endHour - startHour);

      updateOverrides((prev) =>
        setOverrideForDay(prev, activeTrainer, dateKey, {
          shift: nextShiftStr,
          hours: nextHours,
          originalShift: originalShift.raw,
          originalHours: roundHalfHour(originalShift.hours),
          note: cleanNote,
        })
      );
    },
    [activeTrainer, currentDay.date, originalShift, updateOverrides]
  );

  const handleSliderChange = useCallback(
    (nextStart: number, nextEnd: number) => {
      saveDayOverride(nextStart, nextEnd, currentOverride?.note ?? "");
    },
    [currentOverride?.note, saveDayOverride]
  );

  const handleAddDefaultShift = useCallback(() => {
    saveDayOverride(8, 16, currentOverride?.note ?? "");
  }, [currentOverride?.note, saveDayOverride]);

  const handleRestoreDay = useCallback(() => {
    updateOverrides((prev) =>
      removeOverrideForDay(prev, activeTrainer, currentDay.date)
    );
    showToast({
      kind: "success",
      text: `Przywrócono grafik dla ${activeTrainer} (${originalShift.raw})`,
    });
  }, [activeTrainer, currentDay.date, originalShift.raw, showToast, updateOverrides]);

  const handleSaveModal = useCallback(
    ({
      startHour,
      endHour,
      note,
    }: {
      startHour: number | null;
      endHour: number | null;
      note: string;
    }) => {
      saveDayOverride(startHour, endHour, note);
      setEditorOpen(false);
      if (isSameAsOriginal(startHour, endHour, originalShift, note)) {
        showToast({
          kind: "success",
          text: `Przywrócono grafik (${originalShift.raw})`,
        });
      } else {
        const label =
          startHour === null || endHour === null
            ? "WOLNE"
            : `${buildShiftString(startHour, endHour)} (${formatHours(endHour - startHour)}h)`;
        showToast({
          kind: "success",
          text: `Zapisano dla ${activeTrainer}: ${label}`,
        });
      }
    },
    [activeTrainer, originalShift, saveDayOverride, showToast]
  );

  const handleSaveDayNote = useCallback(
    (text: string) => {
      setNotes((prev) => {
        const next = setNoteForDay(prev, activeTrainer, currentDay.date, text);
        saveNotes(next);
        return next;
      });
      setNoteModalOpen(false);
      showToast({
        kind: "success",
        text: text.trim() ? "Zapisano notatkę do dnia" : "Usunięto notatkę",
      });
    },
    [activeTrainer, currentDay.date, showToast]
  );

  const handleDeleteDayNote = useCallback(() => {
    setNotes((prev) => {
      const next = removeNoteForDay(prev, activeTrainer, currentDay.date);
      saveNotes(next);
      return next;
    });
    setNoteModalOpen(false);
    showToast({
      kind: "success",
      text: "Usunięto notatkę do dnia",
    });
  }, [activeTrainer, currentDay.date, showToast]);

  const handleSaveSalaryConfig = useCallback(
    (nextConfig: PersonSalaryConfig) => {
      setSalaryMap((prev) => {
        const next: SalaryConfigMap = {
          ...prev,
          [activeTrainer]: nextConfig,
        };
        saveSalaryMap(next);
        return next;
      });
      setSalaryModalOpen(false);
      showToast({
        kind: "success",
        text: `Zapisano ustawienia wypłaty dla ${activeTrainer}`,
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

  const handleChangeLowStaffingThreshold = useCallback(
    (nextThreshold: number) => {
      updatePrefs((prev) => ({
        ...prev,
        lowStaffingThreshold: nextThreshold,
      }));
    },
    [updatePrefs]
  );

  // Ambient glow dopasowane do typu aktywnej zmiany
  const ambientGlowStyle = useMemo(() => {
    const isDark = theme === "dark";
    switch (currentShift.type) {
      case "morning":
      case "full":
        return {
          background: isDark
            ? "radial-gradient(ellipse 80% 55% at 50% 6%, rgba(14, 165, 233, 0.22) 0%, rgba(56, 189, 248, 0.08) 42%, transparent 74%)"
            : "radial-gradient(ellipse 80% 55% at 50% 6%, rgba(14, 165, 233, 0.14) 0%, rgba(56, 189, 248, 0.05) 45%, transparent 74%)",
        };
      case "afternoon":
        return {
          background: isDark
            ? "radial-gradient(ellipse 80% 55% at 50% 6%, rgba(245, 158, 11, 0.22) 0%, rgba(251, 191, 36, 0.08) 42%, transparent 74%)"
            : "radial-gradient(ellipse 80% 55% at 50% 6%, rgba(245, 158, 11, 0.14) 0%, rgba(251, 191, 36, 0.05) 45%, transparent 74%)",
        };
      case "saturday":
        return {
          background: isDark
            ? "radial-gradient(ellipse 80% 55% at 50% 6%, rgba(16, 185, 129, 0.22) 0%, rgba(52, 211, 153, 0.08) 42%, transparent 74%)"
            : "radial-gradient(ellipse 80% 55% at 50% 6%, rgba(16, 185, 129, 0.14) 0%, rgba(52, 211, 153, 0.05) 45%, transparent 74%)",
        };
      case "off":
      default:
        return {
          background: isDark
            ? "radial-gradient(ellipse 80% 55% at 50% 6%, rgba(100, 116, 139, 0.18) 0%, rgba(51, 65, 85, 0.07) 42%, transparent 74%)"
            : "radial-gradient(ellipse 80% 55% at 50% 6%, rgba(100, 116, 139, 0.11) 0%, rgba(148, 163, 184, 0.04) 45%, transparent 74%)",
        };
    }
  }, [currentShift.type, theme]);

  const ambientGlowLayer = (
    <div
      id="ambient-glow-bg"
      aria-hidden="true"
      data-shift-type={currentShift.type}
      style={ambientGlowStyle}
      className="pointer-events-none absolute inset-0 z-0 transition-all duration-500"
    />
  );

  // Pełnoekranowa nakładka drag & drop
  const dragOverlay = isDraggingFile ? (
    <div
      id="dropzone-overlay"
      className="pointer-events-none fixed inset-0 z-50 flex items-center justify-center bg-slate-950/65 p-4 backdrop-blur-md transition-opacity duration-150"
    >
      <div className="flex h-full max-h-[calc(100%-8px)] w-full flex-col items-center justify-center rounded-2xl border-2 border-dashed border-cyan-400/85 bg-slate-900/55 px-6 py-6 text-center shadow-[inset_0_0_40px_rgba(34,211,238,0.12),0_0_32px_rgba(34,211,238,0.28)]">
        <div className="flex h-12 w-12 items-center justify-center rounded-2xl bg-cyan-500/20 text-cyan-300 shadow-[0_0_20px_rgba(34,211,238,0.35)] ring-1 ring-cyan-400/45">
          <FileSpreadsheet className="h-6 w-6" />
        </div>
        <p className="mt-3 text-[length:var(--text-base)] font-bold text-white">
          Upuść plik Excela (.xlsx), aby wczytać grafik
        </p>
        <p className="mt-1 text-[length:var(--text-xs)] text-cyan-200/80">
          Arkusz „Trenerzy” zostanie dodany do archiwum miesięcy
        </p>
      </div>
    </div>
  ) : null;

  const editorModal = editorOpen ? (
    <ShiftEditorModal
      meta={schedule.meta}
      dayEntry={currentDay}
      currentShift={currentShift}
      originalShift={originalShift}
      existingOverride={currentOverride}
      onSave={handleSaveModal}
      onRestore={() => {
        handleRestoreDay();
        setEditorOpen(false);
      }}
      onClose={() => setEditorOpen(false)}
    />
  ) : null;

  const salaryModal = salaryModalOpen ? (
    <SalaryModal
      meta={schedule.meta}
      selectedTrainer={activeTrainer}
      totalHours={effectiveStats.totalHours}
      config={activeSalaryConfig}
      onSave={handleSaveSalaryConfig}
      onClose={() => setSalaryModalOpen(false)}
    />
  ) : null;

  const noteModal = noteModalOpen ? (
    <DayNoteModal
      meta={schedule.meta}
      selectedTrainer={activeTrainer}
      dayEntry={currentDay}
      existingNote={currentDayNote}
      onSave={handleSaveDayNote}
      onDelete={handleDeleteDayNote}
      onClose={() => setNoteModalOpen(false)}
    />
  ) : null;

  const swapModal = swapModalOpen ? (
    <SwapAssistantModal
      meta={schedule.meta}
      dayEntry={currentDay}
      prevDay={prevDayEntry}
      nextDay={nextDayEntry}
      selectedTrainer={activeTrainer}
      trainerNames={trainerNames}
      overrides={overrides}
      onClose={() => setSwapModalOpen(false)}
    />
  ) : null;

  const shortcutsModal = shortcutsModalOpen ? (
    <ShortcutsModal onClose={() => setShortcutsModalOpen(false)} />
  ) : null;

  const toastBanner = toast ? (
    <div
      id="status-toast"
      role="status"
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
        className="ml-0.5 shrink-0 opacity-70 hover:opacity-100"
        aria-label="Zamknij komunikat"
      >
        <X className="h-3.5 w-3.5" />
      </button>
    </div>
  ) : null;

  const mainPanels = miniMode ? (
    <main className="relative z-10 flex min-h-0 min-w-0 flex-1 flex-col justify-start overflow-hidden">
      <MiniBar
        meta={schedule.meta}
        dayEntry={currentDay}
        shift={currentShift}
        staffing={currentStaffing}
        dayNote={currentDayNote}
        now={now}
        canPrev={canPrevDay}
        canNext={canNextDay}
        onPrevDay={handlePrevDay}
        onNextDay={handleNextDay}
        onJumpToday={handleJumpToday}
        onOpenNote={() => setNoteModalOpen(true)}
        onExitMiniMode={handleExitMiniMode}
      />
    </main>
  ) : (
    <main
      className={`widget-scroll-safe relative z-10 flex min-h-0 min-w-0 flex-1 ${
        expanded ? "flex-col min-[680px]:flex-row" : "flex-col"
      }`}
    >
      {/* Lewy panel: płynna kolumna wypełniająca 100% wysokości okna */}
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
          canPrev={canPrevDay}
          canNext={canNextDay}
          shift={currentShift}
          originalShift={originalShift}
          override={currentOverride}
          dayNote={currentDayNote}
          staffing={currentStaffing}
          now={now}
          onPrevDay={handlePrevDay}
          onNextDay={handleNextDay}
          onJumpToday={handleJumpToday}
          onSliderChange={handleSliderChange}
          onAddDefaultShift={handleAddDefaultShift}
          onRestoreDay={handleRestoreDay}
          onOpenEditor={() => setEditorOpen(true)}
          onOpenNote={() => setNoteModalOpen(true)}
          onOpenSwap={() => setSwapModalOpen(true)}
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
          notes={notes}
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

        {/* Dyskretna stopka drag & drop + przycisk ściągawki skrótów (?) + opcjonalny Reset */}
        <footer
          id="drag-drop-footer"
          title={
            isCustomData && activeArchiveEntry
              ? `Wgrano: ${activeArchiveEntry.fileName}${
                  importedAtLabel ? ` (${importedAtLabel})` : ""
                } • Przeciągnij nowy plik .xlsx, aby dodać lub zaktualizować miesiąc`
              : "Przeciągnij plik Excela (.xlsx) na okno, aby zaktualizować grafik"
          }
          className="flex shrink-0 items-center justify-between gap-2 rounded-lg border border-dashed border-slate-900/[0.12] bg-white/45 px-2.5 py-[clamp(3px,0.5vh,6px)] text-[length:var(--text-2xs)] font-medium text-slate-600 backdrop-blur-md dark:border-white/[0.12] dark:bg-white/[0.03] dark:text-slate-300"
        >
          <div className="flex min-w-0 items-center gap-1.5">
            <FileSpreadsheet className="h-[clamp(12px,1.8vmin,15px)] w-[clamp(12px,1.8vmin,15px)] shrink-0 text-sky-600 dark:text-cyan-400" />
            <span className="truncate whitespace-nowrap">
              {isCustomData && activeArchiveEntry
                ? `Plik: ${activeArchiveEntry.fileName}`
                : "Przeciągnij plik Excela (.xlsx), aby zaktualizować grafik"}
            </span>
          </div>

          <div className="flex shrink-0 items-center gap-1">
            {isCustomData && (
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

            <button
              id="btn-open-shortcuts"
              type="button"
              onClick={() => setShortcutsModalOpen(true)}
              title="Skróty klawiaturowe (?)"
              aria-label="Skróty klawiaturowe"
              className="inline-flex h-5 shrink-0 items-center gap-0.5 rounded-md border border-slate-900/10 bg-slate-900/[0.04] px-1.5 text-[length:var(--text-2xs)] font-bold text-slate-600 transition-colors hover:border-sky-500/40 hover:bg-sky-500/10 hover:text-sky-700 dark:border-white/10 dark:bg-white/[0.05] dark:text-slate-300 dark:hover:border-cyan-400/40 dark:hover:bg-cyan-400/15 dark:hover:text-cyan-200"
            >
              <Keyboard className="h-3 w-3 shrink-0" />
              <span>?</span>
            </button>
          </div>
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
          trainerNames={trainerNames}
          trainerSummary={effectiveTrainerSummary}
          monthDeltaHours={effectiveStats.deltaHours}
          overrides={overrides}
          notes={notes}
          lowStaffingThreshold={lowStaffingThreshold}
          onChangeLowStaffingThreshold={handleChangeLowStaffingThreshold}
          onSelectDayIndex={setDayIndex}
        />
      )}
    </main>
  );

  const titleBarProps = {
    meta: schedule.meta,
    activeMonthKey: safeActiveMonthKey,
    archiveSummaries,
    archiveTotalHours,
    archiveTotalPay,
    archiveHasAnySalary,
    salaryHidden,
    isCustomData,
    importedFileName: activeArchiveEntry?.fileName,
    importedAtLabel,
    trainers: schedule.trainers,
    selectedTrainer: activeTrainer,
    onSelectTrainer: setSelectedTrainer,
    onSelectMonthKey: (mk: string) => handleSelectMonthKey(mk),
    onDeleteMonthKey: handleDeleteMonthKey,
    onUploadFile: (f: File) => void handleImportFile(f),
    theme,
    onToggleTheme: () => setTheme((t) => (t === "dark" ? "light" : "dark")),
    expanded,
    onToggleExpanded: handleToggleExpanded,
    miniMode,
    onToggleMiniMode: handleToggleMiniMode,
    onMinimize: () => void minimizeWidgetWindow(),
    onClose: () => void closeWidgetWindow(),
  };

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
        <TitleBar inTauri {...titleBarProps} />
        {mainPanels}
        {editorModal}
        {salaryModal}
        {noteModal}
        {swapModal}
        {shortcutsModal}
        {dragOverlay}
        {toastBanner}
      </div>
    );
  }

  // Tryb przeglądarkowy offline (GrafikWWA.html / Edge --app)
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
      <TitleBar inTauri={false} {...titleBarProps} />
      {mainPanels}
      {editorModal}
      {salaryModal}
      {noteModal}
      {swapModal}
      {shortcutsModal}
      {dragOverlay}
      {toastBanner}
    </div>
  );
}

export default App;
