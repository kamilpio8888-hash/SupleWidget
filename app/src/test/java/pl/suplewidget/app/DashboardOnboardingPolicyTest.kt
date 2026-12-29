package pl.suplewidget.app

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DashboardOnboardingPolicyTest {

    @Test
    fun zeroSupplements_hidesDashboardStatsAndWidgetCard_andMovesWaterBelowWelcomeWhenEnabled() {
        assertFalse(DashboardOnboardingPolicy.shouldShowDashboardStats(supplementCount = 0))
        assertFalse(
            DashboardOnboardingPolicy.shouldShowAddWidgetCard(
                supplementCount = 0,
                hasActiveWidget = false,
                dismissed = false
            )
        )
        assertTrue(
            DashboardOnboardingPolicy.shouldPlaceWaterBelowWelcome(
                supplementCount = 0,
                waterTrackerEnabled = true
            )
        )
        assertFalse(
            DashboardOnboardingPolicy.shouldPlaceWaterBelowWelcome(
                supplementCount = 0,
                waterTrackerEnabled = false
            )
        )
    }

    @Test
    fun atLeastOneSupplement_showsDashboardStats_andReturnsWaterToHeroRow() {
        assertTrue(DashboardOnboardingPolicy.shouldShowDashboardStats(supplementCount = 1))
        assertTrue(DashboardOnboardingPolicy.shouldShowDashboardStats(supplementCount = 4))
        assertFalse(
            DashboardOnboardingPolicy.shouldPlaceWaterBelowWelcome(
                supplementCount = 1,
                waterTrackerEnabled = true
            )
        )
    }

    @Test
    fun addWidgetCard_visibleOnlyWithSupplement_noActiveWidget_andNotDismissed() {
        assertTrue(
            DashboardOnboardingPolicy.shouldShowAddWidgetCard(
                supplementCount = 1,
                hasActiveWidget = false,
                dismissed = false
            )
        )
        assertTrue(
            DashboardOnboardingPolicy.shouldShowAddWidgetCard(
                supplementCount = 3,
                hasActiveWidget = false,
                dismissed = false
            )
        )
    }

    @Test
    fun addWidgetCard_hiddenWhenActiveWidgetDetected() {
        assertFalse(
            DashboardOnboardingPolicy.shouldShowAddWidgetCard(
                supplementCount = 1,
                hasActiveWidget = true,
                dismissed = false
            )
        )
    }

    @Test
    fun addWidgetCard_hiddenWhenDismissedByUser() {
        assertFalse(
            DashboardOnboardingPolicy.shouldShowAddWidgetCard(
                supplementCount = 2,
                hasActiveWidget = false,
                dismissed = true
            )
        )
    }

    @Test
    fun notificationPrompt_triggersOnceAfterFirstSupplementOnAndroid13Plus() {
        assertTrue(
            DashboardOnboardingPolicy.shouldPromptNotificationPermission(
                sdkInt = 33,
                supplementCount = 1,
                notificationsEnabled = true,
                permissionGranted = false,
                alreadyPrompted = false
            )
        )
        assertTrue(
            DashboardOnboardingPolicy.shouldPromptNotificationPermission(
                sdkInt = 36,
                supplementCount = 3,
                notificationsEnabled = true,
                permissionGranted = false,
                alreadyPrompted = false
            )
        )
    }

    @Test
    fun notificationPrompt_suppressedWhenEmpty_preAndroid13_granted_alreadyPrompted_orDisabled() {
        // 0 suplementów (pusty ekran startowy) -> nie pytamy
        assertFalse(
            DashboardOnboardingPolicy.shouldPromptNotificationPermission(
                sdkInt = 33,
                supplementCount = 0,
                notificationsEnabled = true,
                permissionGranted = false,
                alreadyPrompted = false
            )
        )
        // Android 12 i starsze (SDK < 33) -> brak uprawnienia runtime POST_NOTIFICATIONS
        assertFalse(
            DashboardOnboardingPolicy.shouldPromptNotificationPermission(
                sdkInt = 32,
                supplementCount = 1,
                notificationsEnabled = true,
                permissionGranted = false,
                alreadyPrompted = false
            )
        )
        // Uprawnienie już przyznane
        assertFalse(
            DashboardOnboardingPolicy.shouldPromptNotificationPermission(
                sdkInt = 35,
                supplementCount = 2,
                notificationsEnabled = true,
                permissionGranted = true,
                alreadyPrompted = false
            )
        )
        // Już pytano (po odmowie nie wracamy z popupem)
        assertFalse(
            DashboardOnboardingPolicy.shouldPromptNotificationPermission(
                sdkInt = 35,
                supplementCount = 2,
                notificationsEnabled = true,
                permissionGranted = false,
                alreadyPrompted = true
            )
        )
        // Powiadomienia wyłączone w ustawieniach
        assertFalse(
            DashboardOnboardingPolicy.shouldPromptNotificationPermission(
                sdkInt = 35,
                supplementCount = 2,
                notificationsEnabled = false,
                permissionGranted = false,
                alreadyPrompted = false
            )
        )
    }

    @Test
    fun notificationCard_visibleOnlyForExistingUserOnAndroid13PlusWithoutPermissionOrPriorPrompt() {
        assertTrue(
            DashboardOnboardingPolicy.shouldShowNotificationPermissionCard(
                sdkInt = 33,
                supplementCount = 2,
                notificationsEnabled = true,
                permissionGranted = false,
                alreadyPrompted = false
            )
        )
        assertFalse(
            DashboardOnboardingPolicy.shouldShowNotificationPermissionCard(
                sdkInt = 33,
                supplementCount = 0,
                notificationsEnabled = true,
                permissionGranted = false,
                alreadyPrompted = false
            )
        )
        assertFalse(
            DashboardOnboardingPolicy.shouldShowNotificationPermissionCard(
                sdkInt = 32,
                supplementCount = 2,
                notificationsEnabled = true,
                permissionGranted = false,
                alreadyPrompted = false
            )
        )
        assertFalse(
            DashboardOnboardingPolicy.shouldShowNotificationPermissionCard(
                sdkInt = 35,
                supplementCount = 2,
                notificationsEnabled = true,
                permissionGranted = true,
                alreadyPrompted = false
            )
        )
        assertFalse(
            DashboardOnboardingPolicy.shouldShowNotificationPermissionCard(
                sdkInt = 35,
                supplementCount = 2,
                notificationsEnabled = true,
                permissionGranted = false,
                alreadyPrompted = true
            )
        )
        assertFalse(
            DashboardOnboardingPolicy.shouldShowNotificationPermissionCard(
                sdkInt = 35,
                supplementCount = 2,
                notificationsEnabled = false,
                permissionGranted = false,
                alreadyPrompted = false
            )
        )
    }
}
