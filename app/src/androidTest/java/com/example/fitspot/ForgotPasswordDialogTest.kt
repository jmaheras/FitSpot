package com.example.fitspot

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.example.fitspot.ui.screens.ForgotPasswordDialog
import com.example.fitspot.viewmodel.ResetStatus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ForgotPasswordDialogTest {
    @get:Rule val rule = createComposeRule()

    private fun str(id: Int) = InstrumentationRegistry.getInstrumentation().targetContext.getString(id)

    @Test
    fun emptyEmail_showsAnError_andDoesNotSendAnything() {
        val sent = mutableListOf<String>()
        rule.setContent {
            ForgotPasswordDialog(initialEmail = "", status = null, onSend = { sent += it }, onDismiss = {})
        }

        rule.onNodeWithText(str(R.string.forgot_send)).performClick()

        rule.onNodeWithText(str(R.string.forgot_email_required)).assertIsDisplayed()
        assertTrue(sent.isEmpty())
    }

    @Test
    fun validEmail_isTrimmedAndSent() {
        val sent = mutableListOf<String>()
        rule.setContent {
            ForgotPasswordDialog(initialEmail = "", status = null, onSend = { sent += it }, onDismiss = {})
        }

        rule.onNode(hasSetTextAction()).performTextInput("  user@example.com  ")
        rule.onNodeWithText(str(R.string.forgot_send)).performClick()

        assertEquals(listOf("user@example.com"), sent)
    }

    @Test
    fun afterTheLinkIsSent_showsTheConfirmationAndOnlyADoneButton() {
        var dismissed = 0
        rule.setContent {
            ForgotPasswordDialog(
                initialEmail = "user@example.com",
                status = ResetStatus("A reset link has been sent.", isError = false),
                onSend = {},
                onDismiss = { dismissed++ }
            )
        }

        rule.onNodeWithText("A reset link has been sent.").assertIsDisplayed()
        rule.onNodeWithText(str(R.string.forgot_send)).assertDoesNotExist()

        rule.onNodeWithText(str(R.string.forgot_done)).performClick()
        assertEquals(1, dismissed)
    }
}
