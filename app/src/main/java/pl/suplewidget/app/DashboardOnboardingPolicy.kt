package pl.suplewidget.app

/**
 * Czyste reguły widoczności elementów onboardingowych na Pulpicie oraz
 * jednorazowej prośby o uprawnienie POST_NOTIFICATIONS (Android 13+).
 */
object DashboardOnboardingPolicy {

    const val ANDROID_TIRAMISU_API = 33

    /**
     * Górny blok statystyk (pierścień postępu, passa, przycisk „Zamroź”)
     * oraz pasek „Ostatnie 7 dni” są ukryte, dopóki użytkownik nie doda pierwszego suplementu.
     */
    fun shouldShowDashboardStats(supplementCount: Int): Boolean {
        return supplementCount > 0
    }

    /**
     * Gdy lista suplementów jest pusta, a licznik wody włączony, przenosimy kartę wody
     * poniżej karty powitalnej z szablonami, aby nie zajmowała góry ekranu.
     */
    fun shouldPlaceWaterBelowWelcome(
        supplementCount: Int,
        waterTrackerEnabled: Boolean
    ): Boolean {
        return supplementCount <= 0 && waterTrackerEnabled
    }

    /**
     * Jednorazowa karta „Dodaj widget na pulpit” pojawia się dopiero po dodaniu co najmniej
     * jednego suplementu, gdy brak aktywnego widgetu 4×2 ani 4×1 na ekranie głównym
     * i użytkownik wcześniej jej nie zamknął.
     */
    fun shouldShowAddWidgetCard(
        supplementCount: Int,
        hasActiveWidget: Boolean,
        dismissed: Boolean
    ): Boolean {
        return supplementCount > 0 && !hasActiveWidget && !dismissed
    }

    /**
     * Automatyczna, jednorazowa prośba o uprawnienie POST_NOTIFICATIONS (z polskim wyjaśnieniem)
     * wyzwalana w naturalnym momencie (np. tuż po dodaniu pierwszego suplementu),
     * nigdy na pustym ekranie startowym ani ponownie po wcześniejszym zapytaniu.
     */
    fun shouldPromptNotificationPermission(
        sdkInt: Int,
        supplementCount: Int,
        notificationsEnabled: Boolean,
        permissionGranted: Boolean,
        alreadyPrompted: Boolean
    ): Boolean {
        return sdkInt >= ANDROID_TIRAMISU_API &&
            supplementCount > 0 &&
            notificationsEnabled &&
            !permissionGranted &&
            !alreadyPrompted
    }

    /**
     * Dyskretna, jednorazowa karta na Pulpicie przypominająca o zgodzie POST_NOTIFICATIONS
     * dla użytkownika, który ma już suplementy na Androidzie 13+, ale nie przyznał jeszcze zgody
     * i nie zamknął / nie widział jednorazowej prośby.
     */
    fun shouldShowNotificationPermissionCard(
        sdkInt: Int,
        supplementCount: Int,
        notificationsEnabled: Boolean,
        permissionGranted: Boolean,
        alreadyPrompted: Boolean
    ): Boolean {
        return shouldPromptNotificationPermission(
            sdkInt = sdkInt,
            supplementCount = supplementCount,
            notificationsEnabled = notificationsEnabled,
            permissionGranted = permissionGranted,
            alreadyPrompted = alreadyPrompted
        )
    }
}
