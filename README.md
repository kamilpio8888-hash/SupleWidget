# SupleWidget 6.8 — Testy Jednostkowe Kluczowej Logiki

Nowoczesna aplikacja do śledzenia suplementacji z inteligentnie skalowanymi widgetami (4×2 i 4×1), cyklowaniem, sumowaniem składników, szybkim licznikiem wody i podświetlaniem krawędziowym (*OLED Edge Lighting*).

## Co nowego w v6.8
- **Zestaw testów jednostkowych JUnit dla kluczowej logiki aplikacji:** dodano testy weryfikujące cyklowanie ON/OFF oraz sezonowe (`cyclePhaseOn`), sumowanie składników i przekroczenia górnych limitów EFSA (`analyzeIngredientOverlaps`), reguły podświetlania „tylko przy znanej godzinie” (`getDueWindowStartTime`) oraz czyszczenie próbek uczenia godzin przy cofaniu dawki.
- **Brak zmian w zachowaniu aplikacji i UI:** wydanie koncentruje się na stabilności i automatycznej weryfikacji logiki domenowej.

## Co nowego w v6.7
- **Czyszczenie próbek uczenia godzin przy cofaniu dawki:** gdy cofniesz dzisiaj odhaczoną dawkę (przyciskiem `−` w aplikacji, przez `↶ Cofnij` na widgecie albo potwierdzony reset), aplikacja od razu usuwa dzisiejszą próbkę z historii uczenia (`learn_...`), więc przypadkowe kliknięcie nie zaburza nawyku.
- **Asymetryczna ochrona gotowych kafelków na widgetach 4×2 i 4×1 (Opcja 2):** zaliczanie dawki nadal działa **1 kliknięciem**, ale wyzerowanie gotowego kafelka (`1/1`, `2/2` → `0`) wymaga **2 stuknięć w ciągu ~4,5 s** (1. stuknięcie pokazuje pigułkę **`Cofnąć?`** / **`Reset?`** w różowo-koralowej ramce).
- **Szybkie `↶ Cofnij` na widgecie 4×2 (Opcja 3):** przez ~10 s po każdym odhaczeniu dawki, zaliczeniu całej pory dnia, kliknięciu wody albo potwierdzonym resecie w dolnym pasku pojawia się pigułka **`↶ Cofnij`**, która dokładnie przywraca poprzedni stan (liczbę dawek, godziny wzięcia, próbki uczenia, zapas oraz licznik wody).
