package com.example.fitspot

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isDialog
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.fitspot.ui.screens.ProfileScreen
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ProfileScreenTest {
    @get:Rule val rule = createComposeRule()

    private fun str(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    private val dialogConfirm get() = hasText(str(R.string.profile_logout)) and hasAnyAncestor(isDialog())

    @Test
    fun showsTheSignedInEmail() {
        rule.setContent { ProfileScreen(email = "dylan@example.com", onLogout = {}) }

        rule.onNodeWithText("dylan@example.com").assertIsDisplayed()
    }

    @Test
    fun logoutButton_asksForConfirmation_insteadOfLoggingOutImmediately() {
        var logouts = 0
        rule.setContent { ProfileScreen(email = "a@b.com", onLogout = { logouts++ }) }

        rule.onNodeWithText(str(R.string.profile_logout)).performClick()

        rule.onNodeWithText(str(R.string.profile_logout_title)).assertIsDisplayed()
        assertEquals(0, logouts)
    }

    @Test
    fun cancelInConfirmation_keepsTheUserSignedIn() {
        var logouts = 0
        rule.setContent { ProfileScreen(email = "a@b.com", onLogout = { logouts++ }) }

        rule.onNodeWithText(str(R.string.profile_logout)).performClick()
        rule.onNodeWithText(str(R.string.profile_cancel)).performClick()

        rule.onNodeWithText(str(R.string.profile_logout_title)).assertDoesNotExist()
        assertEquals(0, logouts)
    }

    @Test
    fun confirmingLogout_signsOutExactlyOnce() {
        var logouts = 0
        rule.setContent { ProfileScreen(email = "a@b.com", onLogout = { logouts++ }) }

        rule.onNodeWithText(str(R.string.profile_logout)).performClick()
        rule.onNode(dialogConfirm).performClick()

        assertEquals(1, logouts)
    }

    @Test
    fun confirmationDialog_survivesRotation() {
        val tester = StateRestorationTester(rule)
        tester.setContent { ProfileScreen(email = "a@b.com", onLogout = {}) }

        rule.onNodeWithText(str(R.string.profile_logout)).performClick()
        rule.onNodeWithText(str(R.string.profile_logout_title)).assertIsDisplayed()

        tester.emulateSavedInstanceStateRestore() // what a rotation / process death does

        rule.onNodeWithText(str(R.string.profile_logout_title)).assertIsDisplayed()
    }
}
