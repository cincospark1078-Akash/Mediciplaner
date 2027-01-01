package com.mediciplanner.app

import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.util.Log
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.content.ContextCompat
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.viewModelScope
import com.mediciplanner.app.core.theme.AppThemeMode
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.core.util.AppLanguage
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.preferences.ThemePreferences
import com.mediciplanner.app.data.repository.OngoingReminderRecalculator
import com.mediciplanner.app.notification.NotificationHelper
import com.mediciplanner.app.notification.ReminderConstants
import com.mediciplanner.app.notification.ReminderReceiver
import com.mediciplanner.app.ui.navigation.AppNavigation
import com.mediciplanner.app.ui.navigation.AppRoutes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

class MainViewModel(
    private val themePreferences: ThemePreferences
) : ViewModel() {

    val persistedTheme: StateFlow<AppThemeMode> = themePreferences.themeModeFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = AppThemeMode.NEUTRAL
        )

    val isFirstLaunch: StateFlow<Boolean?> = themePreferences.isFirstLaunchFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.Eagerly,
            initialValue = null
        )

    val isOnboardingCompleted: StateFlow<Boolean> = themePreferences.isOnboardingCompletedFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    val isDarkTheme: StateFlow<Boolean> = themePreferences.isDarkModeFlow
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = false
        )

    private val _previewTheme = MutableStateFlow<AppThemeMode?>(null)
    val previewTheme: StateFlow<AppThemeMode?> = _previewTheme.asStateFlow()

    fun previewTheme(mode: AppThemeMode) {
        _previewTheme.value = mode
    }

    fun saveTheme(mode: AppThemeMode) {
        _previewTheme.value = mode
        viewModelScope.launch {
            themePreferences.setThemeMode(mode)
            themePreferences.setFirstLaunch(false)
            themePreferences.setOnboardingCompleted(true)
        }
    }
}

typealias ThemeViewModel = MainViewModel

