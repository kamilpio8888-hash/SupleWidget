# Grafik Trenerów — Widget Windows 11 (Tauri v2)

Nowoczesny, bezramkowy widget desktopowy w stylu Windows 11 glassmorphism do podglądu grafiku trenerów na **Styczeń 2027**.

## Aktualizacja danych z Excela

Z katalogu głównego repozytorium:

```bash
python parse_schedule.py
```

Skrypt wczytuje arkusz `Trenerzy` z pliku `Terminarz Styczeń WWA - 2027.xlsx`, zapisuje `windows_widget/src/data/grafik.json` i weryfikuje sumy godzin oraz dni wolnych.

## Uruchomienie i budowanie na Windows

Wymagania na Windows 10/11:
- **Node.js 20+**
- **Rust / Cargo** (`rustup`)
- **Microsoft Edge WebView2** (wbudowany w Windows 11)
- **Visual Studio C++ Build Tools** (do kompilacji Tauri)

```bash
cd windows_widget
npm install

# Tryb deweloperski (uruchamia natywne okno widgetu):
npm run tauri dev

# Budowanie gotowego instalatora Windows (.exe NSIS / .msi):
npm run tauri build
```

Gotowy plik wykonywalny i instalator zostaną zapisane w:
- `src-tauri/target/release/grafik-trenerow-widget.exe`
- `src-tauri/target/release/bundle/nsis/` oraz `bundle/msi/`
