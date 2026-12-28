# SupleWidget 8.0 — Dopracowane Karty, Etykiety „Ter./Nast.” i Kontrast Obręczy

Nowoczesna aplikacja do śledzenia suplementacji z inteligentnie skalowanymi widgetami (4×2 i 4×1), cyklowaniem, sumowaniem składników, szybkim licznikiem wody i podświetlaniem krawędziowym (*OLED Edge Lighting*).

## Co nowego w v8.0
- **Czysty górny wiersz zaliczonych kart zestawów (Pulpit):** usunięto nadmiarowe zielone kółko `✓` obok ikony w górnym pasku karty po zaliczeniu 100% dawek, dzięki czemu plakietka zestawu (np. `4 w 1`) i przycisk edycji (ołówek) mają pełny margines i nigdy nie są przycinane.
- **Rozróżnienie `Ter.:` i `Nast.:` na górnej belce widgetu:** etykieta kolejnego suplementu pokazuje `Ter.:` wyłącznie wtedy, gdy aktualna godzina mieści się w bieżącej porze dnia suplementu, w oknie `±60 min` od jego przewidywanej godziny lub dawka jest już aktywna/zaległa; w przypadku późniejszej pory dnia (np. wieczornej Kreatyny o `~20:12` oglądanej o `15:48`) wyświetla `Nast.:`.
- **Wyraźniejszy kontrast czerwonych segmentów pominiętych dawek:** wzmocniono karmazynowy odcień (`#FF4D6D`), poświatę (`#59F43F5E`) oraz kontrast napisu w środku obręczy w `DayProgressRingRenderer` (również w trybie ciągłym dla > 8 dawek), zapewniając jednakową czytelność na Pulpicie, w Historii i na widgecie.

## Co nowego w v7.9
- **Segmentowane obręcze postępu w „Ostatnie 7 dni” i „Historii”:** zastąpiono pełne kółka i pomarańczową pigułkę „½” wspólnym, antyaliasowanym rendererem obręczy (`DayProgressRingRenderer`) — identycznym na widgecie 4×2 (Bitmap w `RemoteViews`) oraz w aplikacji (Pulpit i zakładka Historia). Liczba segmentów odpowiada liczbie zaplanowanych dawek (1 = pełny okrąg, 2–8 = wyraźne równe segmenty z przerwami, > 8 = płynny pierścień dwukolorowy).
- **Czytelna semantyka stanów dnia:** dzisiejszy dzień w trakcie pokazuje świecące turkusowe segmenty + neutralny grafit za pozostałe dawki i licznik `X/Y`, dzień zaliczony w 100% — szmaragdową obręcz z poświatą i `✓`, miniony dzień niepełny — zielone (wzięte) i karmazynowo-czerwone (pominięte) segmenty z `X/Y`, miniony dzień `0/N` — czerwoną obręcz z `0/N`, a dzień zamrożony — mroźne niebieskie kółko z płatkiem śniegu.
- **Legenda i klikalność:** w prawym górnym rogu karty „Ostatnie 7 dni” na Pulpicie dodano subtelną legendę `Zielone = wzięte • Czerwone = pominięte`, a na widgecie zachowano `Dziś: X/Y (ZZ%)` i pełną klikalność każdego dnia.

## Co nowego w v7.8
- **Pełny, czytelny opis na kartach pojedynczych suplementów:** zwiększono limit linii opisu (`maxLines = 4`) i rozdzielono kluczową porę wraz z dawką (np. `🌙 Wieczór • 1 porcja (5 g)`) od pełnej nazwy produktu poniżej, dzięki czemu opisy na wyrównanych kartach nie urywają się przedwcześnie.
- **100% odcięcie prześwitu pod dolnym paskiem nawigacji:** zastąpiono pojedynczy półprzezroczysty gradient dwuwarstwową osłoną dopasowaną kolorem do aktywnego motywu — 22 dp miękkiego zaniku nad paskiem i pełne 100% nieprzezroczystego krycia przez cały obszar pod paskiem aż do samej dolnej krawędzi ekranu (wraz ze strefą przycisków systemowych Androida).

