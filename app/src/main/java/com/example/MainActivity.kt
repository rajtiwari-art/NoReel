package com.example

import android.content.ActivityNotFoundException
import android.content.ComponentName
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.view.View
import android.widget.LinearLayout
import android.widget.ScrollView
import android.widget.TextView
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.updatePadding
import com.google.android.material.button.MaterialButton
import com.google.android.material.card.MaterialCardView
import java.util.Locale

class MainActivity : AppCompatActivity() {

  private lateinit var onboardingContainer: LinearLayout
  private lateinit var stepTitle: TextView
  private lateinit var stepBody: TextView
  private lateinit var stepHintCard: MaterialCardView
  private lateinit var stepHintText: TextView
  private lateinit var primaryButton: MaterialButton
  private lateinit var skipButton: MaterialButton
  private lateinit var doneMessageText: TextView

  private var skippedBatteryStep = false
  private var skippedOemStep = false
  private var awaitingOemSettingsReturn = false

  override fun onCreate(savedInstanceState: Bundle?) {
    super.onCreate(savedInstanceState)
    enableEdgeToEdge()
    setContentView(R.layout.activity_main)

    val rootScrollView = findViewById<ScrollView>(R.id.rootScrollView)
    val basePaddingLeft = rootScrollView.paddingLeft
    val basePaddingTop = rootScrollView.paddingTop
    val basePaddingRight = rootScrollView.paddingRight
    val basePaddingBottom = rootScrollView.paddingBottom
    ViewCompat.setOnApplyWindowInsetsListener(rootScrollView) { view, windowInsets ->
      val insets = windowInsets.getInsets(WindowInsetsCompat.Type.systemBars())
      view.updatePadding(
        left = basePaddingLeft + insets.left,
        top = basePaddingTop + insets.top,
        right = basePaddingRight + insets.right,
        bottom = basePaddingBottom + insets.bottom,
      )
      windowInsets
    }

    onboardingContainer = findViewById(R.id.onboardingContainer)
    stepTitle = findViewById(R.id.stepTitle)
    stepBody = findViewById(R.id.stepBody)
    stepHintCard = findViewById(R.id.stepHintCard)
    stepHintText = findViewById(R.id.stepHintText)
    primaryButton = findViewById(R.id.primaryButton)
    skipButton = findViewById(R.id.skipButton)
    doneMessageText = findViewById(R.id.doneMessageText)
  }

  override fun onResume() {
    super.onResume()
    if (awaitingOemSettingsReturn) {
      awaitingOemSettingsReturn = false
      skippedOemStep = true
    }
    updateStepUi()
  }

  private fun updateStepUi() {
    if (!isAccessibilityServiceEnabled()) {
      showAccessibilityStep()
      return
    }

    if (!isIgnoringBatteryOptimizations() && !skippedBatteryStep) {
      showBatteryStep()
      return
    }

    val oemInstructionResId = getOemInstructionResId()
    if (oemInstructionResId != null && !skippedOemStep) {
      showOemStep(oemInstructionResId)
      return
    }

    showDoneStep()
  }

  private fun showAccessibilityStep() {
    doneMessageText.visibility = View.GONE
    onboardingContainer.visibility = View.VISIBLE

    stepTitle.setText(R.string.step_accessibility_title)
    stepBody.setText(R.string.step_accessibility_reason)

    stepHintCard.visibility = View.VISIBLE
    stepHintText.setText(
      if (isXiaomiFamily()) {
        R.string.step_accessibility_hint_xiaomi
      } else {
        R.string.step_accessibility_hint_default
      }
    )

    primaryButton.setText(R.string.step_accessibility_button)
    primaryButton.setOnClickListener { openAccessibilitySettings() }
    skipButton.visibility = View.GONE
  }