class MainViewModelFactory(
    private val themePreferences: ThemePreferences
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return MainViewModel(themePreferences) as T
    }
}

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels {
        val app = application as MediciApplication
        MainViewModelFactory(app.themePreferences)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        AppLanguage.apply(this)

        enableEdgeToEdge()

        // Request POST_NOTIFICATIONS permission on Android 13+
        requestNotificationPermissionIfNeeded()

        // Handle notification tap action once on cold start (not on rotation/recreation)
        val isFromNotification = if (savedInstanceState == null) {
            handleNotificationTap(intent)
        } else {
            false
        }

        setContent {
            val persistedMode by viewModel.persistedTheme.collectAsStateWithLifecycle()
            val previewMode by viewModel.previewTheme.collectAsStateWithLifecycle()
            val isFirstLaunch by viewModel.isFirstLaunch.collectAsStateWithLifecycle()
            val isDarkTheme by viewModel.isDarkTheme.collectAsStateWithLifecycle()

            val activeTheme = previewMode ?: persistedMode
            val view = LocalView.current
            if (!view.isInEditMode) {
                LaunchedEffect(view, isDarkTheme) {
                    val barStyle = if (isDarkTheme) {
                        SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
                    } else {
                        SystemBarStyle.light(
                            android.graphics.Color.TRANSPARENT,
                            android.graphics.Color.TRANSPARENT
                        )
                    }
                    enableEdgeToEdge(
                        statusBarStyle = barStyle,
                        navigationBarStyle = barStyle
                    )
                    val insetsController = WindowCompat.getInsetsController(window, view)
                    insetsController.isAppearanceLightStatusBars = !isDarkTheme
                    insetsController.isAppearanceLightNavigationBars = !isDarkTheme
                }
            }

            MediciTheme(themeMode = activeTheme, isDarkTheme = isDarkTheme) {
                Surface(
                    modifier = Modifier.fillMaxSize(),
                    color = MediciTheme.tokens.surface
                ) {
                    AppNavigation(
                        currentTheme = activeTheme,
                        isFirstLaunch = isFirstLaunch,
                        onThemeSelected = { newMode ->
                            viewModel.previewTheme(newMode)
                        },
                        onSaveThemePermanently = { confirmedMode ->
                            viewModel.saveTheme(confirmedMode)
                        },
                        startDestination = if (isFromNotification) AppRoutes.HOME else AppRoutes.SPLASH
                    )
                }
            }
        }
    }

    override fun onResume() {
        super.onResume()
        val wasEnglish = AppLanguage.isEnglish()
        val applied = AppLanguage.apply(this)
        if (wasEnglish != (applied == AppLanguage.ENGLISH)) {
            NotificationHelper.createNotificationChannel(AppLanguage.localizedContext(this))
        }
        (application as? MediciApplication)?.scheduleOngoingSafetyCheckIfNeeded()
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleNotificationTap(intent)
    }

    /**
     * CRITICAL REQUIREMENT:
     * When user taps the main body of the notification, the app opens directly to Home Screen
     * and immediately marks that specific reminder as "Taken" in the Room Database.
     */
    internal fun handleNotificationTap(intent: Intent?): Boolean {
        if (intent == null) return false
        if (intent.action != ReminderConstants.ACTION_NOTIFICATION_TAP) return false

        val reminderId = intent.getStringExtra(ReminderConstants.EXTRA_REMINDER_ID)
            ?.takeIf { it.isNotBlank() }
        val type = intent.getStringExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE)
            ?: ReminderConstants.TYPE_MEDICINE
        val hasPatientExtra = intent.hasExtra(ReminderConstants.EXTRA_PATIENT_ID)
        val rawPatientId = if (hasPatientExtra) intent.getLongExtra(ReminderConstants.EXTRA_PATIENT_ID, -1L) else null
        val date = intent.getStringExtra(ReminderConstants.EXTRA_DATE)
        val slotName = intent.getStringExtra(ReminderConstants.EXTRA_SLOT)

        // Consume all notification extras and action immediately so configuration changes/re-reads cannot replay the tap
        consumeNotificationExtras(intent)

        if (type !in ALLOWED_NOTIFICATION_TYPES) {
            return false
        }

        val notificationManager = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager

        if (type == ReminderConstants.TYPE_SLOT_GROUP) {
            if (hasPatientExtra && (rawPatientId == null || rawPatientId < 0L)) return false
            if (!ReminderReceiver.isValidIsoDate(date)) return false
            val slot = slotName?.let { runCatching { DoseSlot.valueOf(it) }.getOrNull() } ?: return false
            val notificationId = "slot_group_${rawPatientId ?: "null"}_${date}_${slot.name}".hashCode()
            notificationManager.cancel(notificationId)
            return true
        }

        if (reminderId == null) return false

        // 1. Dismiss notification using deterministic ID derived from validated reminderId
        val notificationId = reminderId.hashCode()
        notificationManager.cancel(notificationId)

        // 2. If medicine reminder, immediately mark as TAKEN in Room Database and cancel alarm
        if (type == ReminderConstants.TYPE_MEDICINE) {
            if (!ReminderReceiver.inFlightReminderIds.add(reminderId)) return true
            lifecycleScope.launch(Dispatchers.IO) {
                try {
                    val app = application as MediciApplication
                    val existing = app.reminderRepository.getReminderById(reminderId)
                    app.reminderScheduler.cancelReminder(reminderId)
                    if (existing == null || existing.status != ReminderStatus.PENDING) {
                        return@launch
                    }
                    if (existing.patientId != null && app.database.patientDao().isPatientArchived(existing.patientId) == true) {
                        return@launch
                    }

                    val nowIso = LocalDateTime.now().format(DateTimeFormatter.ISO_LOCAL_DATE_TIME)
                    val take = app.prescriptionRepository.takeDose(reminderId, nowIso, onlyPending = true)
                    if (!take.newlyTaken) return@launch
                    val stockResult = take.stock
                    if (stockResult != null && (stockResult.crossedLowStockThreshold || stockResult.wasInsufficientStock)) {
                        app.reminderScheduler.notifyLowStockForPatient(
                            medicineId = stockResult.medicine.id,
                            medicineName = stockResult.medicine.name,
                            patientId = existing.patientId,
                            daysRemaining = stockResult.daysRemaining
                        )
                    }
                    val knownMedicine = stockResult?.medicine
                    if (knownMedicine == null || (!knownMedicine.isAsNeeded && knownMedicine.durationDays == null)) {
                        val affectedMedicineId = knownMedicine?.id
                            ?: app.prescriptionRepository.getDoseScheduleById(existing.doseScheduleId)?.medicineId
                        if (affectedMedicineId != null) {
                            OngoingReminderRecalculator.recalculateOngoingRemindersForMedicine(
                                medicineId = affectedMedicineId,
                                prescriptionRepository = app.prescriptionRepository,
                                reminderRepository = app.reminderRepository,
                                reminderScheduler = app.reminderScheduler
                            )
                        }
                    }
                    if (BuildConfig.DEBUG) {
                        Log.d("MainActivity", "Notification body tap: marked reminder as TAKEN in database")
                    }
                } catch (e: Exception) {
                    if (BuildConfig.DEBUG) {
                        Log.e("MainActivity", "Error marking reminder as taken on notification tap", e)
                    }
                } finally {
                    ReminderReceiver.inFlightReminderIds.remove(reminderId)
                }
            }
        }
        return true
    }

    private fun consumeNotificationExtras(intent: Intent) {
        intent.removeExtra(ReminderConstants.EXTRA_REMINDER_ID)
        intent.removeExtra(ReminderConstants.EXTRA_NOTIFICATION_ID)
        intent.removeExtra(ReminderConstants.EXTRA_NOTIFICATION_TYPE)
        intent.removeExtra(ReminderConstants.EXTRA_PATIENT_ID)
        intent.removeExtra(ReminderConstants.EXTRA_DATE)
        intent.removeExtra(ReminderConstants.EXTRA_SLOT)
        if (intent.action == ReminderConstants.ACTION_NOTIFICATION_TAP) {
            intent.action = null
        }
    }

    companion object {
        private val ALLOWED_NOTIFICATION_TYPES = setOf(
            ReminderConstants.TYPE_MEDICINE,
            ReminderConstants.TYPE_FOLLOWUP,
            ReminderConstants.TYPE_SLOT_GROUP
        )
    }

    private fun requestNotificationPermissionIfNeeded() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val permission = android.Manifest.permission.POST_NOTIFICATIONS
            if (ContextCompat.checkSelfPermission(this, permission) != PackageManager.PERMISSION_GRANTED) {
                requestPermissions(arrayOf(permission), 1001)
            }
        }
    }
}