## Co nowego w v7.7
- **Wyśrodkowana karta podsumowania na Pulpicie:** prawa kolumna obok pierścienia postępu jest równo wyśrodkowana pionowo i poziomo (pigułka `🔥 X DNI PASSA`, linia `🏆 Rekord: X dni • Miesiąc: XX%` oraz szeroki przycisk `❄️ Zamroź`), a zdublowany napis rekordu usunięto z karty „Ostatnie 7 dni”.
- **Brak przebijania tekstu za dolnym paskiem nawigacji:** zwiększono krycie pływającego paska nawigacji do ~95% i dodano wygaszającą, nieprzezroczystą u dołu warstwę osłony sięgającą aż pod systemowy pasek przycisków Androida wraz z powiększonym dolnym odstępem we wszystkich 4 zakładkach.
- **Czystsze i równe karty suplementów:** dla pojedynczych suplementów (1 pozycja) ukryto znacznik `1 w 1` oraz przycisk `▾ Rozwiń (0/1)` (zostają wyłącznie dla zestawów ≥ 2 składników), a sąsiednie karty w wierszu 2-kolumnowym mają teraz identyczną wysokość z paskiem postępu i przyciskami akcji dociśniętymi do dolnej krawędzi.

## Co nowego w v7.6
- **Czystsze karty suplementów i Pulpit:** usunięto zdublowaną trzecią pigułkę godziny na zaliczonych kartach wielodawkowych (zostają wyłącznie ponumerowane godziny dla każdej dawki), zastąpiono ucięte „% •” obok przycisku „Zamroź” pełną etykietą `Miesiąc: XX%`, a z okna szczegółów dnia usunięto zbędne słowo „Niezamrożony” dla zwykłych dni.
- **Lepszy podpis dawki na widgecie 4×2 / 4×1 i czyste nazwy zapasów:** druga linijka widgetu nie ucina już „1 porcja” (i preferuje konkretną gramaturę/dawkę np. `5 g`, `2000 IU` zamiast ogólnego „1 porcja”), a lista „Zapasy w opakowaniach” pokazuje czyste nazwy produktów bez dopisywania grupy w nawiasach.
- **Uporządkowane zakładki Ustawienia i Narzędzia:** usunięto zdublowane skróty („Narzędzia” i „Kopia zapasowa JSON” z sekcji System w Ustawieniach oraz duplikaty „Raportu 7 dni” — raport zostaje wyłącznie w Historii, a kafelek w Ustawieniach zastąpiono skrótem „Powiadomienia”), a wiersz „Cel nawodnienia” automatycznie ukrywa się, gdy licznik wody jest wyłączony.

## Co nowego w v7.5
- **Stały, pływający dolny pasek nawigacji z 4 zakładkami:** *Pulpit*, *Narzędzia*, *Historia* i *Ustawienia* działają teraz jako przełączane widoki wewnątrz głównego ekranu nad stale przypiętym paskiem zakładek (bez zamykania nakładkowych okien, bez uchwytów Bottom Sheeta i przycisków „X”), z aktywnym szmaragdowo-turkusowym podświetleniem, odpowiednim dolnym odstępem nad paskiem oraz obsługą systemowego przycisku Wstecz (powrót na Pulpit, a z Pulpitu wyjście).
- **Naprawiona 1-kolumnowa karta „Zapasy w opakowaniach”:** każdy suplement zajmuje pełną szerokość karty — po lewej ikona i nazwa bez zdublowanych dopisków grupy w nawiasach (np. `Witaminy` zamiast `Witaminy (Witaminy)`), po prawej zawsze pełny licznik i procent (np. `52/60 • 83%`), a poniżej cienki pasek postępu na całą szerokość wiersza.
- **Spójny ekran „Ustawienia” i „Narzędzia”:** kolorowe emoji zastąpiono minimalistycznymi ikonami wektorowymi (`VectorDrawable`) w ciemnych szklanych kółkach z subtelnym akcentem kolorystycznym, a kafelek „Raport 7 dni” w Ustawieniach płynnie przełącza na zakładkę *Historia*.

