package com.example

import android.content.Context
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExampleRobolectricTest {

  @Test
  fun `read string from context`() {
    val context = ApplicationProvider.getApplicationContext<Context>()
    val appName = context.getString(R.string.app_name)
    assertEquals("NoReels", appName)
  }

  @Test
  fun `main activity shows accessibility step initially`() {
    val controller = Robolectric.buildActivity(MainActivity::class.java).setup()
    val activity = controller.get()

    val onboardingContainer = activity.findViewById<View>(R.id.onboardingContainer)
    val doneMessageText = activity.findViewById<TextView>(R.id.doneMessageText)
    val stepTitle = activity.findViewById<TextView>(R.id.stepTitle)
    val skipButton = activity.findViewById<Button>(R.id.skipButton)

    assertEquals(View.VISIBLE, onboardingContainer.visibility)
    assertEquals(View.GONE, doneMessageText.visibility)
    assertTrue(stepTitle.text.isNotBlank())
    assertEquals(View.GONE, skipButton.visibility)
  }
}
