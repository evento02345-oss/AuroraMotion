package com.auroramotion.app.ui

import android.Manifest
import android.content.Intent
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.Button
import android.widget.LinearLayout
import android.widget.RadioButton
import android.widget.RadioGroup
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.recyclerview.widget.LinearLayoutManager
import androidx.recyclerview.widget.RecyclerView
import com.auroramotion.app.AuroraApp
import com.auroramotion.app.R
import com.auroramotion.app.engine.AuroraCanvasView
import com.auroramotion.app.model.AuroraSettings
import com.auroramotion.app.model.ColorPresets
import com.auroramotion.app.model.EdgeMistStyle
import com.auroramotion.app.model.EffectPayload
import com.auroramotion.app.model.EffectType
import com.auroramotion.app.model.EventOrigin
import com.auroramotion.app.model.PerformanceMode
import com.auroramotion.app.service.AuroraMonitorService
import com.google.android.material.bottomnavigation.BottomNavigationView
import com.google.android.material.materialswitch.MaterialSwitch
import kotlin.math.roundToInt

class MainActivity : AppCompatActivity() {

    private lateinit var app: AuroraApp
    private lateinit var previewCanvas: AuroraCanvasView
    private lateinit var tvPreviewBadge: TextView
    private lateinit var tvLiveStatus: TextView
    private lateinit var tvCapabilityReport: TextView

    // Tab containers
    private lateinit var tabHome: View
    private lateinit var tabEffects: View
    private lateinit var tabColors: View
    private lateinit var tabPerformance: View

    // Home controls
    private lateinit var switchMaster: MaterialSwitch
    private lateinit var switchMonitorService: MaterialSwitch
    private lateinit var btnEmergencyStop: Button

    // Effects controls
    private lateinit var rgEdgeStyle: RadioGroup
    private lateinit var switchNotifEffects: MaterialSwitch
    private lateinit var switchNotifCapsule: MaterialSwitch
    private lateinit var switchChargingBloom: MaterialSwitch
    private lateinit var switchTouchFeedback: MaterialSwitch
    private lateinit var tvSelectedAppCount: TextView
    private lateinit var seekThickness: SeekBar
    private lateinit var seekCornerRadius: SeekBar
    private lateinit var seekEdgeOffset: SeekBar
    private lateinit var tvThicknessVal: TextView
    private lateinit var tvCornerVal: TextView
    private lateinit var tvOffsetVal: TextView

    // Colors controls
    private lateinit var presetAdapter: PresetAdapter
    private lateinit var switchCustomGradient: MaterialSwitch
    private lateinit var seekHue1: SeekBar
    private lateinit var seekHue2: SeekBar
    private lateinit var seekHue3: SeekBar
    private lateinit var viewCustomPreviewBar: View

    // Performance controls
    private lateinit var rgPerfMode: RadioGroup
    private lateinit var seekSoftness: SeekBar
    private lateinit var seekIntensity: SeekBar
    private lateinit var seekSpeed: SeekBar
    private lateinit var seekDuration: SeekBar
    private lateinit var switchParticles: MaterialSwitch
    private lateinit var seekParticleAmount: SeekBar
    private lateinit var seekParticleSize: SeekBar
    private lateinit var seekParticleDrift: SeekBar
    private lateinit var seekParticleTrail: SeekBar
    private lateinit var switchReduceMotion: MaterialSwitch
    private lateinit var switchAgsl: MaterialSwitch
    private lateinit var tvPerfBudgetSummary: TextView

    private var currentPreviewType: EffectType = EffectType.EDGE_MIST
    private var suppressUiListeners: Boolean = false

