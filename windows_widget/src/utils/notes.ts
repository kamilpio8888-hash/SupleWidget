import { safeStorageGet, safeStorageRemove, safeStorageSet } from "./storage";

export const STORAGE_NOTES_KEY = "grafik_wwa_notes_v1";
export const MAX_NOTE_LENGTH = 200;

export const NOTE_QUICK_TAGS = [
  "Zamiana",
  "Szkolenie",
  "Wyjście prywatne",
  "Nadgodziny",
] as const;

export interface DayNoteEntry {
  text: string;
  updatedAt: string;
}

/** Struktura w localStorage ("grafik_wwa_notes_v1"): { [person]: { [dateKey]: { text, updatedAt } } } */
export type NotesMap = Record<string, Record<string, DayNoteEntry>>;

const DATE_KEY_RE = /^\d{4}-\d{2}-\d{2}$/;

export function loadNotes(): NotesMap {
  const raw = safeStorageGet(STORAGE_NOTES_KEY);
  if (!raw) return {};
  try {
    const parsed: unknown = JSON.parse(raw);
    if (!parsed || typeof parsed !== "object" || Array.isArray(parsed)) {
      return {};
    }
    const clean: NotesMap = {};
    for (const [person, personMap] of Object.entries(parsed as Record<string, unknown>)) {
      if (!personMap || typeof personMap !== "object" || Array.isArray(personMap)) {
        continue;
      }
      const cleanPerson: Record<string, DayNoteEntry> = {};
      for (const [dateKey, entry] of Object.entries(
        personMap as Record<string, unknown>
      )) {
        if (!DATE_KEY_RE.test(dateKey)) continue;
        if (!entry || typeof entry !== "object" || Array.isArray(entry)) continue;
        const item = entry as Partial<DayNoteEntry>;
        if (typeof item.text !== "string") continue;
        const trimmed = item.text.trim().slice(0, MAX_NOTE_LENGTH);
        if (!trimmed) continue;
        cleanPerson[dateKey] = {
          text: trimmed,
          updatedAt:
            typeof item.updatedAt === "string" ? item.updatedAt : "",
        };
      }
      if (Object.keys(cleanPerson).length > 0) {
        clean[person] = cleanPerson;
      }
    }
    return clean;
  } catch {
    return {};
  }
}

export function saveNotes(notes: NotesMap): boolean {
  try {
    if (Object.keys(notes).length === 0) {
      safeStorageRemove(STORAGE_NOTES_KEY);
      return true;
    }
    return safeStorageSet(STORAGE_NOTES_KEY, JSON.stringify(notes));
  } catch {
    return false;
  }
}

export function getNoteForDay(
  notes: NotesMap,
  person: string,
  dateKey: string
): DayNoteEntry | null {
  return notes[person]?.[dateKey] ?? null;
}

export function setNoteForDay(
  notes: NotesMap,
  person: string,
  dateKey: string,
  rawText: string
): NotesMap {
  const trimmed = rawText.trim().slice(0, MAX_NOTE_LENGTH);
  if (!trimmed) {
    return removeNoteForDay(notes, person, dateKey);
  }
  return {
    ...notes,
    [person]: {
      ...(notes[person] ?? {}),
      [dateKey]: {
        text: trimmed,
        updatedAt: new Date().toISOString(),
      },
    },
  };
}

export function removeNoteForDay(
  notes: NotesMap,
  person: string,
  dateKey: string
): NotesMap {
  const personNotes = notes[person];
  if (!personNotes || !(dateKey in personNotes)) return notes;
  const nextPerson = { ...personNotes };
  delete nextPerson[dateKey];
  const next = { ...notes };
  if (Object.keys(nextPerson).length === 0) {
    delete next[person];
  } else {
    next[person] = nextPerson;
  }
  return next;
}
