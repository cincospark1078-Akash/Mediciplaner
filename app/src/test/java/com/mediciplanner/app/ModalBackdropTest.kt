package com.mediciplanner.app

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.mediciplanner.app.core.theme.AppThemeMode
import com.mediciplanner.app.core.theme.MediciTheme
import com.mediciplanner.app.ui.components.ApplyModalWindowBlurBehind
import com.mediciplanner.app.ui.components.modalBackdropScrimColor
import com.mediciplanner.app.ui.components.modalDialogDimAmount
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ModalBackdropTest {

    @get:Rule
    val composeTestRule = createComposeRule()

    @Test
    fun testDarkAndLightScrimFallbackIsStrongerThanBlurredScrim() {
        val darkBlur = modalBackdropScrimColor(isDark = true, useRealBlur = true)
        val darkFallback = modalBackdropScrimColor(isDark = true, useRealBlur = false)
        assertEquals(Color.Black.copy(alpha = 0.56f), darkBlur)
        assertEquals(Color.Black.copy(alpha = 0.66f), darkFallback)
        assertTrue(darkFallback.alpha > darkBlur.alpha)

        val lightBlur = modalBackdropScrimColor(isDark = false, useRealBlur = true)
        val lightFallback = modalBackdropScrimColor(isDark = false, useRealBlur = false)
        assertEquals(Color.Black.copy(alpha = 0.34f), lightBlur)
        assertEquals(Color.Black.copy(alpha = 0.44f), lightFallback)
        assertTrue(lightFallback.alpha > lightBlur.alpha)

        assertEquals(0.56f, modalDialogDimAmount(isDark = true, useRealBlur = true), 0.001f)
        assertEquals(0.66f, modalDialogDimAmount(isDark = true, useRealBlur = false), 0.001f)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    fun testModalBottomSheetWithBackdropBlurHelperRendersAndDismissesCleanly() {
        var showSheet by mutableStateOf(true)

        composeTestRule.setContent {
            MediciTheme(themeMode = AppThemeMode.NEUTRAL, isDarkTheme = true) {
                if (showSheet) {
                    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
                    ModalBottomSheet(
                        onDismissRequest = { showSheet = false },
                        sheetState = sheetState,
                        scrimColor = modalBackdropScrimColor(
                            isDark = MediciTheme.colors.isDark,
                            useRealBlur = MediciTheme.capabilities.useRealBlur
                        )
                    ) {
                        ApplyModalWindowBlurBehind(dimAmount = 0f)
                        Text(
                            text = "টেস্ট শিট",
                            modifier = Modifier.testTag("test_sheet_text")
                        )
                        TextButton(
                            onClick = { showSheet = false },
                            modifier = Modifier.testTag("test_sheet_dismiss")
                        ) {
                            Text("বন্ধ করুন")
                        }
                    }
                }
            }
        }

        composeTestRule.onNodeWithTag("test_sheet_text").assertIsDisplayed()
        composeTestRule.onNodeWithTag("test_sheet_dismiss").performClick()
        composeTestRule.waitForIdle()
        assertFalse(showSheet)
    }

    @Test
    fun testAlertDialogWithBackdropBlurHelperRendersAndDismissesOnLegacySdk() {
        var showDialog by mutableStateOf(true)

        composeTestRule.setContent {
            MediciTheme(themeMode = AppThemeMode.NEUTRAL, isDarkTheme = true) {
                if (showDialog) {
                    AlertDialog(
                        onDismissRequest = { showDialog = false },
                        title = {
                            ApplyModalWindowBlurBehind(sdkInt = 28)
                            Text(
                                text = "সতর্কতা",
                                modifier = Modifier.testTag("test_dialog_title")
                            )
                        },
                        text = { Text("নন-ব্লার ফলব্যাক পরীক্ষা") },
                        confirmButton = {
                            TextButton(
                                onClick = { showDialog = false },
                                modifier = Modifier.testTag("test_dialog_ok")
                            ) {
                                Text("ঠিক আছে")
                            }
                        }
                    )
                }
            }
        }

        composeTestRule.onNodeWithTag("test_dialog_title").assertIsDisplayed()
        composeTestRule.onNodeWithTag("test_dialog_ok").performClick()
        composeTestRule.waitForIdle()
        assertFalse(showDialog)
    }
}
