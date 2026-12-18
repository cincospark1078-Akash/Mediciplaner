package com.mediciplanner.app

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.assertTextEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import com.mediciplanner.app.core.theme.AppThemeMode
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.ui.navigation.AppNavigation
import com.mediciplanner.app.ui.navigation.AppRoutes
import com.mediciplanner.app.ui.navigation.FloatingBottomNavBar
import com.mediciplanner.app.ui.navigation.bottomNavDestinations
import com.mediciplanner.app.ui.screens.prescription.PrescriptionListScreen
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36], qualifiers = "w411dp-h891dp")
class FloatingBottomNavTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testBottomNavDestinationsCountIsExactlyFour() {
        assertEquals("Bottom nav must have exactly 4 destinations", 4, bottomNavDestinations.size)
    }

    @Test
    fun testBottomNavDestinationsOrderAndRoutes() {
        assertEquals("home", bottomNavDestinations[0].route)
        assertEquals("prescription", bottomNavDestinations[1].route)
        assertEquals("track", bottomNavDestinations[2].route)
        assertEquals("followup", bottomNavDestinations[3].route)
    }

    @Test
    fun testBottomNavDestinationsTestTags() {
        assertEquals("nav_item_home", bottomNavDestinations[0].testTag)
        assertEquals("nav_item_prescription", bottomNavDestinations[1].testTag)
        assertEquals("nav_item_track", bottomNavDestinations[2].testTag)
        assertEquals("nav_item_followup", bottomNavDestinations[3].testTag)
    }

    @Test
    fun testDestinationsAreDistinct() {
        val routes = bottomNavDestinations.map { it.route }
        assertEquals(routes.distinct().size, routes.size)
    }

    @Test
    fun testSelectedTabShowsLabelPillAndUnselectedShowOnlyIcon() {
        var currentRoute by mutableStateOf(AppRoutes.HOME)

        composeTestRule.setContent {
            MediciTheme {
                FloatingBottomNavBar(
                    currentRoute = currentRoute,
                    onNavigateToDestination = { currentRoute = it.route }
                )
            }
        }
        composeTestRule.waitForIdle()

        // All 4 tab items exist
        composeTestRule.onNodeWithTag("nav_item_home").assertIsDisplayed().assertIsSelected()
        composeTestRule.onNodeWithTag("nav_item_prescription").assertIsDisplayed().assertIsNotSelected()
        composeTestRule.onNodeWithTag("nav_item_track").assertIsDisplayed().assertIsNotSelected()
        composeTestRule.onNodeWithTag("nav_item_followup").assertIsDisplayed().assertIsNotSelected()

        // Only selected item (Home) displays its label text
        composeTestRule.onNodeWithTag("nav_item_home_label", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("হোম")
        composeTestRule.onNodeWithText("প্রেসক্রিপশন", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("ট্র্যাক", useUnmergedTree = true).assertDoesNotExist()
        composeTestRule.onNodeWithText("ফলো-আপ", useUnmergedTree = true).assertDoesNotExist()

        // Click Track tab -> Track expands with label, Home collapses to icon only
        composeTestRule.onNodeWithTag("nav_item_track").performClick()
        composeTestRule.waitForIdle()

        assertEquals(AppRoutes.TRACK, currentRoute)
        composeTestRule.onNodeWithTag("nav_item_track").assertIsSelected()
        composeTestRule.onNodeWithTag("nav_item_home").assertIsNotSelected()
        composeTestRule.onNodeWithTag("nav_item_track_label", useUnmergedTree = true)
            .assertIsDisplayed()
            .assertTextEquals("ট্র্যাক")
        composeTestRule.onNodeWithText("হোম", useUnmergedTree = true).assertDoesNotExist()
    }

    @Test
    fun appNavigation_prescriptionTab_hidesBottomNavAndZeroesInnerPaddingOnOverlayOpen() {
        composeTestRule.setContent {
            MediciTheme {
                AppNavigation(
                    currentTheme = AppThemeMode.NEUTRAL,
                    onThemeSelected = {},
                    onSaveThemePermanently = {},
                    startDestination = AppRoutes.PRESCRIPTION
                )
            }
        }
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("bottom_nav_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("add_prescription_fab").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("bottom_nav_bar").assertDoesNotExist()
        composeTestRule.onNodeWithTag("create_prescription_upload_screen").assertIsDisplayed()

        composeTestRule.onNodeWithTag("create_manually_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("prescription_date_click_overlay").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("prescription_date_picker_confirm").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("manual_details_continue_button").performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("bottom_nav_bar").assertDoesNotExist()
        composeTestRule.onNodeWithTag("add_prescription_add_medicine_button")
            .assertIsDisplayed()
            .assertTextContains("নতুন ওষুধ যোগ করুন")
        composeTestRule.onNodeWithTag("add_prescription_save_button")
            .assertIsDisplayed()
            .assertTextContains("সংরক্ষণ করুন")

        val screenBounds = composeTestRule.onNodeWithTag("add_prescription_list_screen")
            .fetchSemanticsNode().boundsInRoot
        val listBounds = composeTestRule.onNodeWithTag("add_prescription_lazy_column")
            .fetchSemanticsNode().boundsInRoot
        val addBtnBounds = composeTestRule.onNodeWithTag("add_prescription_add_medicine_button")
            .fetchSemanticsNode().boundsInRoot
        val saveBtnBounds = composeTestRule.onNodeWithTag("add_prescription_save_button")
            .fetchSemanticsNode().boundsInRoot

        assertTrue(addBtnBounds.top >= listBounds.bottom - 1f)
        // Bottom action bar rests near screen bottom without reserved FloatingBottomNavBar padding (~100dp)
        val maxBottomGapPx = with(composeTestRule.density) { 24.dp.toPx() }
        assertTrue(screenBounds.bottom - saveBtnBounds.bottom < maxBottomGapPx)

        composeTestRule.onNodeWithTag("add_prescription_close_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bottom_nav_bar").assertIsDisplayed()
    }

    @Test
    fun appNavigation_homeTab_hidesBottomNavWhenCreateOverlayOpensAndRestoresOnDismiss() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val app = context.applicationContext as MediciApplication
        runBlocking(Dispatchers.IO) {
            app.database.clearAllTables()
        }

        composeTestRule.setContent {
            MediciTheme {
                AppNavigation(
                    currentTheme = AppThemeMode.NEUTRAL,
                    onThemeSelected = {},
                    onSaveThemePermanently = {},
                    startDestination = AppRoutes.HOME
                )
            }
        }
        composeTestRule.waitUntil(timeoutMillis = 5_000) {
            composeTestRule.onAllNodesWithTag("empty_state_a_cta", useUnmergedTree = true)
                .fetchSemanticsNodes().isNotEmpty()
        }

        composeTestRule.onNodeWithTag("bottom_nav_bar").assertIsDisplayed()
        composeTestRule.onNodeWithTag("empty_state_a_cta").performScrollTo().performClick()
        composeTestRule.waitForIdle()

        composeTestRule.onNodeWithTag("bottom_nav_bar").assertDoesNotExist()
        composeTestRule.onNodeWithTag("create_prescription_upload_screen").assertIsDisplayed()

        composeTestRule.onNodeWithTag("add_prescription_close_button").performClick()
        composeTestRule.waitForIdle()
        composeTestRule.onNodeWithTag("bottom_nav_bar").assertIsDisplayed()
    }

    @Test
    fun prescriptionListScreen_reportsOverlayVisibilityChanges() {
        val events = mutableListOf<Boolean>()
        composeTestRule.setContent {
            MediciTheme {
                PrescriptionListScreen(
                    onOverlayVisibilityChanged = { events.add(it) }
                )
            }
        }
        composeTestRule.waitForIdle()
        assertEquals(false, events.lastOrNull())

        composeTestRule.onNodeWithTag("add_prescription_fab").performClick()
        composeTestRule.waitForIdle()
        assertEquals(true, events.lastOrNull())

        composeTestRule.onNodeWithTag("add_prescription_close_button").performClick()
        composeTestRule.waitForIdle()
        assertEquals(false, events.lastOrNull())
    }
}
