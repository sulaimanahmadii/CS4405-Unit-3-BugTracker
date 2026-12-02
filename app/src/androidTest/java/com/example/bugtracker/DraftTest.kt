package com.example.bugtracker
import android.content.Context
import androidx.compose.ui.test.*
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.test.core.app.ApplicationProvider
import org.junit.Rule
import org.junit.Test

class DraftTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()
    @Test fun draftSurvivesActivityRecreation() {
        compose.onNodeWithText("Clear draft").performScrollTo().performClick()
        compose.onNodeWithText("Title").performTextInput("Unsaved lifecycle draft")
        compose.activityRule.scenario.recreate()
        compose.onNodeWithText("Unsaved lifecycle draft").assertExists()
        val prefs = ApplicationProvider.getApplicationContext<Context>().getSharedPreferences("draft", Context.MODE_PRIVATE)
        org.junit.Assert.assertEquals("Unsaved lifecycle draft", prefs.getString("title", ""))
        compose.onNodeWithText("Clear draft").performScrollTo().performClick()
    }
}
