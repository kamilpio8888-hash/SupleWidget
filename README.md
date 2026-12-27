# SupleWidget 7.1 — Wyostrzone Kryształki Szronu i Głębsze Przydymione Szkło

Nowoczesna aplikacja do śledzenia suplementacji z inteligentnie skalowanymi widgetami (4×2 i 4×1), cyklowaniem, sumowaniem składników, szybkim licznikiem wody i podświetlaniem krawędziowym (*OLED Edge Lighting*).

## Co nowego w v7.1
- **Głębsze przydymione szkło motywu `WINTER`:** lekko zwiększono krycie i przyciemniono bazę widgetu (`bg_widget_winter.xml`), panel dolny (`bg_widget_inner_panel_winter.xml`) oraz kafelki oczekujące (`bg_fluid_card_winter_pending.xml`), co wyraźnie poprawia czytelność napisów i pigułek na szczegółowych lub jasnych tapetach.
- **Wyostrzone mikro-igiełki szronu na krawędziach i narożnikach:** wygenerowano od nowa tekstury `overlay_winter_frost_full.png` i `overlay_winter_frost_compact.png` z wyraźniejszą, drobnoziarnistą strukturą rozgałęzionych kryształków lodu i czystym srebrzysto-lodowym blikiem na rancie przy w 100% przezroczystym środku.

## Co nowego w v7.0
- **Osobny, czysty animowany śnieg bokeh dla widgetów 4×2 i 4×1 w motywie `WINTER`:** rozdzielono wektory i warstwy `ProgressBar` w widgetach — `WINTER` używa dedykowanych animacji `avd_widget_snow_winter_full` / `avd_widget_snow_winter_compact` z samymi miękkimi biało-lodowymi płatkami bokeh (bez złotych gwiazdek `#CCFDE68A`), natomiast `CHRISTMAS` zachowuje dotychczasowy świąteczny śnieg ze złotymi gwiazdkami.
- **Wzmocniony drobny szron na górnej krawędzi 4×2:** dopracowano przejrzystą nakładkę `overlay_winter_frost_full.png` i podbito numer wydania na `v7.0` (build `34`), aby auto-aktualizacja w aplikacji wykryła nową paczkę.

## Co nowego w v6.9
- **Przebudowany motyw zimowy (`❄️ Zimowy`) w stylu „Nordycki mróz z subtelną zorzą polarną”:** zastąpiono kreskówkową czapę śniegu realistycznymi, półprzezroczystymi nakładkami drobnego szronu krawędziowego z delikatną poświatą zorzy (`overlay_winter_frost_full.png` i `overlay_winter_frost_compact.png`), przy zachowaniu w 100% przejrzystego środka widgetu.
- **Przydymione szkło i arktyczna paleta dla `WINTER`:** ciemne przydymione szkło grafitowo-granatowe z lodowo-srebrnymi ramkami, szmaragdowa poświata zorzy i czysty znak `✓` na zaliczonych kafelkach, kontrastowe bursztynowe obramowanie dla kafelków `● TERAZ` oraz chłodny gradient paska postępu. Świąteczne złote akcenty i gwiazdki `★` zostały w pełni odseparowane wyłącznie dla motywu `🎄 Lampki` (`CHRISTMAS`).
- **Naturalny efekt bokeh śniegu w aplikacji:** w trybie `WINTER` płatki śniegu są mniejsze, delikatniejsze i miękko rozmyte bez złotych gwiazdek.

## Co nowego w v6.8
- **Zestaw testów jednostkowych JUnit dla kluczowej logiki aplikacji:** dodano testy weryfikujące cyklowanie ON/OFF oraz sezonowe (`cyclePhaseOn`), sumowanie składników i przekroczenia górnych limitów EFSA (`analyzeIngredientOverlaps`), reguły podświetlania „tylko przy znanej godzinie” (`getDueWindowStartTime`) oraz czyszczenie próbek uczenia godzin przy cofaniu dawki.
- **Brak zmian w zachowaniu aplikacji i UI:** wydanie koncentruje się na stabilności i automatycznej weryfikacji logiki domenowej.

## Co nowego w v6.7
- **Czyszczenie próbek uczenia godzin przy cofaniu dawki:** gdy cofniesz dzisiaj odhaczoną dawkę (przyciskiem `−` w aplikacji, przez `↶ Cofnij` na widgecie albo potwierdzony reset), aplikacja od razu usuwa dzisiejszą próbkę z historii uczenia (`learn_...`), więc przypadkowe kliknięcie nie zaburza nawyku.
- **Asymetryczna ochrona gotowych kafelków na widgetach 4×2 i 4×1 (Opcja 2):** zaliczanie dawki nadal działa **1 kliknięciem**, ale wyzerowanie gotowego kafelka (`1/1`, `2/2` → `0`) wymaga **2 stuknięć w ciągu ~4,5 s** (1. stuknięcie pokazuje pigułkę **`Cofnąć?`** / **`Reset?`** w różowo-koralowej ramce).
- **Szybkie `↶ Cofnij` na widgecie 4×2 (Opcja 3):** przez ~10 s po każdym odhaczeniu dawki, zaliczeniu całej pory dnia, kliknięciu wody albo potwierdzonym resecie w dolnym pasku pojawia się pigułka **`↶ Cofnij`**, która dokładnie przywraca poprzedni stan (liczbę dawek, godziny wzięcia, próbki uczenia, zapas oraz licznik wody).
