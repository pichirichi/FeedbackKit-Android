package com.pichirichi.feedbackkit

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FeedbackServiceTest {
    @Test fun status426IsUpgradeRequired() {
        assertTrue(FeedbackSubmitException(426, null).upgradeRequired)
    }

    @Test fun upgradeCodeIsUpgradeRequiredWhateverTheStatus() {
        val code = FeedbackService.errorCode("""{"error":"x","code":"upgrade_required"}""")
        assertTrue(FeedbackSubmitException(400, code).upgradeRequired)
    }

    @Test fun otherErrorsAreNotUpgrades() {
        val code = FeedbackService.errorCode("""{"error":"x","code":"app_check_failed"}""")
        assertEquals("app_check_failed", code)
        assertFalse(FeedbackSubmitException(401, code).upgradeRequired)
    }

    @Test fun unreadableBodiesHaveNoCode() {
        assertNull(FeedbackService.errorCode(null))
        assertNull(FeedbackService.errorCode("not json"))
        assertNull(FeedbackService.errorCode("""{"error":"x"}"""))
    }

    @Test fun versionIsSemver() {
        assertTrue(Regex("""^\d+\.\d+\.\d+$""").matches(FeedbackKitVersion.CURRENT))
    }
}
