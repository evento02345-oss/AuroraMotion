# AURORA Motion — Native Android Ambient Light & Fluid Motion

**Soft Light • Fluid Motion • Tiny Particles • Lightweight Android**

AURORA Motion เป็นแอป Android Native (Kotlin + Android SDK Custom View) ที่ออกแบบโดยยึดลำดับความสำคัญ:
**ความปลอดภัยและการสัมผัสปกติ → ความเสถียร → ความเบา → ความสวย**

ทำงานแบบออฟไลน์ 100% หลังติดตั้ง ไม่ขอสิทธิ์ `INTERNET` ไม่มี AI Model ไม่มีโฆษณา และไม่ส่งข้อมูลออกจากเครื่อง

## สถานะการตรวจสอบปัจจุบัน (Honest Verification Status)
- **Build Verification:** Not Built in Sandbox (สภาพแวดล้อมที่สร้างโค้ดไม่มี Android SDK / Gradle toolchain — จัดส่งโค้ด Android Studio Project ครบชุดพร้อม GitHub Actions workflow สำหรับ build APK)
- **Emulator Test:** Not Tested
- **Physical Device Test (Vivo Y100 5G):** **ยังไม่ได้ทดสอบบน Vivo Y100 5G** (Not Tested)

## โครงสร้างสถาปัตยกรรม
- `engine/` — Rendering Engine ชุดเดียวที่ใช้ร่วมกันทั้ง Live Preview และ Real Overlay (`AuroraRenderer`, `AuroraCanvasView`, `ParticlePool`, `GlowSpriteCache`, `AgslShaderBridge`, `FrameScheduler`)
- `overlay/` — `AuroraOverlayController` จัดการ Overlay เพียงหน้าต่างเดียว ไม่ดักสัมผัส และจำกัด `WindowManager.LayoutParams.alpha` ตาม `InputManager.maximumObscuringOpacityForTouch` บน Android 12+
- `core/` — `AuroraEffectCoordinator` จัดการ Cooldown, Debounce, Single Active Effect, Emergency Stop และ In-App Timer
- `policy/` — `PerformancePolicyManager` (Event-driven ไม่มี Polling Loop) และ `CapabilityChecker`
- `service/` — `AuroraNotificationListener` (Opt-in ไม่อ่านเนื้อหาข้อความ), `AuroraMonitorService` (User-started `specialUse` FGS), `ChargingStateReceiver`, `AuroraOrbTileService`
- `ui/` — หน้าตั้งค่า AMOLED Minimal 4 แท็บ (`Home / Effects / Colors / Performance`) พร้อม Live Preview

## เอกสารประกอบในโฟลเดอร์ `docs/`
1. `docs/BUILD_AND_INSTALL.md` — วิธี Build APK ด้วย Android Studio, Gradle CLI หรือ GitHub Actions
2. `docs/PERMISSION_AND_FUNTOUCH_GUIDE.md` — คู่มือสิทธิ์และการตั้งค่าสำหรับ Vivo / Funtouch OS
3. `docs/PERFORMANCE_TEST_REPORT.md` — ตารางเป้าหมายทางวิศวกรรมและแผนวัดผลด้วย Profiler/ADB/แบตเตอรี่ 24 ชม.
4. `docs/KNOWN_LIMITATIONS_AND_FEATURE_MATRIX.md` — รายการฟังก์ชัน API สิทธิ์ ข้อจำกัด และสถานะการทดสอบ
5. `scripts/adb_verify_aurora.sh` — สคริปต์ ADB สำหรับตรวจ RAM (PSS), GPU Frame Time, Rotation, Screen-Off และ Permission Revocation