## Co nowego w v7.4
- **Odświeżone wnętrze aplikacji w stylu „Liquid Obsidian Glass”:** głębokie ciemne tło z subtelną górną poświatą dopasowaną do aktywnego motywu, karty z ciemnego przydymionego szkła z ostrą krawędziową ramką, czytelniejsza hierarchia kart suplementów (pora dnia, dawka, znacznik „Kończy się”, cienki pasek postępu, szmaragdowy znacznik `✓` oraz bursztynowa ramka `● TERAZ`) i pływający szklany dolny pasek nawigacji (`Pulpit` / `Narzędzia` / `+` / `Historia` / `Ustawienia`) w pełni respektujący `WindowInsets`.
- **Kompaktowy 2-kolumnowy blok podsumowania:** po lewej pierścień postępu dziennego z dużym procentem i liczbą porcji, po prawej szklana karta nawodnienia z szybkim `+250 ml`; po wyłączeniu licznika wody pierścień elegancko rozciąga się na całą szerokość razem ze statystykami passy i regularności.
- **Szybkie szablony startowe (onboarding dla pustej listy):** przy pierwszym uruchomieniu lub pustej liście zamiast pustego ekranu wyświetlana jest karta powitalna z 3 gotowymi zestawami do włączenia 1 kliknięciem (*Podstawa zdrowotna*, *Zestaw treningowy*, *Spokojny sen i regeneracja*) oraz przyciskiem „Dodaj własny ręcznie”, z pełną wsteczną kompatybilnością dla dotychczasowych danych użytkowników.

## Co nowego w v7.3
- **Uproszczone Ustawienia i sekcja „Narzędzia”:** usunięto pole tokena GitHub i zawiłe pod-przełączniki uczenia godzin (zastąpione jednym przełącznikiem „Podświetlaj bieżącą porę”), dodano proste przełączniki „Pokaż licznik wody” oraz „Pokaż zbiorczy przycisk pory dnia na widgecie” (z automatycznym chowaniem przy ≤ 2 kafelkach), rozdzielono motywy na rzędy „Codzienne” i „Sezonowe”, a zastrzeżenie niemedyczne i linki prawne zostawiono wyłącznie w oknie „O aplikacji”. Analizę EFSA/interakcji i konfigurację cyklowania przeniesiono do nowego okna **Narzędzia**.
- **Lepszy widget 4×2 i 4×1:** odchudzono górną belkę (obecna passa po lewej, procent dnia po prawej; rekord tylko gdy jest ściśle wyższy od bieżącej passy), dodano wyraźną ciepłą bursztynową poświatę i ramkę dla aktywnych kafelków `● TERAZ` we wszystkich ciemnych/zimowych motywach oraz praktyczną drugą linijkę z licznikiem, porcją i porą dnia (np. `0/1 • 5 g • Po treningu`).
- **Szybkie zapasy i rozwijane zestawy:** na karcie suplementu pojawia się dyskretny znacznik `⚠ Kończy się (X) • + Nowe` z szybkim uzupełnianiem opakowania, a zgrupowane zestawy można rozwinąć w aplikacji, aby zaliczyć cały zestaw albo odhaczyć/pominąć pojedynczy składnik.
- **Klikalne kółka ostatnich 7 dni i dopracowane powiadomienia:** stuknięcie wybranego dnia w aplikacji lub na widgecie otwiera Bottom Sheet ze szczegółami tego dnia (przyjęte suplementy z godzinami, czego zabrakło i status zamrożenia), a powiadomienia mają akcje `✓ Wzięte` i `Za 30 min` z automatycznym anulowaniem drzemki po odhaczeniu.

## Co nowego w v7.2
- **Dwa warianty dystrybucji (`direct` i `play`) + Android 16 (SDK 36):** dodano product flavors zachowujące wspólne `applicationId = "pl.suplewidget.app"`. Wariant `direct` w 100% zachowuje auto-aktualizacje z GitHub Releases, natomiast wariant `play` (budowany jako podpisany `.aab`) wyłącza self-updater i usuwa uprawnienie `REQUEST_INSTALL_PACKAGES` z manifestu.
- **Nowy panel „O aplikacji” i zastrzeżenia informacyjne:** dodano Bottom Sheet „O aplikacji” (dostępny w Ustawieniach w obu wariantach oraz pod plakietką wersji w wariancie `play`) z numerem wersji, zastrzeżeniem niemedycznym, linkami do Polityki prywatności i Regulaminu oraz informacją o licencjach Open Source. Zastrzeżenie informacyjne dodano również w sekcji analizy składników, interakcji i limitów EFSA.
- **Obsługa edge-to-edge (`WindowInsets`) dla Androida 15/16:** bezpieczne odsunięcie zawartości głównego ekranu oraz paneli Bottom Sheet od paska statusu, wycięcia ekranu, paska nawigacji i klawiatury.
- **Dwujęzyczne strony prawne i rozszerzony workflow CI:** dodano strony `privacy.html` i `terms.html` (PL/EN) dla GitHub Pages oraz automatyczne uruchamianie testów `testDirectDebugUnitTest` i budowanie zarówno APK (`assembleDirectRelease`), jak i paczki Google Play AAB (`bundlePlayRelease`).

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