  private fun showBatteryStep() {
    doneMessageText.visibility = View.GONE
    onboardingContainer.visibility = View.VISIBLE

    stepTitle.setText(R.string.step_battery_title)
    stepBody.setText(R.string.step_battery_reason)
    stepHintCard.visibility = View.GONE

    primaryButton.setText(R.string.step_battery_button)
    primaryButton.setOnClickListener { openBatteryOptimizationSettings() }

    skipButton.visibility = View.VISIBLE
    skipButton.setOnClickListener {
      skippedBatteryStep = true
      updateStepUi()
    }
  }

  private fun showOemStep(instructionResId: Int) {
    doneMessageText.visibility = View.GONE
    onboardingContainer.visibility = View.VISIBLE

    stepTitle.setText(R.string.step_oem_title)
    stepBody.setText(R.string.step_oem_reason)
    stepHintCard.visibility = View.VISIBLE
    stepHintText.setText(instructionResId)

    primaryButton.setText(R.string.step_oem_button)
    primaryButton.setOnClickListener {
      awaitingOemSettingsReturn = true
      openAppDetailsSettings()
    }

    skipButton.visibility = View.VISIBLE
    skipButton.setOnClickListener {
      skippedOemStep = true
      updateStepUi()
    }
  }

  private fun showDoneStep() {
    onboardingContainer.visibility = View.GONE
    doneMessageText.visibility = View.VISIBLE
  }

  private fun isAccessibilityServiceEnabled(): Boolean {
    val accessibilityEnabled = try {
      Settings.Secure.getInt(contentResolver, Settings.Secure.ACCESSIBILITY_ENABLED)
    } catch (_: Settings.SettingNotFoundException) {
      0
    }
    if (accessibilityEnabled != 1) return false

    val enabledServices = Settings.Secure.getString(
      contentResolver,
      Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
    ) ?: return false

    val expectedComponent = ComponentName(this, NoReelsAccessibilityService::class.java)
    return enabledServices.split(':').any { entry ->
      val component = ComponentName.unflattenFromString(entry)
      component != null && component == expectedComponent
    }
  }

  private fun isIgnoringBatteryOptimizations(): Boolean {
    val powerManager = getSystemService(PowerManager::class.java) ?: return false
    return powerManager.isIgnoringBatteryOptimizations(packageName)
  }

  private fun isXiaomiFamily(): Boolean {
    val manufacturer = Build.MANUFACTURER.lowercase(Locale.ROOT)
    val brand = Build.BRAND.lowercase(Locale.ROOT)
    return manufacturer in XIAOMI_OEMS || brand in XIAOMI_OEMS
  }

  private fun getOemInstructionResId(): Int? {
    if (isXiaomiFamily()) return R.string.step_oem_instruction_xiaomi
    return when (Build.MANUFACTURER.lowercase(Locale.ROOT)) {
      "oppo", "realme", "oneplus" -> R.string.step_oem_instruction_oppo_family
      "vivo" -> R.string.step_oem_instruction_vivo
      "samsung" -> R.string.step_oem_instruction_samsung
      "huawei", "honor" -> R.string.step_oem_instruction_huawei
      else -> null
    }
  }

  private fun openAccessibilitySettings() {
    val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)
    try {
      startActivity(intent)
    } catch (_: ActivityNotFoundException) {
      openAppDetailsSettings()
    }
  }

  private fun openBatteryOptimizationSettings() {
    val intent = Intent(
      Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
      Uri.parse("package:$packageName"),
    )
    try {
      startActivity(intent)
    } catch (_: ActivityNotFoundException) {
      openAppDetailsSettings()
    }
  }

  private fun openAppDetailsSettings() {
    val intent = Intent(
      Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
      Uri.parse("package:$packageName"),
    )
    try {
      startActivity(intent)
    } catch (_: ActivityNotFoundException) {
      // Standard fallback unavailable on device.
    }
  }

  companion object {
    private val XIAOMI_OEMS = setOf("xiaomi", "redmi", "poco")
  }
}
