#!/usr/bin/env python3
"""
Parser harmonogramu z pliku `Terminarz Styczeń WWA - 2027.xlsx` (arkusz `Trenerzy`).
Generuje plik JSON: `windows_widget/src/data/grafik.json` oraz weryfikuje sumy godzin i dni wolnych.
"""

from __future__ import annotations

import json
import re
import sys
from datetime import datetime
from pathlib import Path
from typing import Any

import pandas as pd

ROOT_DIR = Path(__file__).resolve().parent
EXCEL_FILE = ROOT_DIR / "Terminarz Styczeń WWA - 2027.xlsx"
SHEET_NAME = "Trenerzy"
OUTPUT_JSON = ROOT_DIR / "windows_widget" / "src" / "data" / "grafik.json"

# Indeksy kolumn (0-based) zgodnie ze strukturą arkusza `Trenerzy`
COL_DATE = 0
COL_WEEKDAY = 1
TRAINER_COLUMNS: list[tuple[int, int, str]] = [
    (2, 3, "Piotrak Kamil"),
    (4, 5, "Wójtowicz Marcin"),
    (6, 7, "Kamil Rosa"),
    (8, 9, "Monika Wieczorek"),
]
COL_FREE_8_16 = 22
COL_FREE_15_22 = 23

# Zakres wierszy (0-based w DataFrame wczytanym z header=None):
# Wiersz 1 (idx 0): pusty
# Wiersz 2 (idx 1): nagłówki
# Wiersz 3 (idx 2): nazwa miesiąca
# Wiersze 4-34 (idx 3..33): dane dzienne 1-31 stycznia 2027
# Wiersze 35-36 (idx 34..35): podsumowania Excela (pomijane w danych dziennych, użyte do weryfikacji)
ROW_HEADER_IDX = 1
ROW_MONTH_IDX = 2
ROW_DATA_START_IDX = 3
ROW_DATA_END_IDX = 34  # exclusive -> indeksy 3..33 włącznie (31 dni)
ROW_EXCEL_HOURS_IDX = 34
ROW_EXCEL_OFF_IDX = 35

EXPECTED_SUMMARY: dict[str, tuple[int, int]] = {
    "Piotrak Kamil": (154, 11),
    "Wójtowicz Marcin": (150, 11),
    "Kamil Rosa": (150, 11),
    "Monika Wieczorek": (175, 14),
}


def slugify_name(name: str) -> str:
    replacements = str.maketrans("ąćęłńóśźżĄĆĘŁŃÓŚŹŻ", "acelnoszzACELNOSZZ")
    ascii_name = name.translate(replacements).lower()
    return re.sub(r"[^a-z0-9]+", "-", ascii_name).strip("-")


def parse_shift(raw_value: Any, hours_value: Any, weekday: str) -> dict[str, Any]:
    raw_str = "" if pd.isna(raw_value) else str(raw_value).strip()
    hours = 0 if pd.isna(hours_value) else int(round(float(hours_value)))

    upper = raw_str.upper()
    if not raw_str or upper == "WOLNE" or hours == 0:
        return {
            "raw": "WOLNE",
            "hours": 0,
            "startHour": None,
            "endHour": None,
            "type": "off",
            "label": "WOLNE",
        }

    match = re.match(r"^(\d{1,2})\s*[-–]\s*(\d{1,2})$", raw_str)
    start_hour: int | None = None
    end_hour: int | None = None
    if match:
        start_hour = int(match.group(1))
        end_hour = int(match.group(2))

    is_saturday = weekday.strip().lower() == "sobota"
    if raw_str == "8-20" or (is_saturday and start_hour == 8 and end_hour == 20):
        shift_type = "saturday"
        label = "Sobota 8-20"
    elif raw_str == "8-16":
        shift_type = "morning"
        label = "I zmiana"
    elif raw_str == "15-21":
        shift_type = "afternoon"
        label = "II zmiana"
    elif start_hour is not None and end_hour is not None and (end_hour - start_hour) >= 10:
        shift_type = "full"
        label = "I + II zmiana"
    elif start_hour is not None and start_hour < 12:
        shift_type = "morning"
        label = "I zmiana"
    else:
        shift_type = "afternoon"
        label = "II zmiana"

    return {
        "raw": raw_str,
        "hours": hours,
        "startHour": start_hour,
        "endHour": end_hour,
        "type": shift_type,
        "label": label,
    }


def parse_date(val: Any) -> datetime:
    if isinstance(val, (datetime, pd.Timestamp)):
        return val.to_pydatetime() if isinstance(val, pd.Timestamp) else val
    return pd.to_datetime(val).to_pydatetime()


