package com.mediciplanner.app

import android.content.Context
import androidx.activity.OnBackPressedDispatcher
import androidx.activity.compose.LocalOnBackPressedDispatcherOwner
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeUp
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import org.junit.Assert.assertEquals
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.data.local.MediciDatabase
import com.mediciplanner.app.data.local.entity.DoseScheduleEntity
import com.mediciplanner.app.data.local.entity.DoseSlot
import com.mediciplanner.app.data.local.entity.FoodRule
import com.mediciplanner.app.data.local.entity.MedicineEntity
import com.mediciplanner.app.data.local.entity.MedicineType
import com.mediciplanner.app.data.local.entity.PrescriptionEntity
import com.mediciplanner.app.data.local.entity.ReminderEntity
import com.mediciplanner.app.data.local.entity.ReminderStatus
import com.mediciplanner.app.data.repository.PrescriptionRepository
import com.mediciplanner.app.data.repository.ReminderRepository
import com.mediciplanner.app.ui.navigation.AppShell
import com.mediciplanner.app.ui.navigation.BottomNavDestination
import com.mediciplanner.app.ui.screens.track.TrackScreen
import com.mediciplanner.app.ui.screens.track.TrackViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalCoroutinesApi::class)
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w360dp-h800dp")
class TrackCompactViewportUiTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    private lateinit var database: MediciDatabase
    private lateinit var prescriptionRepository: PrescriptionRepository
    private lateinit var reminderRepository: ReminderRepository
    private val createdViewModels = mutableListOf<ViewModel>()

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
        createdViewModels.clear()
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, MediciDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        prescriptionRepository = PrescriptionRepository(database.prescriptionDao())
        reminderRepository = ReminderRepository(database.reminderDao())
    }

    @After
    fun tearDown() = runBlocking {
        createdViewModels.forEach { vm ->
            vm.viewModelScope.cancel()
            vm.viewModelScope.coroutineContext[Job]?.join()
        }
        createdViewModels.clear()
        Dispatchers.resetMain()
        database.close()
    }

    @Test
    fun compactViewport_withBottomNavOverlay_primaryControlsInBoundsAndLastDoseClearsNavBar() = runBlocking<Unit> {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val startDate = fixedToday.minusDays(1)
        val dateIso = startDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val presc = PrescriptionEntity(
            id = "pres-compact",
            date = dateIso,
            doctorName = "ডা. কামাল",
            createdAt = "${dateIso}T07:00:00"
        )
        val med = MedicineEntity(
            id = "med-compact",
            prescriptionId = presc.id,
            name = "অ্যামোক্সিসিলিন ৫০০",
            type = MedicineType.CAPSULE,
            strength = 500.0,
            strengthUnit = "mg",
            durationDays = 10,
            foodRule = FoodRule.AFTER,
            createdAt = "${dateIso}T07:00:00"
        )
        val schedules = listOf(
            DoseScheduleEntity("sched-c1", med.id, DoseSlot.MORNING, "08:00", 1.0, "টি"),
            DoseScheduleEntity("sched-c2", med.id, DoseSlot.MORNING, "09:00", 1.0, "টি"),
            DoseScheduleEntity("sched-c3", med.id, DoseSlot.NOON, "13:00", 1.0, "টি"),
            DoseScheduleEntity("sched-c4", med.id, DoseSlot.NOON, "14:00", 1.0, "টি"),
            DoseScheduleEntity("sched-c5", med.id, DoseSlot.NIGHT, "20:00", 1.0, "টি"),
            DoseScheduleEntity("sched-c6", med.id, DoseSlot.NIGHT, "21:30", 1.0, "টি")
        )
        prescriptionRepository.saveFullPrescription(presc, listOf(med), schedules)
        reminderRepository.insertReminder(
            ReminderEntity(
                id = "rem-c1",
                doseScheduleId = "sched-c1",
                scheduledAt = "${fixedToday}T08:00:00",
                status = ReminderStatus.MISSED
            )
        )

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(21, 0)) }
        ).also { createdViewModels.add(it) }

        composeTestRule.setContent {
            MediciTheme {
                AppShell(
                    currentRoute = BottomNavDestination.Track.route,
                    shouldShowBottomBar = true,
                    onNavigateToDestination = {}
                ) {
                    TrackScreen(trackViewModelOverride = vm)
                }
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("history_dose_sched-c6") &&
                composeTestRule.nodeExists("bottom_nav_bar")
        }

        val rootBounds = composeTestRule.onRoot().getUnclippedBoundsInRoot()
        val tolerance = 1.dp

        listOf(
            "missed_summary_card",
            "track_search_box",
            "track_filters_button",
            "track_quick_filter_row"
        ).forEach { tag ->
            composeTestRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
            val bounds = composeTestRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            assertTrue("$tag width should be > 0", bounds.right > bounds.left)
            assertTrue("$tag height should be > 0", bounds.bottom > bounds.top)
            assertTrue(
                "$tag horizontal bounds [${bounds.left}, ${bounds.right}] exceed root [${rootBounds.left}, ${rootBounds.right}]",
                bounds.left >= rootBounds.left - tolerance && bounds.right <= rootBounds.right + tolerance
            )
        }

        // Scroll all the way to the bottom so the 112.dp Spacer clears FloatingBottomNavBar
        repeat(6) {
            composeTestRule.onRoot().performTouchInput {
                swipeUp(startY = height * 0.72f, endY = height * 0.25f)
            }
            composeTestRule.waitForIdle()
        }

        val navBounds = composeTestRule.onNodeWithTag("bottom_nav_bar").getUnclippedBoundsInRoot()
        val lastCardBounds = composeTestRule.onNodeWithTag("history_dose_sched-c6").getUnclippedBoundsInRoot()
        val lastActionBounds = composeTestRule.onNodeWithTag("track_mark_taken_sched-c6").getUnclippedBoundsInRoot()

        assertTrue(
            "Last dose card bottom (${lastCardBounds.bottom}) must clear bottom nav top (${navBounds.top})",
            lastCardBounds.bottom <= navBounds.top + tolerance
        )
        assertTrue(
            "Last dose action button bottom (${lastActionBounds.bottom}) must clear bottom nav top (${navBounds.top})",
            lastActionBounds.bottom <= navBounds.top + tolerance
        )
        assertTrue(
            "Last dose action button right (${lastActionBounds.right}) must fit within root (${rootBounds.right})",
            lastActionBounds.right <= rootBounds.right + tolerance
        )
        composeTestRule.onNodeWithTag("track_mark_taken_sched-c6").assertIsDisplayed()
    }

    @Test
    fun compactViewport_largeFontScale_primaryActionsRemainVisibleAndUnclipped() = runBlocking<Unit> {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val startDate = fixedToday.minusDays(1)
        val dateIso = startDate.format(DateTimeFormatter.ISO_LOCAL_DATE)
        val presc = PrescriptionEntity(
            id = "pres-fs",
            date = dateIso,
            doctorName = "ডা. কামাল",
            createdAt = "${dateIso}T07:00:00"
        )
        val med = MedicineEntity(
            id = "med-fs",
            prescriptionId = presc.id,
            name = "প্যারাসিটামল এক্সটেন্ডেড রিলিজ",
            type = MedicineType.TABLET,
            strength = 665.0,
            strengthUnit = "mg",
            durationDays = 10,
            foodRule = FoodRule.AFTER,
            createdAt = "${dateIso}T07:00:00"
        )
        val schedules = listOf(
            DoseScheduleEntity("sched-fs-1", med.id, DoseSlot.MORNING, "08:00", 1.0, "টি"),
            DoseScheduleEntity("sched-fs-2", med.id, DoseSlot.NOON, "13:00", 1.0, "টি")
        )
        prescriptionRepository.saveFullPrescription(presc, listOf(med), schedules)
        reminderRepository.insertReminder(
            ReminderEntity(
                id = "rem-fs-1",
                doseScheduleId = "sched-fs-1",
                scheduledAt = "${fixedToday}T08:00:00",
                status = ReminderStatus.MISSED
            )
        )

        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(13, 0)) }
        ).also { createdViewModels.add(it) }

        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f)
            ) {
                MediciTheme {
                    AppShell(
                        currentRoute = BottomNavDestination.Track.route,
                        shouldShowBottomBar = true,
                        onNavigateToDestination = {}
                    ) {
                        TrackScreen(trackViewModelOverride = vm)
                    }
                }
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("mark_taken_missed_sched-fs-1") &&
                composeTestRule.nodeExists("track_mark_taken_sched-fs-2")
        }

        val rootBounds = composeTestRule.onRoot().getUnclippedBoundsInRoot()
        val tolerance = 1.dp

        listOf(
            "missed_summary_card",
            "track_search_box",
            "track_filters_button",
            "mark_taken_missed_sched-fs-1",
            "track_mark_taken_sched-fs-2"
        ).forEach { tag ->
            composeTestRule.onNodeWithTag(tag).performScrollTo().assertIsDisplayed()
            val bounds = composeTestRule.onNodeWithTag(tag).getUnclippedBoundsInRoot()
            assertTrue("$tag width should be > 0", bounds.right > bounds.left)
            assertTrue("$tag height should be > 0", bounds.bottom > bounds.top)
            assertTrue(
                "$tag horizontal bounds [${bounds.left}, ${bounds.right}] exceed root [${rootBounds.left}, ${rootBounds.right}]",
                bounds.left >= rootBounds.left - tolerance && bounds.right <= rootBounds.right + tolerance
            )
        }
    }

    @Test
    fun compactViewport_quickFilterDropdowns_boundedAndClearBottomNavBar() = runBlocking<Unit> {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(10, 0)) }
        ).also { createdViewModels.add(it) }

        var backDispatcher: OnBackPressedDispatcher? = null
        composeTestRule.setContent {
            backDispatcher = LocalOnBackPressedDispatcherOwner.current?.onBackPressedDispatcher
            MediciTheme {
                AppShell(
                    currentRoute = BottomNavDestination.Track.route,
                    shouldShowBottomBar = true,
                    onNavigateToDestination = {}
                ) {
                    TrackScreen(
                        trackViewModelOverride = vm,
                        onNavigateToPrescription = {}
                    )
                }
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("track_empty_state_action_button") &&
                composeTestRule.nodeExists("bottom_nav_bar")
        }
        composeTestRule.waitForIdle()

        val rootBounds = composeTestRule.onRoot().getUnclippedBoundsInRoot()
        val navBounds = composeTestRule.onNodeWithTag("bottom_nav_bar").getUnclippedBoundsInRoot()
        val tolerance = 1.dp

        // Apply multi-select filter (2 items) and settle scroll position before capturing baseline CTA bounds
        vm.toggleTypeFilter(MedicineType.TABLET)
        vm.toggleTypeFilter(MedicineType.CAPSULE)
        composeTestRule.onNodeWithTag("track_quick_filter_type").performScrollTo()
        composeTestRule.waitForIdle()
        val ctaBefore = composeTestRule.onNodeWithTag("track_empty_state_action_button").getUnclippedBoundsInRoot()

        // Open ধরন (9 items) with multi-select trail (2 items)
        composeTestRule.onNodeWithTag("track_quick_filter_type").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("track_quick_type_dropdown_list") &&
                composeTestRule.nodeExists("track_quick_type_dropdown_list_options") &&
                composeTestRule.nodeExists("track_quick_filter_scrim") &&
                composeTestRule.nodeExists("bottom_nav_bar_scrim") &&
                composeTestRule.nodeExists("track_quick_type_dropdown_list_multi_trail")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bottom_nav_bar_scrim").assertIsDisplayed()

        val typeBounds = composeTestRule.onNodeWithTag("track_quick_type_dropdown_list").getUnclippedBoundsInRoot()
        assertTrue("ধরন height ${typeBounds.bottom - typeBounds.top} must be <= 261.dp", (typeBounds.bottom - typeBounds.top) <= 261.dp)
        assertTrue("ধরন bottom (${typeBounds.bottom}) must clear bottom_nav_bar top (${navBounds.top})", typeBounds.bottom <= navBounds.top + tolerance)
        assertTrue("ধরন must fit root width", typeBounds.left >= rootBounds.left - tolerance && typeBounds.right <= rootBounds.right + tolerance)
        composeTestRule.onNodeWithTag("track_quick_type_dropdown_list_options")
            .performScrollToNode(hasTestTag("track_quick_type_option_injection"))
        composeTestRule.onNodeWithTag("track_quick_type_option_injection").assertIsDisplayed()

        // EmptyStateView filtered CTA ("সব মুছুন") coordinates must not shift when overlay opens
        val ctaWhileOpen = composeTestRule.onNodeWithTag("track_empty_state_action_button").getUnclippedBoundsInRoot()
        assertEquals(ctaBefore.top, ctaWhileOpen.top)
        assertEquals(ctaBefore.bottom, ctaWhileOpen.bottom)

        // Dismiss via bottom_nav_bar_scrim tap -> both scrims and menu disappear cleanly
        composeTestRule.onNodeWithTag("bottom_nav_bar_scrim").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.nodeExists("track_quick_type_dropdown_list") &&
                !composeTestRule.nodeExists("track_quick_filter_scrim") &&
                !composeTestRule.nodeExists("bottom_nav_bar_scrim")
        }

        // Reopen ধরন, scroll to bottom, switch to নিয়ম and back to ধরন -> scroll resets to top
        composeTestRule.onNodeWithTag("track_quick_filter_type").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("track_quick_type_dropdown_list_options") &&
                composeTestRule.nodeExists("bottom_nav_bar_scrim")
        }
        composeTestRule.onNodeWithTag("track_quick_type_dropdown_list_options")
            .performScrollToNode(hasTestTag("track_quick_type_option_injection"))
        composeTestRule.onNodeWithTag("track_quick_type_option_injection").assertIsDisplayed()

        // Open নিয়ম (6 items), verify bounds + scroll reset + scroll to end, then dismiss via BackHandler
        composeTestRule.onNodeWithTag("track_quick_filter_food_rule").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("track_quick_food_rule_dropdown_list_options") &&
                composeTestRule.nodeExists("track_quick_filter_scrim") &&
                composeTestRule.nodeExists("bottom_nav_bar_scrim")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("track_quick_food_rule_option_all").assertIsDisplayed()

        val ruleBounds = composeTestRule.onNodeWithTag("track_quick_food_rule_dropdown_list").getUnclippedBoundsInRoot()
        assertTrue("নিয়ম height ${ruleBounds.bottom - ruleBounds.top} must be <= 261.dp", (ruleBounds.bottom - ruleBounds.top) <= 261.dp)
        assertTrue("নিয়ম bottom (${ruleBounds.bottom}) must clear bottom_nav_bar top (${navBounds.top})", ruleBounds.bottom <= navBounds.top + tolerance)
        composeTestRule.onNodeWithTag("track_quick_food_rule_dropdown_list_options")
            .performScrollToNode(hasTestTag("track_quick_food_rule_option_any"))
        composeTestRule.onNodeWithTag("track_quick_food_rule_option_any").assertIsDisplayed()

        // Switch back to ধরন -> starts at index 0
        composeTestRule.onNodeWithTag("track_quick_filter_type").performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("track_quick_type_dropdown_list_options")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("track_quick_type_option_all").assertIsDisplayed()

        composeTestRule.runOnUiThread {
            backDispatcher?.onBackPressed()
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.nodeExists("track_quick_type_dropdown_list") &&
                !composeTestRule.nodeExists("track_quick_filter_scrim") &&
                !composeTestRule.nodeExists("bottom_nav_bar_scrim")
        }
        repeat(4) {
            composeTestRule.onRoot().performTouchInput {
                swipeUp(startY = height * 0.72f, endY = height * 0.25f)
            }
            composeTestRule.waitForIdle()
        }
        val ctaAfterScroll = composeTestRule.onNodeWithTag("track_empty_state_action_button").assertIsDisplayed()
            .getUnclippedBoundsInRoot()
        assertTrue(
            "CTA bottom (${ctaAfterScroll.bottom}) must clear bottom_nav_bar top (${navBounds.top})",
            ctaAfterScroll.bottom <= navBounds.top + tolerance
        )
    }

    @Test
    fun compactViewport_largeFontScale_quickFilterOverlay_boundedAndClearsBottomNav() = runBlocking<Unit> {
        val fixedToday = LocalDate.of(2026, 12, 10)
        val vm = TrackViewModel(
            prescriptionRepository = prescriptionRepository,
            reminderRepository = reminderRepository,
            nowProvider = { LocalDateTime.of(fixedToday, LocalTime.of(10, 0)) }
        ).also { createdViewModels.add(it) }

        vm.toggleTypeFilter(MedicineType.TABLET)
        vm.toggleTypeFilter(MedicineType.CAPSULE)
        vm.toggleTypeFilter(MedicineType.SYRUP)
        vm.toggleTypeFilter(MedicineType.DROPS)

        composeTestRule.setContent {
            val baseDensity = LocalDensity.current
            CompositionLocalProvider(
                LocalDensity provides Density(density = baseDensity.density, fontScale = 1.3f)
            ) {
                MediciTheme {
                    AppShell(
                        currentRoute = BottomNavDestination.Track.route,
                        shouldShowBottomBar = true,
                        onNavigateToDestination = {}
                    ) {
                        TrackScreen(
                            trackViewModelOverride = vm,
                            onNavigateToPrescription = {}
                        )
                    }
                }
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("track_quick_filter_type") &&
                composeTestRule.nodeExists("bottom_nav_bar")
        }
        composeTestRule.waitForIdle()

        val rootBounds = composeTestRule.onRoot().getUnclippedBoundsInRoot()
        val navBounds = composeTestRule.onNodeWithTag("bottom_nav_bar").getUnclippedBoundsInRoot()
        val tolerance = 1.dp

        // Open ধরন overlay with 4 selected types (3 pills + "+১" overflow) at 1.3x font scale
        composeTestRule.onNodeWithTag("track_quick_filter_type").performScrollTo().performClick()
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.nodeExists("track_quick_type_dropdown_list") &&
                composeTestRule.nodeExists("track_quick_type_dropdown_list_options") &&
                composeTestRule.nodeExists("track_quick_type_dropdown_list_multi_trail_overflow") &&
                composeTestRule.nodeExists("track_quick_filter_scrim") &&
                composeTestRule.nodeExists("bottom_nav_bar_scrim")
        }
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bottom_nav_bar_scrim").assertIsDisplayed()

        val typeBounds = composeTestRule.onNodeWithTag("track_quick_type_dropdown_list").getUnclippedBoundsInRoot()
        assertTrue("ধরন height at 1.3x (${typeBounds.bottom - typeBounds.top}) must be <= 261.dp", (typeBounds.bottom - typeBounds.top) <= 261.dp)
        assertTrue("ধরন bottom (${typeBounds.bottom}) must clear bottom_nav_bar top (${navBounds.top}) at 1.3x", typeBounds.bottom <= navBounds.top + tolerance)
        assertTrue("ধরন must fit root width at 1.3x", typeBounds.left >= rootBounds.left - tolerance && typeBounds.right <= rootBounds.right + tolerance)
        composeTestRule.onNodeWithTag("track_quick_type_dropdown_list_options")
            .performScrollToNode(hasTestTag("track_quick_type_option_injection"))
        composeTestRule.onNodeWithTag("track_quick_type_option_injection").assertIsDisplayed()

        // Scrim tap dismisses cleanly; scroll to bottom to verify Spacer clears FloatingBottomNavBar for CTA
        composeTestRule.onRoot().performTouchInput {
            click(Offset(centerX, (typeBounds.bottom + 12.dp).toPx().coerceAtMost(navBounds.top.toPx() - 4f)))
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            !composeTestRule.nodeExists("track_quick_type_dropdown_list") &&
                !composeTestRule.nodeExists("bottom_nav_bar_scrim")
        }
        repeat(4) {
            composeTestRule.onRoot().performTouchInput {
                swipeUp(startY = height * 0.72f, endY = height * 0.25f)
            }
            composeTestRule.waitForIdle()
        }
        val ctaNode = composeTestRule.onNodeWithTag("track_empty_state_action_button").assertIsDisplayed()
        val ctaBounds = ctaNode.getUnclippedBoundsInRoot()
        assertTrue("CTA right (${ctaBounds.right}) must fit root (${rootBounds.right})", ctaBounds.right <= rootBounds.right + tolerance)
        assertTrue("CTA bottom (${ctaBounds.bottom}) must clear bottom_nav_bar top (${navBounds.top})", ctaBounds.bottom <= navBounds.top + tolerance)
    }

    private fun ComposeContentTestRule.nodeExists(tag: String): Boolean {
        return try {
            onNodeWithTag(tag).assertExists()
            true
        } catch (_: AssertionError) {
            false
        }
    }
}