    private val postNotifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            startMonitorServiceSafely()
        } else {
            Toast.makeText(this, getString(R.string.notif_perm_denied_msg), Toast.LENGTH_LONG).show()
            syncUiFromSettings(app.settingsRepository.current)
        }
        refreshCapabilityCard()
    }

    private val settingsListener: (AuroraSettings) -> Unit = { updated ->
        runOnUiThread {
            syncUiFromSettings(updated)
            val budget = app.performancePolicy.resolveBudget(updated)
            previewCanvas.updateLiveSettings(updated, budget)
            updatePerfBudgetLabel(updated)
        }
    }

    private val statusListener: (String) -> Unit = { status ->
        runOnUiThread {
            tvLiveStatus.text = "สถานะเหตุการณ์จริง: $status"
        }
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_main)
        app = application as AuroraApp

        bindViews()
        setupNavigation()
        setupPreviewControls()
        setupHomeControls()
        setupEffectsControls()
        setupColorsControls()
        setupPerformanceControls()

        syncUiFromSettings(app.settingsRepository.current)
        refreshCapabilityCard()
    }

    override fun onResume() {
        super.onResume()
        app.settingsRepository.addListener(settingsListener)
        app.coordinator.addStatusListener(statusListener)
        tvLiveStatus.text = "สถานะเหตุการณ์จริง: ${app.coordinator.currentStatusSummary()}"
        refreshCapabilityCard()
        syncUiFromSettings(app.settingsRepository.current)
        // Start Live Preview ONLY while visible
        playPreview(currentPreviewType, loop = true)
    }

    override fun onPause() {
        super.onPause()
        // Stop Preview immediately when leaving screen (zero background animation)
        previewCanvas.stopEffect()
        app.settingsRepository.removeListener(settingsListener)
        app.coordinator.removeStatusListener(statusListener)
        app.settingsRepository.flushPendingWrites()
    }

    private fun bindViews() {
        previewCanvas = findViewById(R.id.auroraPreviewView)
        tvPreviewBadge = findViewById(R.id.tvPreviewBadge)
        tvLiveStatus = findViewById(R.id.tvLiveStatus)
        tvCapabilityReport = findViewById(R.id.tvCapabilityReport)

        tabHome = findViewById(R.id.tabHome)
        tabEffects = findViewById(R.id.tabEffects)
        tabColors = findViewById(R.id.tabColors)
        tabPerformance = findViewById(R.id.tabPerformance)

        switchMaster = findViewById(R.id.switchMaster)
        switchMonitorService = findViewById(R.id.switchMonitorService)
        btnEmergencyStop = findViewById(R.id.btnEmergencyStop)

        rgEdgeStyle = findViewById(R.id.rgEdgeStyle)
        switchNotifEffects = findViewById(R.id.switchNotifEffects)
        switchNotifCapsule = findViewById(R.id.switchNotifCapsule)
        switchChargingBloom = findViewById(R.id.switchChargingBloom)
        switchTouchFeedback = findViewById(R.id.switchTouchFeedback)
        tvSelectedAppCount = findViewById(R.id.tvSelectedAppCount)
        seekThickness = findViewById(R.id.seekThickness)
        seekCornerRadius = findViewById(R.id.seekCornerRadius)
        seekEdgeOffset = findViewById(R.id.seekEdgeOffset)
        tvThicknessVal = findViewById(R.id.tvThicknessVal)
        tvCornerVal = findViewById(R.id.tvCornerVal)
        tvOffsetVal = findViewById(R.id.tvOffsetVal)

        switchCustomGradient = findViewById(R.id.switchCustomGradient)
        seekHue1 = findViewById(R.id.seekHue1)
        seekHue2 = findViewById(R.id.seekHue2)
        seekHue3 = findViewById(R.id.seekHue3)
        viewCustomPreviewBar = findViewById(R.id.viewCustomPreviewBar)

        rgPerfMode = findViewById(R.id.rgPerfMode)
        seekSoftness = findViewById(R.id.seekSoftness)
        seekIntensity = findViewById(R.id.seekIntensity)
        seekSpeed = findViewById(R.id.seekSpeed)
        seekDuration = findViewById(R.id.seekDuration)
        switchParticles = findViewById(R.id.switchParticles)
        seekParticleAmount = findViewById(R.id.seekParticleAmount)
        seekParticleSize = findViewById(R.id.seekParticleSize)
        seekParticleDrift = findViewById(R.id.seekParticleDrift)
        seekParticleTrail = findViewById(R.id.seekParticleTrail)
        switchReduceMotion = findViewById(R.id.switchReduceMotion)
        switchAgsl = findViewById(R.id.switchAgsl)
        tvPerfBudgetSummary = findViewById(R.id.tvPerfBudgetSummary)
    }

    private fun setupNavigation() {
        val nav = findViewById<BottomNavigationView>(R.id.bottomNav)
        nav.setOnItemSelectedListener { item ->
            tabHome.visibility = if (item.itemId == R.id.nav_home) View.VISIBLE else View.GONE
            tabEffects.visibility = if (item.itemId == R.id.nav_effects) View.VISIBLE else View.GONE
            tabColors.visibility = if (item.itemId == R.id.nav_colors) View.VISIBLE else View.GONE
            tabPerformance.visibility = if (item.itemId == R.id.nav_performance) View.VISIBLE else View.GONE
            true
        }
    }

    private fun setupPreviewControls() {
        previewCanvas.allowInAppTouchRipple = true
        previewCanvas.onTouchRippleTriggered = { nx, ny ->
            val settings = app.settingsRepository.current
            if (settings.touchFeedbackEnabled) {
                val budget = app.performancePolicy.resolveBudget(settings)
                tvPreviewBadge.text = "โหมดทดลองภาพ (Preview): Touch Ripple (ในแอปเท่านั้น)"
                previewCanvas.playEffect(
                    payload = EffectPayload(
                        type = EffectType.TOUCH_RIPPLE,
                        origin = EventOrigin.IN_APP_TOUCH,
                        touchX = nx,
                        touchY = ny
                    ),
                    settings = settings,
                    budget = budget,
                    loopForPreview = false,
                    onFinished = { playPreview(currentPreviewType, loop = true) }
                )
            }
        }

        findViewById<Button>(R.id.btnPreviewEdge).setOnClickListener {
            currentPreviewType = EffectType.EDGE_MIST
            playPreview(EffectType.EDGE_MIST, loop = true)
        }
        findViewById<Button>(R.id.btnPreviewOrb).setOnClickListener {
            currentPreviewType = EffectType.FLUID_ORB
            playPreview(EffectType.FLUID_ORB, loop = true)
        }
        findViewById<Button>(R.id.btnPreviewCapsule).setOnClickListener {
            currentPreviewType = EffectType.NOTIFICATION_CAPSULE
            playPreview(EffectType.NOTIFICATION_CAPSULE, loop = true)
        }
        findViewById<Button>(R.id.btnPreviewCharging).setOnClickListener {
            currentPreviewType = EffectType.CHARGING_BLOOM
            playPreview(EffectType.CHARGING_BLOOM, loop = true)
        }
    }

    private fun playPreview(type: EffectType, loop: Boolean) {
        val settings = app.settingsRepository.current
        val budget = app.performancePolicy.resolveBudget(settings)
        val realBattery = app.performancePolicy.readBatteryPercentSnapshot()
        val payload = when (type) {
            EffectType.NOTIFICATION_CAPSULE -> EffectPayload(
                type = EffectType.NOTIFICATION_CAPSULE,
                origin = EventOrigin.PREVIEW_TEST,
                title = "ตัวอย่างการแจ้งเตือน",
                subtitle = "โหมดทดลองภาพ (Preview)"
            )
            EffectType.CHARGING_BLOOM -> EffectPayload(
                type = EffectType.CHARGING_BLOOM,
                origin = EventOrigin.PREVIEW_TEST,
                batteryPercent = if (realBattery in 0..100) realBattery else null,
                subtitle = "ตัวอย่าง Charging (ค่าแบตจริง)"
            )
            else -> EffectPayload(type = type, origin = EventOrigin.PREVIEW_TEST)
        }

        tvPreviewBadge.text = "โหมดทดลองภาพ (Preview — ใช้ Engine เดียวกับ Overlay): ${type.name}"
        previewCanvas.playEffect(payload, settings, budget, loopForPreview = loop)
        refreshCapabilityCard()
    }

    private fun setupHomeControls() {
        switchMaster.setOnCheckedChangeListener { _, checked ->
            if (suppressUiListeners) return@setOnCheckedChangeListener
            if (checked && !app.capabilityChecker.hasOverlayPermission()) {
                suppressUiListeners = true
                switchMaster.isChecked = false
                suppressUiListeners = false
                promptOverlayPermission()
                return@setOnCheckedChangeListener
            }
            app.coordinator.onMasterToggleChanged(checked)
            refreshCapabilityCard()
        }

        switchMonitorService.setOnCheckedChangeListener { _, checked ->
            if (suppressUiListeners) return@setOnCheckedChangeListener
            if (checked) {
                if (!app.capabilityChecker.hasOverlayPermission()) {
                    suppressUiListeners = true
                    switchMonitorService.isChecked = false
                    suppressUiListeners = false
                    promptOverlayPermission()
                    return@setOnCheckedChangeListener
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
                    !app.capabilityChecker.hasPostNotificationsPermission()
                ) {
                    postNotifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                    return@setOnCheckedChangeListener
                }
                startMonitorServiceSafely()
            } else {
                app.settingsRepository.update(immediateDiskWrite = true) {
                    it.copy(monitorServiceEnabled = false)
                }
                AuroraMonitorService.stop(this)
                refreshCapabilityCard()
            }
        }

        btnEmergencyStop.setOnClickListener {
            previewCanvas.stopEffect()
            app.coordinator.emergencyStop()
            Toast.makeText(this, getString(R.string.emergency_stop_done), Toast.LENGTH_SHORT).show()
            refreshCapabilityCard()
        }

        findViewById<Button>(R.id.btnTestRealOverlayOrb).setOnClickListener {
            if (!app.capabilityChecker.hasOverlayPermission()) {
                promptOverlayPermission()
                return@setOnClickListener
            }
            app.coordinator.triggerOverlayEffect(
                EffectPayload(type = EffectType.FLUID_ORB, origin = EventOrigin.MANUAL_TRIGGER)
            )
        }

        findViewById<Button>(R.id.btnTestRealOverlayEdge).setOnClickListener {
            if (!app.capabilityChecker.hasOverlayPermission()) {
                promptOverlayPermission()
                return@setOnClickListener
            }
            app.coordinator.triggerOverlayEffect(
                EffectPayload(type = EffectType.EDGE_MIST, origin = EventOrigin.MANUAL_TRIGGER)
            )
        }

        findViewById<Button>(R.id.btnStartTimer10s).setOnClickListener {
            if (!app.settingsRepository.current.masterEnabled) {
                Toast.makeText(this, "กรุณาเปิด Master Enable เพื่อแสดง Timer Capsule บน Overlay", Toast.LENGTH_SHORT).show()
            }
            app.coordinator.startInAppTimer(10)
        }

        findViewById<Button>(R.id.btnGrantOverlay).setOnClickListener { promptOverlayPermission() }
        findViewById<Button>(R.id.btnGrantNotifAccess).setOnClickListener { openNotificationListenerSettings() }
        findViewById<Button>(R.id.btnFuntouchGuide).setOnClickListener { showFuntouchGuidanceDialog() }
    }

    private fun setupEffectsControls() {
        rgEdgeStyle.setOnCheckedChangeListener { _, checkedId ->
            if (suppressUiListeners) return@setOnCheckedChangeListener
            val style = when (checkedId) {
                R.id.rbStyleFlow -> EdgeMistStyle.AURORA_FLOW
                R.id.rbStyleBreathing -> EdgeMistStyle.SOFT_BREATHING
                R.id.rbStyleWave -> EdgeMistStyle.MOVING_LIGHT_WAVE
                R.id.rbStyleRibbon -> EdgeMistStyle.IRIDESCENT_RIBBON
                R.id.rbStyleNeon -> EdgeMistStyle.MINIMAL_NEON
                else -> EdgeMistStyle.AURORA_FLOW
            }
            app.settingsRepository.update { it.copy(edgeMistStyle = style) }
            currentPreviewType = EffectType.EDGE_MIST
            playPreview(EffectType.EDGE_MIST, loop = true)
        }

        seekThickness.setOnSeekBarChangeListener(simpleSeek { p ->
            val dp = 1.0f + (p / 100f) * 2.0f
            tvThicknessVal.text = String.format("ความหนาแกนแสง: %.1f dp", dp)
            app.settingsRepository.update { it.copy(coreThicknessDp = dp) }
        })

        seekCornerRadius.setOnSeekBarChangeListener(simpleSeek { p ->
            val dp = p.toFloat()
            tvCornerVal.text = "ความโค้งมุมจอ: ${p} dp"
            app.settingsRepository.update { it.copy(cornerRadiusDp = dp) }
        })

        seekEdgeOffset.setOnSeekBarChangeListener(simpleSeek { p ->
            val dp = p.toFloat()
            tvOffsetVal.text = "ระยะขยับขอบ (รองรับ Cutout/เคส): ${p} dp"
            app.settingsRepository.update { it.copy(edgeInsetOffsetDp = dp) }
        })

        switchNotifEffects.setOnCheckedChangeListener { _, checked ->
            if (suppressUiListeners) return@setOnCheckedChangeListener
            if (checked && !app.capabilityChecker.isNotificationListenerEnabled()) {
                suppressUiListeners = true
                switchNotifEffects.isChecked = false
                suppressUiListeners = false
                openNotificationListenerSettings()
                return@setOnCheckedChangeListener
            }
            app.settingsRepository.update(immediateDiskWrite = true) {
                it.copy(notificationEffectsEnabled = checked)
            }
        }

        switchNotifCapsule.setOnCheckedChangeListener { _, checked ->
            if (suppressUiListeners) return@setOnCheckedChangeListener
            app.settingsRepository.update(immediateDiskWrite = true) {
                it.copy(notificationShowCapsule = checked)
            }
        }

        switchChargingBloom.setOnCheckedChangeListener { _, checked ->
            if (suppressUiListeners) return@setOnCheckedChangeListener
            app.settingsRepository.update(immediateDiskWrite = true) {
                it.copy(chargingBloomEnabled = checked)
            }
        }

        switchTouchFeedback.setOnCheckedChangeListener { _, checked ->
            if (suppressUiListeners) return@setOnCheckedChangeListener
            app.settingsRepository.update(immediateDiskWrite = true) {
                it.copy(touchFeedbackEnabled = checked)
            }
        }

        findViewById<Button>(R.id.btnSelectNotifApps).setOnClickListener {
            showPerAppNotificationPickerDialog()
        }
    }

    private fun setupColorsControls() {
        val rv = findViewById<RecyclerView>(R.id.rvPresets)
        rv.layoutManager = LinearLayoutManager(this)
        presetAdapter = PresetAdapter(ColorPresets.all) { palette ->
            app.settingsRepository.update(immediateDiskWrite = true) {
                it.copy(selectedPresetId = palette.id, useCustomGradient = false)
            }
        }
        rv.adapter = presetAdapter

        switchCustomGradient.setOnCheckedChangeListener { _, checked ->
            if (suppressUiListeners) return@setOnCheckedChangeListener
            app.settingsRepository.update(immediateDiskWrite = true) {
                it.copy(useCustomGradient = checked)
            }
        }

        val hueUpdater = simpleSeek { _ ->
            val c1 = Color.HSVToColor(floatArrayOf(seekHue1.progress.toFloat(), 0.62f, 0.96f))
            val c2 = Color.HSVToColor(floatArrayOf(seekHue2.progress.toFloat(), 0.56f, 0.96f))
            val c3 = Color.HSVToColor(floatArrayOf(seekHue3.progress.toFloat(), 0.32f, 0.98f))
            updateCustomPreviewBar(intArrayOf(c1, c2, c3))
            app.settingsRepository.update {
                it.copy(useCustomGradient = true, customColors = intArrayOf(c1, c2, c3))
            }
        }
        seekHue1.setOnSeekBarChangeListener(hueUpdater)
        seekHue2.setOnSeekBarChangeListener(hueUpdater)
        seekHue3.setOnSeekBarChangeListener(hueUpdater)
    }

    private fun setupPerformanceControls() {
        rgPerfMode.setOnCheckedChangeListener { _, checkedId ->
            if (suppressUiListeners) return@setOnCheckedChangeListener
            val mode = when (checkedId) {
                R.id.rbPerfUltraLight -> PerformanceMode.ULTRA_LIGHT
                R.id.rbPerfBalanced -> PerformanceMode.BALANCED
                R.id.rbPerfSmooth -> PerformanceMode.SMOOTH
                R.id.rbPerfAdaptive -> PerformanceMode.ADAPTIVE
                else -> PerformanceMode.BALANCED
            }
            app.settingsRepository.update(immediateDiskWrite = true) {
                it.copy(performanceMode = mode)
            }
        }

        seekSoftness.setOnSeekBarChangeListener(simpleSeek { p ->
            val v = 0.15f + (p / 100f) * 0.85f
            app.settingsRepository.update { it.copy(glowSoftness = v) }
        })

        seekIntensity.setOnSeekBarChangeListener(simpleSeek { p ->
            val v = 0.15f + (p / 100f) * 0.85f
            app.settingsRepository.update { it.copy(glowIntensity = v) }
        })

        seekSpeed.setOnSeekBarChangeListener(simpleSeek { p ->
            val v = 0.2f + (p / 100f) * 1.3f
            app.settingsRepository.update { it.copy(motionSpeed = v) }
        })

        seekDuration.setOnSeekBarChangeListener(simpleSeek { p ->
            val ms = 1500L + (p * 35L) // 1.5s .. 5.0s
            app.settingsRepository.update { it.copy(durationMs = ms) }
        })

        switchParticles.setOnCheckedChangeListener { _, checked ->
            if (suppressUiListeners) return@setOnCheckedChangeListener
            app.settingsRepository.update(immediateDiskWrite = true) {
                it.copy(particlesEnabled = checked)
            }
        }

        seekParticleAmount.setOnSeekBarChangeListener(simpleSeek { p ->
            app.settingsRepository.update { it.copy(particleAmount = p / 100f) }
        })

        seekParticleSize.setOnSeekBarChangeListener(simpleSeek { p ->
            val v = 0.5f + (p / 100f) * 1.3f
            app.settingsRepository.update { it.copy(particleSize = v) }
        })

        seekParticleDrift.setOnSeekBarChangeListener(simpleSeek { p ->
            val v = 0.3f + (p / 100f) * 1.3f
            app.settingsRepository.update { it.copy(particleDriftSpeed = v) }
        })

        seekParticleTrail.setOnSeekBarChangeListener(simpleSeek { p ->
            app.settingsRepository.update { it.copy(particleTrailLength = p / 100f) }
        })

        switchReduceMotion.setOnCheckedChangeListener { _, checked ->
            if (suppressUiListeners) return@setOnCheckedChangeListener
            app.settingsRepository.update(immediateDiskWrite = true) {
                it.copy(reduceMotion = checked)
            }
        }

        switchAgsl.isEnabled = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU
        switchAgsl.setOnCheckedChangeListener { _, checked ->
            if (suppressUiListeners) return@setOnCheckedChangeListener
            app.settingsRepository.update(immediateDiskWrite = true) {
                it.copy(useAgslWhenAvailable = checked)
            }
        }

        findViewById<Button>(R.id.btnResetDefaults).setOnClickListener {
            app.settingsRepository.resetToDefaults()
            Toast.makeText(this, getString(R.string.reset_defaults_done), Toast.LENGTH_SHORT).show()
        }
    }

    private fun syncUiFromSettings(s: AuroraSettings) {
        suppressUiListeners = true

        switchMaster.isChecked = s.masterEnabled
        switchMonitorService.isChecked = s.monitorServiceEnabled && AuroraMonitorService.isRunning

        when (s.edgeMistStyle) {
            EdgeMistStyle.AURORA_FLOW -> rgEdgeStyle.check(R.id.rbStyleFlow)
            EdgeMistStyle.SOFT_BREATHING -> rgEdgeStyle.check(R.id.rbStyleBreathing)
            EdgeMistStyle.MOVING_LIGHT_WAVE -> rgEdgeStyle.check(R.id.rbStyleWave)
            EdgeMistStyle.IRIDESCENT_RIBBON -> rgEdgeStyle.check(R.id.rbStyleRibbon)
            EdgeMistStyle.MINIMAL_NEON -> rgEdgeStyle.check(R.id.rbStyleNeon)
        }

        seekThickness.progress = (((s.coreThicknessDp - 1.0f) / 2.0f) * 100f).roundToInt().coerceIn(0, 100)
        tvThicknessVal.text = String.format("ความหนาแกนแสง: %.1f dp", s.coreThicknessDp)
        seekCornerRadius.progress = s.cornerRadiusDp.roundToInt().coerceIn(0, 52)
        tvCornerVal.text = "ความโค้งมุมจอ: ${s.cornerRadiusDp.roundToInt()} dp"
        seekEdgeOffset.progress = s.edgeInsetOffsetDp.roundToInt().coerceIn(0, 16)
        tvOffsetVal.text = "ระยะขยับขอบ (รองรับ Cutout/เคส): ${s.edgeInsetOffsetDp.roundToInt()} dp"

        switchNotifEffects.isChecked = s.notificationEffectsEnabled
        switchNotifCapsule.isChecked = s.notificationShowCapsule
        switchChargingBloom.isChecked = s.chargingBloomEnabled
        switchTouchFeedback.isChecked = s.touchFeedbackEnabled
        val enabledAppsCount = s.appRules.values.count { it.enabled }
        tvSelectedAppCount.text = "แอปที่อนุญาต (Opt-in): $enabledAppsCount แอป"

        presetAdapter.selectedId = s.selectedPresetId
        presetAdapter.customActive = s.useCustomGradient
        switchCustomGradient.isChecked = s.useCustomGradient
        updateCustomPreviewBar(s.customColors)

        when (s.performanceMode) {
            PerformanceMode.ULTRA_LIGHT -> rgPerfMode.check(R.id.rbPerfUltraLight)
            PerformanceMode.BALANCED -> rgPerfMode.check(R.id.rbPerfBalanced)
            PerformanceMode.SMOOTH -> rgPerfMode.check(R.id.rbPerfSmooth)
            PerformanceMode.ADAPTIVE -> rgPerfMode.check(R.id.rbPerfAdaptive)
        }

        seekSoftness.progress = (((s.glowSoftness - 0.15f) / 0.85f) * 100f).roundToInt().coerceIn(0, 100)
        seekIntensity.progress = (((s.glowIntensity - 0.15f) / 0.85f) * 100f).roundToInt().coerceIn(0, 100)
        seekSpeed.progress = (((s.motionSpeed - 0.2f) / 1.3f) * 100f).roundToInt().coerceIn(0, 100)
        seekDuration.progress = ((s.durationMs - 1500L) / 35L).toInt().coerceIn(0, 100)
        switchParticles.isChecked = s.particlesEnabled
        seekParticleAmount.progress = (s.particleAmount * 100f).roundToInt().coerceIn(0, 100)
        seekParticleSize.progress = (((s.particleSize - 0.5f) / 1.3f) * 100f).roundToInt().coerceIn(0, 100)
        seekParticleDrift.progress = (((s.particleDriftSpeed - 0.3f) / 1.3f) * 100f).roundToInt().coerceIn(0, 100)
        seekParticleTrail.progress = (s.particleTrailLength * 100f).roundToInt().coerceIn(0, 100)
        switchReduceMotion.isChecked = s.reduceMotion
        switchAgsl.isChecked = s.useAgslWhenAvailable && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

        updatePerfBudgetLabel(s)
        suppressUiListeners = false
    }

    private fun updatePerfBudgetLabel(s: AuroraSettings) {
        val b = app.performancePolicy.resolveBudget(s)
        tvPerfBudgetSummary.text = buildString {
            append("งบประมาณปัจจุบัน: ${b.targetFps} FPS • แสง ${b.glowLayers} ชั้น • สูงสุด ${b.maxParticles} อนุภาค")
            append(" • นาน ${b.effectiveDurationMs / 1000f} วิ
")
            append("Renderer: ${previewCanvas.currentShaderBackend().label} (${b.reasonNote})")
        }
    }

    private fun updateCustomPreviewBar(colors: IntArray) {
        if (colors.size < 2) return
        val gd = android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
            colors
        ).apply {
            cornerRadius = 10f * resources.displayMetrics.density
        }
        viewCustomPreviewBar.background = gd
    }

    private fun refreshCapabilityCard() {
        val snap = app.capabilityChecker.inspect(app.performancePolicy)
        val vivoNote = if (snap.isVivoDevice) {
            "ตรวจพบอุปกรณ์ตระกูล Vivo/iQOO (Funtouch OS) — โปรดตรวจสอบสิทธิ์ Overlay และ Background ตามคู่มือ"
        } else {
            "อุปกรณ์ปัจจุบัน: ${snap.manufacturer} ${snap.model}"
        }

        tvCapabilityReport.text = buildString {
            append("Runtime Capability Check (อ่านค่าจริงจากระบบ)
")
            append("• $vivoNote
")
            append("• Android ${snap.androidVersion} (API ${snap.apiLevel})
")
            append("• Overlay Permission: ${if (snap.overlayGranted) "อนุญาตแล้ว" else "ยังไม่อนุญาต"}
")
            append("• Notification Access: ${if (snap.notificationAccessGranted) "อนุญาตแล้ว" else "ยังไม่อนุญาต (Opt-in)"}
")
            append("• Render Engine: ${previewCanvas.currentShaderBackend().label} (${previewCanvas.shaderDiagnostic()})
")
            append("• Touch Occlusion Safe Alpha Cap: <= ${String.format("%.2f", (snap.maxObscuringOpacityForTouch - 0.05f).coerceAtLeast(0.35f))}
")
            append("• Power Save: ${if (snap.powerSaveEnabled) "เปิดอยู่" else "ปิด"} • Thermal: ${snap.thermalStatusLabel}
")
            append("• System Reduce Motion: ${if (snap.systemReduceMotion) "เปิดอยู่" else "ปิด"}
")
            append("• สถานะเครื่องจริง: ยังไม่ได้ทดสอบบน Vivo Y100 5G (Not Tested)")
        }
    }

    private fun startMonitorServiceSafely() {
        app.settingsRepository.update(immediateDiskWrite = true) {
            it.copy(monitorServiceEnabled = true, masterEnabled = true)
        }
        AuroraMonitorService.start(this)
        Toast.makeText(this, getString(R.string.monitor_started_msg), Toast.LENGTH_SHORT).show()
        refreshCapabilityCard()
    }

    private fun promptOverlayPermission() {
        AlertDialog.Builder(this)
            .setTitle("สิทธิ์แสดงทับแอปอื่น (Overlay)")
            .setMessage("AURORA Motion ใช้สิทธิ์นี้เฉพาะช่วงแสดงเอฟเฟกต์ (~3 วินาที) โดยไม่รับสัมผัส ไม่ดักคีย์บอร์ด และไม่รบกวนการแตะหน้าจอ หากไม่อนุญาต คุณยังใช้งาน Live Preview ในแอปได้ตามปกติ")
            .setPositiveButton("ไปที่การตั้งค่า") { _, _ ->
                val intent = Intent(
                    Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                    Uri.parse("package:$packageName")
                )
                runCatching { startActivity(intent) }
            }
            .setNegativeButton("ยกเลิก", null)
            .show()
    }

    private fun openNotificationListenerSettings() {
        AlertDialog.Builder(this)
            .setTitle("สิทธิ์เข้าถึงการแจ้งเตือน (Opt-in)")
            .setMessage("ใช้เฉพาะตรวจจับเหตุการณ์แจ้งเตือนของแอปที่คุณอนุญาต แสดงเฉพาะไอคอนและชื่อแอป ไม่อ่านเนื้อหาข้อความ และไม่เก็บประวัติการแจ้งเตือน")
            .setPositiveButton("เปิดหน้าตั้งค่า") { _, _ ->
                runCatching {
                    startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
                }
            }
            .setNegativeButton("ยกเลิก", null)
            .show()
    }

    private fun showFuntouchGuidanceDialog() {
        AlertDialog.Builder(this)
            .setTitle("ข้อแนะนำสำหรับ Vivo / Funtouch OS")
            .setMessage(
                "• ชื่อเมนูใน Funtouch OS อาจแตกต่างกันตามเวอร์ชัน Android และภูมิภาค
" +
                "• แอปนี้ไม่บังคับปิดระบบประหยัดพลังงานเพื่อเริ่มใช้งาน คุณสามารถทดสอบในโหมดปกติก่อนได้
" +
                "• หากเอฟเฟกต์ไม่แสดงเหนือบางแอปหรือถูกระบบปิดหลังพักหน้าจอนาน ให้ตรวจสิทธิ์ Display over other apps และการอนุญาตทำงานพื้นหลังในหน้า App Info ของ AURORA Motion
" +
                "• ระบบจะเคารพหน้าจอที่ Android/Funtouch OS บล็อก Overlay (เช่น หน้าจอระบบหรือแอปที่มีข้อจำกัดความปลอดภัย) และไม่พยายามหลบเลี่ยง
" +
                "• หมายเหตุ: เวอร์ชันนี้ยังไม่ได้ทดสอบบนเครื่องจริง Vivo Y100 5G"
            )
            .setPositiveButton("เปิดหน้า App Info") { _, _ ->
                val intent = Intent(
                    Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                    Uri.parse("package:$packageName")
                )
                runCatching { startActivity(intent) }
            }
            .setNegativeButton("ปิด", null)
            .show()
    }

    private fun showPerAppNotificationPickerDialog() {
        val pm = packageManager
        val mainIntent = Intent(Intent.ACTION_MAIN, null).apply {
            addCategory(Intent.CATEGORY_LAUNCHER)
        }
        val apps = pm.queryIntentActivities(mainIntent, 0)
            .map { ri ->
                LaunchableAppItem(
                    packageName = ri.activityInfo.packageName,
                    label = ri.loadLabel(pm).toString(),
                    icon = runCatching { ri.loadIcon(pm) }.getOrNull()
                )
            }
            .filter { it.packageName != packageName }
            .distinctBy { it.packageName }
            .sortedBy { it.label.lowercase() }

        val rv = RecyclerView(this).apply {
            layoutManager = LinearLayoutManager(this@MainActivity)
            setPadding(16, 16, 16, 16)
        }
        var currentRules = app.settingsRepository.current.appRules.toMutableMap()
        val adapter = AppFilterAdapter(apps, currentRules) { pkg, rule ->
            if (rule == null) currentRules.remove(pkg) else currentRules[pkg] = rule
            app.settingsRepository.update(immediateDiskWrite = true) {
                it.copy(appRules = currentRules.toMap())
            }
        }
        rv.adapter = adapter

        AlertDialog.Builder(this)
            .setTitle("เลือกแอปที่อนุญาต (Opt-in) & สีเฉพาะแอป")
            .setView(rv)
            .setPositiveButton("เสร็จสิ้น", null)
            .show()
    }

    private fun simpleSeek(onChange: (progress: Int) -> Unit): SeekBar.OnSeekBarChangeListener {
        return object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(seekBar: SeekBar?, progress: Int, fromUser: Boolean) {
                if (fromUser && !suppressUiListeners) onChange(progress)
            }
            override fun onStartTrackingTouch(seekBar: SeekBar?) {}
            override fun onStopTrackingTouch(seekBar: SeekBar?) {}
        }
    }
}