def main() -> int:
    if not EXCEL_FILE.exists():
        print(f"BŁĄD: Nie znaleziono pliku: {EXCEL_FILE}", file=sys.stderr)
        return 1

    df = pd.read_excel(
        EXCEL_FILE,
        sheet_name=SHEET_NAME,
        header=None,
        engine="openpyxl",
    )

    month_name = str(df.iat[ROW_MONTH_IDX, COL_DATE]).strip()

    # Odczyt nazw trenerów z wiersza nagłówków (wiersz 2 / idx 1) z fallbackiem do stałych nazw
    trainers_spec: list[tuple[int, int, str]] = []
    for shift_col, hours_col, fallback_name in TRAINER_COLUMNS:
        header_val = df.iat[ROW_HEADER_IDX, shift_col]
        name = fallback_name if pd.isna(header_val) else str(header_val).strip()
        trainers_spec.append((shift_col, hours_col, name))

    daily_rows = df.iloc[ROW_DATA_START_IDX:ROW_DATA_END_IDX]

    days: list[dict[str, Any]] = []
    totals_hours: dict[str, int] = {name: 0 for _, _, name in trainers_spec}
    totals_off: dict[str, int] = {name: 0 for _, _, name in trainers_spec}
    totals_work: dict[str, int] = {name: 0 for _, _, name in trainers_spec}

    for _, row in daily_rows.iterrows():
        raw_date = row.iloc[COL_DATE]
        if pd.isna(raw_date):
            continue

        dt = parse_date(raw_date)
        weekday = str(row.iloc[COL_WEEKDAY]).strip()
        is_weekend = weekday.lower() in {"sobota", "niedziela"}

        free_8_16 = 0 if pd.isna(row.iloc[COL_FREE_8_16]) else int(round(float(row.iloc[COL_FREE_8_16])))
        free_15_22 = 0 if pd.isna(row.iloc[COL_FREE_15_22]) else int(round(float(row.iloc[COL_FREE_15_22])))

        shifts: dict[str, dict[str, Any]] = {}
        for shift_col, hours_col, trainer_name in trainers_spec:
            parsed = parse_shift(row.iloc[shift_col], row.iloc[hours_col], weekday)
            shifts[trainer_name] = parsed
            totals_hours[trainer_name] += parsed["hours"]
            if parsed["type"] == "off":
                totals_off[trainer_name] += 1
            else:
                totals_work[trainer_name] += 1

        days.append(
            {
                "date": dt.strftime("%Y-%m-%d"),
                "day": dt.day,
                "weekday": weekday,
                "isWeekend": is_weekend,
                "freeStations": {
                    "morning8_16": free_8_16,
                    "evening15_22": free_15_22,
                },
                "shifts": shifts,
            }
        )

    year = int(days[0]["date"].split("-")[0]) if days else 2027
    month_number = int(days[0]["date"].split("-")[1]) if days else 1

    trainers_summary = [
        {
            "id": slugify_name(name),
            "name": name,
            "totalHours": totals_hours[name],
            "daysOff": totals_off[name],
            "workingDays": totals_work[name],
        }
        for _, _, name in trainers_spec
    ]

    payload = {
        "meta": {
            "sourceFile": EXCEL_FILE.name,
            "sheet": SHEET_NAME,
            "month": month_name,
            "year": year,
            "monthNumber": month_number,
            "totalDays": len(days),
        },
        "trainers": trainers_summary,
        "days": days,
    }

    OUTPUT_JSON.parent.mkdir(parents=True, exist_ok=True)
    OUTPUT_JSON.write_text(
        json.dumps(payload, ensure_ascii=False, indent=2) + "\n",
        encoding="utf-8",
    )

    print(f"Wygenerowano: {OUTPUT_JSON.relative_to(ROOT_DIR)} ({len(days)} dni, {month_name} {year})")
    print("-" * 78)
    print(f"{'Trener':<20} {'Godziny (obl./XLS)':<20} {'Wolne (obl./XLS)':<20} {'Status'}")
    print("-" * 78)

    all_ok = True
    for shift_col, _, name in trainers_spec:
        calc_h = totals_hours[name]
        calc_off = totals_off[name]
        xls_h = int(round(float(df.iat[ROW_EXCEL_HOURS_IDX, shift_col])))
        xls_off = int(round(float(df.iat[ROW_EXCEL_OFF_IDX, shift_col])))
        exp_h, exp_off = EXPECTED_SUMMARY.get(name, (xls_h, xls_off))

        ok = (calc_h == xls_h == exp_h) and (calc_off == xls_off == exp_off)
        all_ok = all_ok and ok
        status = "OK" if ok else "BŁĄD"
        print(f"{name:<20} {f'{calc_h}h / {xls_h}h':<20} {f'{calc_off} / {xls_off}':<20} {status}")

    print("-" * 78)
    if not all_ok:
        print("WERYFIKACJA NIE POWIODŁA SIĘ!", file=sys.stderr)
        return 1

    print("WERYFIKACJA ZAKOŃCZONA SUKCESEM: wszystkie sumy godzin i dni wolnych zgadzają się z Excelem.")
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
